use std::sync::Arc;

use futures_util::{StreamExt, stream::FuturesOrdered};

use super::{Address, Finder, Info, Server, Store, Version, address_finder};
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
    pub async fn remembered(&self) -> Result<Vec<Server>, Error> {
        self.store.all().await
    }

    /// Finds the server at an address as a person types it, and remembers it. The scheme and the port can be missing
    pub async fn add(&self, address: String) -> Result<Server, Error> {
        let server = self.find(&address).await?;
        self.store.save(&server).await?;
        Ok(server)
    }

    /// Asks a server that was added before whether it answers now. The problem says why it does not
    pub async fn check(&self, server: String) -> Result<(), Error> {
        address_finder::search(&*self.finder, &*self.store, &server).await.map(drop)
    }
}

impl Servers {
    async fn find(&self, address: &str) -> Result<Server, Error> {
        let meant = Address::meant_by(address);
        let mut problems = Vec::new();

        // All are asked at once, but the answers are read in order, so HTTPS wins if both work
        let mut answers: FuturesOrdered<_> = meant.iter().map(|address| self.finder.info(address)).collect();
        while let Some(answer) = answers.next().await {
            match answer.and_then(supported) {
                Ok(server) => return Ok(server),
                Err(problem) => problems.push(problem),
            }
        }

        let not_an_address = || Error::NotFound { detail: format!("{address:?} is not an address") };
        Err(problems.into_iter().max_by_key(clarity).unwrap_or_else(not_an_address))
    }
}

fn supported(info: Info) -> Result<Server, Error> {
    if info.version < Version::OLDEST {
        let detail = format!("the server has version {}, and {} or newer is needed", info.version, Version::OLDEST);
        return Err(Error::OutdatedServer { detail });
    }
    Ok(Server { id: info.id, name: info.name, addresses: vec![info.address] })
}

/// How much a problem tells the user. When no address works, the one that tells the most is shown
fn clarity(problem: &Error) -> u8 {
    match problem {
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

    /// Answers with what it was given, and with nothing at any other address
    struct Fake(HashMap<&'static str, Result<Info, Error>>);

    #[async_trait]
    impl Finder for Fake {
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

    fn info(address: &str, version: &str) -> Result<Info, Error> {
        Ok(Info {
            id: "1".into(),
            name: "Home".into(),
            version: version.parse().unwrap(),
            address: address.parse().unwrap(),
        })
    }

    async fn add(
        typed: &str,
        answers: impl IntoIterator<Item = (&'static str, Result<Info, Error>)>,
    ) -> Result<Server, Error> {
        let servers = Servers::new(Arc::new(Fake(HashMap::from_iter(answers))), Arc::new(Memory::default()));
        let added = servers.add(typed.into()).await;

        let expected = added.clone().ok().into_iter().collect::<Vec<_>>();
        assert_eq!(servers.remembered().await, Ok(expected), "remembers a server, and never a failure");
        added
    }

    #[tokio::test]
    async fn finds_the_missing_port() {
        let server =
            add("home.lan", [("http://home.lan:8096", info("http://home.lan:8096", "10.10.7"))]).await.unwrap();

        assert_eq!(server.name, "Home");
        assert_eq!(server.addresses, ["http://home.lan:8096".parse().unwrap()]);
    }

    #[tokio::test]
    async fn says_whether_a_server_answers_now() {
        let known = Arc::new(Memory::default());
        let on = Fake(HashMap::from([("http://home.lan:8096", info("http://home.lan:8096", "12.4.0"))]));
        let on = Servers::new(Arc::new(on), known.clone());
        on.add("home.lan".into()).await.unwrap();
        let off = Servers::new(Arc::new(Fake(HashMap::new())), known);

        assert_eq!(on.check("1".into()).await, Ok(()));
        assert!(matches!(off.check("1".into()).await, Err(Error::Unreachable { .. })));
        assert!(matches!(on.check("2".into()).await, Err(Error::NotFound { .. })), "it was never added");
    }

    #[tokio::test]
    async fn prefers_https() {
        let both = [
            ("http://home.lan:8096", info("http://home.lan:8096", "12.4.0")),
            ("https://home.lan", info("https://home.lan", "12.4.0")),
        ];

        assert_eq!(add("home.lan", both).await.unwrap().addresses, ["https://home.lan".parse().unwrap()]);
    }

    #[tokio::test]
    async fn keeps_the_address_it_was_sent_to() {
        let moved = [("http://home.lan:8096", info("https://home.lan/jellyfin", "12.4.0"))];

        assert_eq!(
            add("home.lan:8096", moved).await.unwrap().addresses,
            ["https://home.lan/jellyfin".parse().unwrap()]
        );
    }

    #[tokio::test]
    async fn refuses_an_old_server() {
        let old = [("http://home.lan:8096", info("http://home.lan:8096", "10.9.11"))];

        assert!(matches!(add("home.lan", old).await, Err(Error::OutdatedServer { .. })));
    }

    #[tokio::test]
    async fn returns_the_problem_that_tells_the_most() {
        let other_site = [("http://home.lan", Err(Error::NotFound { detail: "not Jellyfin".into() }))];

        assert!(matches!(add("home.lan", other_site).await, Err(Error::NotFound { .. })));
        assert!(matches!(add("home.lan", []).await, Err(Error::Unreachable { .. })));
        assert!(matches!(add("not an address", []).await, Err(Error::NotFound { .. })));
    }
}
