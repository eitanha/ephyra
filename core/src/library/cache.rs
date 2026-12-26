use std::sync::Arc;

use async_trait::async_trait;

use super::{Cached, Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Source};
use crate::{
    Error,
    cache::{Cache, Key},
};

/// Any source, with a cache in front of it
pub struct WithCaching {
    source: Arc<dyn Source>,
    cache: Arc<Cache>,
}

impl WithCaching {
    pub fn new(source: Arc<dyn Source>, cache: Arc<Cache>) -> Self {
        Self { source, cache }
    }

    /// The stored answer when it is new enough, or else what the server says to `ask`
    async fn get_or_fetch<K: Key>(
        &self,
        key: &K,
        fetch: impl Future<Output = Result<K::Value, Error>> + Send,
    ) -> Result<K::Value, Error> {
        if let Some(answer) = self.cache.get_fresh(key).await {
            return Ok(answer);
        }

        let version = self.cache.version();
        let answer = fetch.await?;
        self.cache.put(key, &answer, version).await;
        Ok(answer)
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

struct Count<'a> {
    filter: &'a Filter,
}

impl Key for Count<'_> {
    type Value = u32;

    fn name(&self) -> String {
        format!("count {:?}", self.filter)
    }
}

struct Genres {
    kind: Kind,
}

impl Key for Genres {
    type Value = Vec<String>;

    fn name(&self) -> String {
        format!("genres {:?}", self.kind)
    }
}

impl Key for ItemId {
    type Value = Details;

    fn name(&self) -> String {
        format!("details {self}")
    }
}

#[async_trait]
impl Source for WithCaching {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.get_or_fetch(&List { query, limit }, self.source.items(query, limit)).await
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        self.get_or_fetch(&Count { filter }, self.source.count(filter)).await
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.get_or_fetch(&Genres { kind }, self.source.genres(kind)).await
    }

    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        self.get_or_fetch(item_id, self.source.details(item_id)).await
    }

    /// Not stored: only the player asks for it, which needs the server anyway
    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error> {
        self.source.intro(version_id).await
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.source.mark(item_id, mark).await?;
        self.cache.invalidate();
        Ok(())
    }
}

#[async_trait]
impl Cached for WithCaching {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>> {
        self.cache.get(&List { query, limit }).await
    }

    async fn cached_count(&self, filter: &Filter) -> Option<u32> {
        self.cache.get(&Count { filter }).await
    }

    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>> {
        self.cache.get(&Genres { kind }).await
    }

    async fn cached_details(&self, item_id: &ItemId) -> Option<Details> {
        self.cache.get(item_id).await
    }

    fn version(&self) -> u64 {
        self.cache.version()
    }

    async fn wait_for_change(&self, since_version: u64) {
        self.cache.wait_for_change(since_version).await;
    }
}
