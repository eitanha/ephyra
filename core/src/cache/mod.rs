//! Stores answers, knows which are out of date, and wakes pages when something changes. Never asks the server.

#[expect(clippy::module_inception, reason = "the cache itself, beside the library that uses it")]
mod cache;
mod library;
mod memory;

use std::sync::Arc;

use async_trait::async_trait;
use serde::{Serialize, de::DeserializeOwned};

pub(crate) use cache::Cache;
pub(crate) use library::Cached;
pub use memory::Memory;

/// Keeps text under a name. One that fails acts as if it were empty
#[async_trait]
pub trait Storage: Send + Sync {
    async fn get(&self, key: &str) -> Option<String>;
    async fn put(&self, key: &str, value: &str);
    async fn clear(&self);
}

/// Gives the storage of one account
pub type Storages = Arc<dyn Fn(&str) -> Arc<dyn Storage> + Send + Sync>;

/// Says what is stored, and under which name
pub trait Key: Send + Sync {
    type Value: Serialize + DeserializeOwned + Send + Sync;

    fn name(&self) -> String;
}
