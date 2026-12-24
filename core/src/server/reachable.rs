use std::{
    collections::HashMap,
    sync::{Arc, Mutex},
};

use async_trait::async_trait;
use futures_util::{StreamExt, stream::FuturesUnordered};
use tokio::sync::OnceCell;

use super::{Address, Addresses, Finder, Info, Known, Server};
use crate::Error;

/// Finds which of a server's addresses works now, by asking all of them who they are.
///
/// Requests made while it looks share one search.
pub(crate) struct Reachable {
    finder: Arc<dyn Finder>,
    known: Arc<dyn Known>,
    found: Mutex<HashMap<String, Arc<OnceCell<Address>>>>,
}

impl Reachable {
    pub fn new(finder: Arc<dyn Finder>, known: Arc<dyn Known>) -> Self {
        Self { finder, known, found: Mutex::default() }
    }

    fn found(&self, server: &str) -> Arc<OnceCell<Address>> {
        self.found.lock().unwrap().entry(server.to_owned()).or_default().clone()
    }
}

#[async_trait]
impl Addresses for Reachable {
    async fn current(&self, server: &str) -> Result<Address, Error> {
        self.found(server).get_or_try_init(|| search(&*self.finder, &*self.known, server)).await.cloned()
    }

    fn lost(&self, server: &str, address: &Address) {
        let mut found = self.found.lock().unwrap();
        // Another request can have noticed first, and then a new address is here already
        if found.get(server).is_some_and(|found| found.get() == Some(address)) {
            found.remove(server);
        }
    }
}

/// The first of a known server's addresses to answer. All are asked at once
pub(super) async fn search(finder: &dyn Finder, known: &dyn Known, id: &str) -> Result<Address, Error> {
    let server = known.all().await?.into_iter().find(|server| server.id == id);
    let server = server.ok_or_else(|| Error::NotFound { detail: format!("no server {id} on this device") })?;
    let mut problem = Error::Unreachable { detail: "the server has no address".into() };

    let mut answers: FuturesUnordered<_> = server.addresses.iter().map(|address| finder.info(address)).collect();
    while let Some(answer) = answers.next().await {
        match answer.and_then(|info| same(&server, info)) {
            Ok(address) => return Ok(address),
            Err(refused @ Error::UntrustedCertificate { .. }) => problem = refused,
            Err(_) if matches!(problem, Error::UntrustedCertificate { .. }) => {}
            Err(other) => problem = Error::Unreachable { detail: other.detail().into() },
        }
    }
    Err(problem)
}

/// A home address can be a different machine on another network. It must never be sent the token
fn same(server: &Server, info: Info) -> Result<Address, Error> {
    if info.id != server.id {
        return Err(Error::Unreachable { detail: format!("another server answers at {}", info.address) });
    }
    Ok(info.address)
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::{AtomicUsize, Ordering};

    use super::*;

    const HOME: &str = "http://192.168.1.10:8096";
    const PUBLIC: &str = "https://example.com";

    /// Which server is at each address. Nothing answers at any other
    struct Network(Mutex<HashMap<&'static str, &'static str>>, AtomicUsize);

    impl Network {
        fn new(servers: impl IntoIterator<Item = (&'static str, &'static str)>) -> Arc<Self> {
            Arc::new(Self(Mutex::new(servers.into_iter().collect()), AtomicUsize::new(0)))
        }
    }

    #[async_trait]
    impl Finder for Network {
        async fn info(&self, address: &Address) -> Result<Info, Error> {
            self.1.fetch_add(1, Ordering::Relaxed);
            tokio::task::yield_now().await;

            let id = self.0.lock().unwrap().get(address.to_string().as_str()).copied();
            let id = id.ok_or_else(|| Error::Unreachable { detail: "refused".into() })?;
            let version = "12.4.0".parse().unwrap();
            Ok(Info { id: id.into(), name: "Home".into(), version, address: address.clone() })
        }
    }

    struct One(Server);

    #[async_trait]
    impl Known for One {
        async fn all(&self) -> Result<Vec<Server>, Error> {
            Ok(vec![self.0.clone()])
        }

        async fn save(&self, _: &Server) -> Result<(), Error> {
            unreachable!()
        }
    }

    fn reachable(network: Arc<Network>) -> Reachable {
        let addresses = vec![HOME.parse().unwrap(), PUBLIC.parse().unwrap()];
        Reachable::new(network, Arc::new(One(Server { id: "1".into(), name: "Home".into(), addresses })))
    }

    #[tokio::test]
    async fn uses_the_address_that_works() {
        let reachable = reachable(Network::new([(PUBLIC, "1")]));

        assert_eq!(reachable.current("1").await.unwrap().to_string(), PUBLIC);
    }

    #[tokio::test]
    async fn never_uses_another_server_at_the_same_address() {
        let elsewhere = reachable(Network::new([(HOME, "2"), (PUBLIC, "1")]));
        assert_eq!(elsewhere.current("1").await.unwrap().to_string(), PUBLIC);

        let only_another = reachable(Network::new([(HOME, "2")]));
        assert!(matches!(only_another.current("1").await, Err(Error::Unreachable { .. })));
    }

    #[tokio::test]
    async fn requests_share_one_search() {
        let network = Network::new([(HOME, "1")]);
        let reachable = reachable(network.clone());

        let (first, second) = tokio::join!(reachable.current("1"), reachable.current("1"));
        reachable.current("1").await.unwrap();

        assert_eq!(first, second);
        assert_eq!(network.1.load(Ordering::Relaxed), 2, "each address is asked once");
    }

    #[tokio::test]
    async fn looks_again_when_the_address_is_lost() {
        let network = Network::new([(HOME, "1")]);
        let reachable = reachable(network.clone());
        let home = reachable.current("1").await.unwrap();

        *network.0.lock().unwrap() = HashMap::from([(PUBLIC, "1")]);
        reachable.lost("1", &home);
        let public = reachable.current("1").await.unwrap();
        reachable.lost("1", &home); // Late news about the old address changes nothing

        assert_eq!(public.to_string(), PUBLIC);
        assert_eq!(reachable.current("1").await.unwrap(), public);
    }

    #[tokio::test]
    async fn a_failed_search_is_not_kept() {
        let network = Network::new([]);
        let reachable = reachable(network.clone());
        assert!(reachable.current("1").await.is_err());

        network.0.lock().unwrap().insert(HOME, "1");
        assert!(reachable.current("1").await.is_ok());
    }
}
