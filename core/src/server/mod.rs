//! Known servers: finding them, and choosing which address to use.

mod address;
mod connection;
mod finder;
mod logged;
mod reachable;
mod servers;
mod sqlite;
mod store;
mod version;

use async_trait::async_trait;

pub use address::Address;
pub(crate) use connection::{Connection, Failed};
pub use finder::{Finder, Info};
pub(crate) use logged::Logged;
pub(crate) use reachable::Reachable;
pub use servers::Servers;
pub(crate) use sqlite::SqliteStore;
pub use store::Store;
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
