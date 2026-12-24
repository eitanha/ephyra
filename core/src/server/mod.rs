//! Known servers: finding them, and choosing which address to use.

mod address;
mod logged;
mod servers;
mod version;

use async_trait::async_trait;

pub use address::Address;
pub(crate) use logged::Logged;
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
