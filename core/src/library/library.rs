use async_trait::async_trait;

use super::{Details, Filter, Intro, Item, ItemId, Kind, Mark, Query};
use crate::Error;

/// Where the library comes from: finds items and marks them
#[async_trait]
pub trait Source: Send + Sync {
    /// At most `limit` items. A list that is as long may have more
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
    /// How many items there are
    async fn count(&self, filter: &Filter) -> Result<u32, Error>;
    /// The genres that items of this kind have, by name
    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error>;
    async fn details(&self, item_id: &ItemId) -> Result<Details, Error>;
    /// Where the intro of one file is, when the server has marked it. `version_id` is the file's id
    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error>;
    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error>;
}

/// A source that also remembers its answers, and knows when they changed
#[async_trait]
pub trait Cached: Source {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>>;
    async fn cached_count(&self, filter: &Filter) -> Option<u32>;
    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>>;
    async fn cached_details(&self, item_id: &ItemId) -> Option<Details>;
    /// Goes up with every change
    fn version(&self) -> u64;
    async fn wait_for_change(&self, since_version: u64);
}
