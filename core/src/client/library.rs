use std::sync::Arc;

use crate::{
    Error,
    media::{CachedLibrary, Details, Filter, Intro, Item, ItemId, Kind, Mark, Query},
    runtime::Runtime,
};

/// A session's library, for the UIs. Passes each call on
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreLibrary"))]
pub struct Library {
    inner: Arc<dyn CachedLibrary>,
    runtime: Runtime,
}

impl Library {
    pub(super) fn new(inner: Arc<dyn CachedLibrary>, runtime: Runtime) -> Self {
        Self { inner, runtime }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreLibrary"))]
impl Library {
    /// The stored answer, however old. Never asks the server
    pub async fn cached(&self, query: Query, limit: u32) -> Option<Vec<Item>> {
        self.inner.cached(&query, limit).await
    }

    pub async fn find(&self, query: Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.inner.find(&query, limit).await
    }

    pub async fn cached_count(&self, filter: Filter) -> Option<u32> {
        self.inner.cached_count(&filter).await
    }

    pub async fn count(&self, filter: Filter) -> Result<u32, Error> {
        self.inner.count(&filter).await
    }

    pub async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>> {
        self.inner.cached_genres(kind).await
    }

    pub async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.inner.genres(kind).await
    }

    pub async fn cached_details(&self, id: ItemId) -> Option<Details> {
        self.inner.cached_details(&id).await
    }

    pub async fn details(&self, id: ItemId) -> Result<Details, Error> {
        self.inner.details(&id).await
    }

    pub async fn intro(&self, version: String) -> Result<Option<Intro>, Error> {
        self.inner.intro(&version).await
    }

    pub async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
        let library = self.inner.clone();
        self.runtime.command(async move { library.mark(&id, mark).await }).await
    }

    pub fn version(&self) -> u64 {
        self.inner.version()
    }

    pub async fn wait_for_change(&self, since: u64) {
        self.inner.wait_for_change(since).await;
    }
}
