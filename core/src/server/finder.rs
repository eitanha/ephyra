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
}

/// Finds servers of one kind
#[async_trait]
pub trait Finder: Send + Sync {
    /// Every address that a person can mean by what they typed, the best one first
    fn candidates(&self, input: &str) -> Vec<Address>;

    /// Asks the server at an address who it is. Fails when the core does not work with it
    async fn info(&self, address: &Address) -> Result<Info, Error>;
}
