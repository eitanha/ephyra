use async_trait::async_trait;

use super::{Address, Version};
use crate::Error;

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
