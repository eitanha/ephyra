//! What items are, how a page asks for them, and marking them.

mod item;
mod query;

use async_trait::async_trait;

pub use item::{Details, Item, ItemId, Kind, Mark, Person};
pub use query::{Filter, Query, Sort};

use crate::Error;

/// Finds and marks items
#[async_trait]
pub trait Library: Send + Sync {
    /// At most `limit` items. A list that is as long may have more
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
    async fn details(&self, id: &ItemId) -> Result<Details, Error>;
    async fn mark(&self, id: &ItemId, mark: Mark) -> Result<(), Error>;
}

/// A library that also remembers its answers, and knows when they changed
#[async_trait]
pub trait CachedLibrary: Library {
    async fn cached(&self, query: &Query, limit: u32) -> Option<Vec<Item>>;
    async fn cached_details(&self, id: &ItemId) -> Option<Details>;
    /// Goes up with every change
    fn version(&self) -> u64;
    async fn wait_for_change(&self, since: u64);
}
