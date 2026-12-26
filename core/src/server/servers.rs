use std::sync::Arc;

use futures_util::{StreamExt, stream::FuturesOrdered};

use super::{Finder, Info, Server, Store, working_addresses};
use crate::Error;

/// The servers this device knows
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreServers"))]
pub struct Servers {
    finder: Arc<dyn Finder>,
    store: Arc<dyn Store>,
}

impl Servers {
    pub(crate) fn new(finder: Arc<dyn Finder>, store: Arc<dyn Store>) -> Self {
        Self { finder, store }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreServers"))]
impl Servers {
    /// The servers that were added on this device, the first one first
    pub async fn saved(&self) -> Result<Vec<Server>, Error> {
        self.store.all().await
    }

    /// Finds the server at an address as a person types it, and remembers it. The scheme and the port can be missing
    pub async fn add(&self, address: String) -> Result<Server, Error> {
        let server = self.find(&address).await?;
        self.store.save(&server).await?;
        Ok(server)
    }

    /// Asks a server that was added before whether it answers now. The error says why it does not
    pub async fn check_connection(&self, server_id: String) -> Result<(), Error> {
        working_addresses::find_working(&*self.finder, &*self.store, &server_id).await.map(drop)
    }
}

impl Servers {
    async fn find(&self, address: &str) -> Result<Server, Error> {
        let candidates = self.finder.candidates(address);
        let mut errors = Vec::new();

        // All are asked at once, but the answers are read in order, so the best one wins
        let mut answers: FuturesOrdered<_> = candidates.iter().map(|address| self.finder.info(address)).collect();
        while let Some(answer) = answers.next().await {
            match answer.and_then(Info::ensure_supported) {
                Ok(Info { id, name, address, .. }) => return Ok(Server { id, name, addresses: vec![address] }),
                Err(error) => errors.push(error),
            }
        }

        let invalid_address = || Error::NotFound { detail: format!("{address:?} is not an address") };
        Err(errors.into_iter().max_by_key(specificity).unwrap_or_else(invalid_address))
    }
}

/// How much an error tells the user. When no address works, the one that tells the most is shown
fn specificity(error: &Error) -> u8 {
    match error {
        Error::OutdatedServer { .. } => 4,
        Error::UntrustedCertificate { .. } => 3,
        Error::Server { .. } => 2,
        Error::NotFound { .. } => 1,
        _ => 0,
    }
}

#[cfg(test)]
mod tests {
    use std::{collections::HashMap, sync::Mutex};

    use async_trait::async_trait;

    use super::*;
    use crate::server::Address;

    /// Answers with what it was given, and with nothing at any other address. What is typed can mean HTTPS or HTTP
    struct Fake(HashMap<&'static str, Result<Info, Error>>);

    #[async_trait]
    impl Finder for Fake {
        fn candidates(&self, input: &str) -> Vec<Address> {
            ["https", "http"].iter().filter_map(|scheme| format!("{scheme}://{input}").parse().ok()).collect()
        }

        async fn info(&self, address: &Address) -> Result<Info, Error> {
            let nothing = Err(Error::Unreachable { detail: "refused".into() });
            self.0.get(address.to_string().as_str()).cloned().unwrap_or(nothing)
        }
    }

    /// The servers that were saved
    #[derive(Default)]
    struct Memory(Mutex<Vec<Server>>);

    #[async_trait]
    impl Store for Memory {
        async fn all(&self) -> Result<Vec<Server>, Error> {
            Ok(self.0.lock().unwrap().clone())
        }

        async fn save(&self, server: &Server) -> Result<(), Error> {
            self.0.lock().unwrap().push(server.clone());
            Ok(())
        }

        async fn delete(&self, id: &str) -> Result<(), Error> {
            self.0.lock().unwrap().retain(|server| server.id != id);
            Ok(())
        }
    }

    fn info(address: &str) -> Result<Info, Error> {
        Ok(Info {
            id: "1".into(),
            name: "Home".into(),
            version: "12.4.0".into(),
            address: address.parse().unwrap(),
            outdated: None,
        })
    }

    async fn add(
        input: &str,
        answers: impl IntoIterator<Item = (&'static str, Result<Info, Error>)>,
    ) -> Result<Server, Error> {
        let servers = Servers::new(Arc::new(Fake(HashMap::from_iter(answers))), Arc::new(Memory::default()));
        let added = servers.add(input.into()).await;

        let expected = added.clone().ok().into_iter().collect::<Vec<_>>();
        assert_eq!(servers.saved().await, Ok(expected), "remembers a server, and never a failure");
        added
    }

    #[tokio::test]
    async fn finds_what_the_person_can_mean() {
        let server = add("home.lan", [("http://home.lan", info("http://home.lan"))]).await.unwrap();

        assert_eq!(server.name, "Home");
        assert_eq!(server.addresses, ["http://home.lan".parse().unwrap()]);
    }

    #[tokio::test]
    async fn says_whether_a_server_answers_now() {
        let known = Arc::new(Memory::default());
        let on = Fake(HashMap::from([("http://home.lan", info("http://home.lan"))]));
        let on = Servers::new(Arc::new(on), known.clone());
        on.add("home.lan".into()).await.unwrap();
        let off = Servers::new(Arc::new(Fake(HashMap::new())), known);

        assert_eq!(on.check_connection("1".into()).await, Ok(()));
        assert!(matches!(off.check_connection("1".into()).await, Err(Error::Unreachable { .. })));
        assert!(matches!(on.check_connection("2".into()).await, Err(Error::NotFound { .. })), "it was never added");
    }

    #[tokio::test]
    async fn prefers_the_best_address() {
        let both = [("http://home.lan", info("http://home.lan")), ("https://home.lan", info("https://home.lan"))];

        assert_eq!(add("home.lan", both).await.unwrap().addresses, ["https://home.lan".parse().unwrap()]);
    }

    #[tokio::test]
    async fn keeps_the_address_it_was_sent_to() {
        let moved = [("http://home.lan", info("https://home.lan/jellyfin"))];

        assert_eq!(add("home.lan", moved).await.unwrap().addresses, ["https://home.lan/jellyfin".parse().unwrap()]);
    }

    #[tokio::test]
    async fn returns_the_error_that_tells_the_most() {
        let other_site = [("http://home.lan", Err(Error::NotFound { detail: "not Jellyfin".into() }))];

        let old = [
            ("https://home.lan", info("https://home.lan").map(|info| Info { outdated: Some("10.9".into()), ..info })),
            ("http://home.lan", Err(Error::Server { detail: "starting".into() })),
        ];

        assert!(matches!(add("home.lan", other_site).await, Err(Error::NotFound { .. })));
        assert!(matches!(add("home.lan", old).await, Err(Error::OutdatedServer { .. })));
        assert!(matches!(add("home.lan", []).await, Err(Error::Unreachable { .. })));
        assert!(matches!(add("not an address", []).await, Err(Error::NotFound { .. })));
    }
}
