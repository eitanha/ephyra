use std::sync::Arc;

use async_trait::async_trait;

use super::{Cache, Key};
use crate::{
    Error,
    media::{CachedLibrary, Details, Filter, Intro, Item, ItemId, Kind, Library, Mark, Query},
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

    /// The stored answer when it is new enough, or else what the server says to `ask`
    async fn answer<K: Key>(
        &self,
        key: &K,
        ask: impl Future<Output = Result<K::Value, Error>> + Send,
    ) -> Result<K::Value, Error> {
        if let Some(answer) = self.cache.fresh(key).await {
            return Ok(answer);
        }

        let version = self.cache.version();
        let answer = ask.await?;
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
impl Library for Cached {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.answer(&List { query, limit }, self.library.find(query, limit)).await
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        self.answer(&Count { filter }, self.library.count(filter)).await
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.answer(&Genres { kind }, self.library.genres(kind)).await
    }

    async fn details(&self, id: &ItemId) -> Result<Details, Error> {
        self.answer(id, self.library.details(id)).await
    }

    /// Not stored: only the player asks for it, which needs the server anyway
    async fn intro(&self, version: &str) -> Result<Option<Intro>, Error> {
        self.library.intro(version).await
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

    async fn cached_count(&self, filter: &Filter) -> Option<u32> {
        self.cache.stored(&Count { filter }).await
    }

    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>> {
        self.cache.stored(&Genres { kind }).await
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
