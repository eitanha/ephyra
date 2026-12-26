use async_trait::async_trait;

use super::Address;
use crate::Error;

/// What a server tells anyone who asks
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Info {
    pub id: String,
    pub name: String,
    /// For the log
    pub version: String,
    /// Where it answered, which is not where it was asked if it redirected
    pub address: Address,
    /// Why the core does not work with it, when it is too old
    pub outdated: Option<String>,
}

impl Info {
    /// Fails when the server is too old. Ask this only of the server that is meant, since any other can answer at its address
    pub fn ensure_supported(self) -> Result<Self, Error> {
        match self.outdated {
            Some(detail) => Err(Error::OutdatedServer { detail }),
            None => Ok(self),
        }
    }
}

/// Finds servers of one kind
#[async_trait]
pub trait Finder: Send + Sync {
    /// Every address that a person can mean by what they typed, the best one first
    fn candidates(&self, input: &str) -> Vec<Address>;

    /// Asks the server at an address who it is. One that is too old answers too, and says so in [`Info::outdated`]
    async fn info(&self, address: &Address) -> Result<Info, Error>;
}
