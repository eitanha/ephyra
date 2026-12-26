use std::{
    collections::HashMap,
    sync::{Arc, Mutex},
};

use async_trait::async_trait;
use futures_util::{
    FutureExt, StreamExt,
    future::{BoxFuture, Shared, WeakShared},
    stream::FuturesUnordered,
};

use super::{Address, Addresses, Finder, Info, Server, Store};
use crate::Error;

/// Finds which of a server's addresses works now, by asking all of them who they are.
///
/// Requests made while it looks share one search, and also its failure. The next request after that looks anew.
pub(crate) struct WorkingAddresses {
    finder: Arc<dyn Finder>,
    store: Arc<dyn Store>,
    places: Arc<Mutex<Places>>,
}

type Answer = BoxFuture<'static, Result<Address, Error>>;

/// By the id of the server
#[derive(Default)]
struct Places {
    found: HashMap<String, Address>,
    /// Held by the requests that wait for them, so a search ends when nobody does any more
    searches: HashMap<String, WeakShared<Answer>>,
}

impl Places {
    /// Keeps the answer, unless the server was forgotten meanwhile
    fn finish(&mut self, server: String, answer: &Result<Address, Error>) {
        if self.searches.remove(&server).is_none() {
            return;
        }
        if let Ok(address) = answer {
            self.found.insert(server, address.clone());
        }
    }
}

impl WorkingAddresses {
    pub fn new(finder: Arc<dyn Finder>, store: Arc<dyn Store>) -> Self {
        Self { finder, store, places: Arc::default() }
    }

    /// The search that is on its way, or a new one
    fn search(&self, places: &mut Places, server: &str) -> Shared<Answer> {
        if let Some(search) = places.searches.get(server).and_then(WeakShared::upgrade) {
            return search;
        }
        let new = self.look(server.to_owned()).shared();
        places.searches.extend(new.downgrade().map(|search| (server.to_owned(), search)));
        new
    }

    fn look(&self, server: String) -> Answer {
        let (finder, store, places) = (self.finder.clone(), self.store.clone(), self.places.clone());
        let looking = async move {
            let answer = search(&*finder, &*store, &server).await;
            places.lock().unwrap().finish(server, &answer);
            answer
        };
        looking.boxed()
    }
}

#[async_trait]
impl Addresses for WorkingAddresses {
    async fn current(&self, server: &str) -> Result<Address, Error> {
        let search = {
            let mut places = self.places.lock().unwrap();
            if let Some(address) = places.found.get(server) {
                return Ok(address.clone());
            }
            self.search(&mut places, server)
        };
        search.await
    }

    fn lost(&self, server: &str, address: &Address) {
        let mut places = self.places.lock().unwrap();
        // Another request can have noticed first, and then a new address is here already
        if places.found.get(server) == Some(address) {
            places.found.remove(server);
        }
    }

    fn forget(&self, server: &str) {
        let mut places = self.places.lock().unwrap();
        places.found.remove(server);
        places.searches.remove(server);
    }
}

/// The first of a known server's addresses to answer. All are asked at once
pub(super) async fn search(finder: &dyn Finder, store: &dyn Store, id: &str) -> Result<Address, Error> {
    let server = store.get(id).await?;
    let mut problem = Error::Unreachable { detail: "the server has no address".into() };

    let mut answers: FuturesUnordered<_> = server.addresses.iter().map(|address| finder.info(address)).collect();
    while let Some(answer) = answers.next().await {
        match answer.and_then(|info| same(&server, info)) {
            Ok(address) => return Ok(address),
            Err(refused @ (Error::UntrustedCertificate { .. } | Error::OutdatedServer { .. })) => problem = refused,
            Err(_) if !matches!(problem, Error::Unreachable { .. }) => {}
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
    const OLD: &str = "too old";

    /// Which server is at each address, or [`OLD`]. Nothing answers at any other
    struct Network(Mutex<HashMap<&'static str, &'static str>>, AtomicUsize);

    impl Network {
        fn new(servers: impl IntoIterator<Item = (&'static str, &'static str)>) -> Arc<Self> {
            Arc::new(Self(Mutex::new(servers.into_iter().collect()), AtomicUsize::new(0)))
        }
    }

    #[async_trait]
    impl Finder for Network {
        fn meant_by(&self, _: &str) -> Vec<Address> {
            unreachable!()
        }

        async fn info(&self, address: &Address) -> Result<Info, Error> {
            self.1.fetch_add(1, Ordering::Relaxed);
            tokio::task::yield_now().await;

            let id = self.0.lock().unwrap().get(address.to_string().as_str()).copied();
            let id = id.ok_or_else(|| Error::Unreachable { detail: "refused".into() })?;
            if id == OLD {
                return Err(Error::OutdatedServer { detail: "10.9".into() });
            }
            Ok(Info { id: id.into(), name: "Home".into(), version: "12.4.0".into(), address: address.clone() })
        }
    }

    struct One(Server);

    #[async_trait]
    impl Store for One {
        async fn all(&self) -> Result<Vec<Server>, Error> {
            Ok(vec![self.0.clone()])
        }

        async fn save(&self, _: &Server) -> Result<(), Error> {
            unreachable!()
        }

        async fn delete(&self, _: &str) -> Result<(), Error> {
            unreachable!()
        }
    }

    fn reachable(network: Arc<Network>) -> WorkingAddresses {
        let addresses = vec![HOME.parse().unwrap(), PUBLIC.parse().unwrap()];
        WorkingAddresses::new(network, Arc::new(One(Server { id: "1".into(), name: "Home".into(), addresses })))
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
    async fn says_that_the_server_is_too_old() {
        let old = reachable(Network::new([(HOME, OLD)]));
        assert!(matches!(old.current("1").await, Err(Error::OutdatedServer { .. })));

        let another_is_old = reachable(Network::new([(HOME, OLD), (PUBLIC, "1")]));
        assert_eq!(another_is_old.current("1").await.unwrap().to_string(), PUBLIC);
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
    async fn requests_share_a_failure() {
        let network = Network::new([]);
        let reachable = reachable(network.clone());

        let (first, second) = tokio::join!(reachable.current("1"), reachable.current("1"));

        assert!(first.is_err() && first == second);
        assert_eq!(network.1.load(Ordering::Relaxed), 2, "each address is asked once, not once for each request");
    }

    #[tokio::test]
    async fn a_search_goes_on_when_the_one_who_started_it_leaves() {
        let reachable = reachable(Network::new([(HOME, "1")]));
        let (mut first, mut second) = (reachable.current("1"), reachable.current("1"));
        assert!(futures_util::poll!(&mut first).is_pending());
        assert!(futures_util::poll!(&mut second).is_pending());
        drop(first);

        assert_eq!(second.await.unwrap().to_string(), HOME);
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
    async fn a_forgotten_server_is_looked_for_again() {
        let network = Network::new([(HOME, "1")]);
        let reachable = reachable(network.clone());
        reachable.current("1").await.unwrap();

        *network.0.lock().unwrap() = HashMap::from([(PUBLIC, "1")]);
        reachable.forget("1");

        assert_eq!(reachable.current("1").await.unwrap().to_string(), PUBLIC);
    }

    #[tokio::test]
    async fn what_a_search_finds_after_the_server_was_forgotten_is_not_kept() {
        let network = Network::new([(HOME, "1")]);
        let reachable = reachable(network.clone());
        let mut search = reachable.current("1");
        assert!(futures_util::poll!(&mut search).is_pending());

        reachable.forget("1");
        search.await.unwrap();
        *network.0.lock().unwrap() = HashMap::from([(PUBLIC, "1")]);

        assert_eq!(reachable.current("1").await.unwrap().to_string(), PUBLIC);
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
