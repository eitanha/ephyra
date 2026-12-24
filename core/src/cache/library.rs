use std::sync::Arc;

use async_trait::async_trait;

use super::{Cache, Key};
use crate::{
    Error,
    media::{CachedLibrary, Details, Item, ItemId, Library, Mark, Query},
};

/// Any library, with a cache in front of it
pub struct Cached {
    library: Arc<dyn Library>,
    cache: Arc<Cache>,
}

impl Cached {
    pub fn new(library: Arc<dyn Library>, cache: Arc<Cache>) -> Self {
        Self { library, cache }
    }
}

/// The answer to one question for a list
struct List<'a> {
    query: &'a Query,
    limit: u32,
}

impl Key for List<'_> {
    type Value = Vec<Item>;

    fn name(&self) -> String {
        format!("list {} {:?}", self.limit, self.query)
    }
}

impl Key for ItemId {
    type Value = Details;

    fn name(&self) -> String {
        format!("details {self}")
    }
}

#[async_trait]
impl Library for Cached {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let key = List { query, limit };
        if let Some(items) = self.cache.fresh(&key).await {
            return Ok(items);
        }

        let version = self.cache.version();
        let items = self.library.find(query, limit).await?;
        self.cache.put(&key, &items, version).await;
        Ok(items)
    }

    async fn details(&self, id: &ItemId) -> Result<Details, Error> {
        if let Some(details) = self.cache.fresh(id).await {
            return Ok(details);
        }

        let version = self.cache.version();
        let details = self.library.details(id).await?;
        self.cache.put(id, &details, version).await;
        Ok(details)
    }

    async fn mark(&self, id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.library.mark(id, mark).await?;
        self.cache.invalidate();
        Ok(())
    }
}

#[async_trait]
impl CachedLibrary for Cached {
    async fn cached(&self, query: &Query, limit: u32) -> Option<Vec<Item>> {
        self.cache.stored(&List { query, limit }).await
    }

    async fn cached_details(&self, id: &ItemId) -> Option<Details> {
        self.cache.stored(id).await
    }

    fn version(&self) -> u64 {
        self.cache.version()
    }

    async fn wait_for_change(&self, since: u64) {
        self.cache.wait_for_change(since).await;
    }
}
