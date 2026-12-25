//! Known servers: finding them, and choosing which address to use.

mod address;
mod logged;
mod reachable;
mod servers;
mod version;

use async_trait::async_trait;

pub use address::Address;
pub(crate) use logged::Logged;
pub(crate) use reachable::Reachable;
pub use servers::Servers;
pub use version::Version;

use crate::Error;

/// A Jellyfin server, and every address it can be reached at
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Server {
    pub id: String,
    pub name: String,
    pub addresses: Vec<Address>,
}

/// What a server tells anyone who asks
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Info {
    pub id: String,
    pub name: String,
    pub version: Version,
    /// Where it answered, which is not where it was asked if it redirected
    pub address: Address,
}

/// Finds servers
#[async_trait]
pub trait Finder: Send + Sync {
    async fn info(&self, address: &Address) -> Result<Info, Error>;
}

/// Remembers servers
#[async_trait]
pub trait Known: Send + Sync {
    async fn all(&self) -> Result<Vec<Server>, Error>;

    /// Adds the server, or its addresses if it is known already
    async fn save(&self, server: &Server) -> Result<(), Error>;

    /// Deletes the server and its addresses. Fails while someone is signed in on it
    async fn delete(&self, id: &str) -> Result<(), Error>;
}

/// Says where a server is now
#[async_trait]
pub trait Addresses: Send + Sync {
    /// The address that works. Looks for one if there is none yet
    async fn current(&self, server: &str) -> Result<Address, Error>;

    /// The server does not answer at this address any more
    fn lost(&self, server: &str, address: &Address);

    /// This device does not know the server any more
    fn forget(&self, server: &str);
}
