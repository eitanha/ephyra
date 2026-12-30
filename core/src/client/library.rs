use std::sync::Arc;

use crate::{
    Error,
    library::{Cached, Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Version},
    playback::{Selection, TrackMemory},
    runtime::Runtime,
};

/// A session's library, for the UIs. Passes each call on
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreLibrary"))]
pub struct Library {
    inner: Arc<dyn Cached>,
    tracks: TrackMemory,
    runtime: Runtime,
}

impl Library {
    pub(super) fn new(inner: Arc<dyn Cached>, tracks: TrackMemory, runtime: Runtime) -> Self {
        Self { inner, tracks, runtime }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreLibrary"))]
impl Library {
    /// The stored answer, however old. Never asks the server
    pub async fn cached_items(&self, query: Query, limit: u32) -> Option<Vec<Item>> {
        self.inner.cached_items(&query, limit).await
    }

    pub async fn items(&self, query: Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.inner.items(&query, limit).await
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

    pub async fn cached_details(&self, item_id: ItemId) -> Option<Details> {
        self.inner.cached_details(&item_id).await
    }

    pub async fn details(&self, item_id: ItemId) -> Result<Details, Error> {
        self.inner.details(&item_id).await
    }

    pub async fn intro(&self, version_id: String) -> Result<Option<Intro>, Error> {
        self.inner.intro(&version_id).await
    }

    pub async fn mark(&self, item_id: ItemId, mark: Mark) -> Result<(), Error> {
        let library = self.inner.clone();
        self.runtime.run_command(async move { library.mark(&item_id, mark).await }).await
    }

    /// The user chose this track in a menu. In an episode, the others of its series then start with it too
    pub async fn choose_track(&self, item: Item, version: Version, selection: Selection) -> Result<(), Error> {
        let tracks = self.tracks.clone();
        self.runtime.run_command(async move { tracks.choose(&item, &version, selection).await }).await
    }

    pub fn version(&self) -> u64 {
        self.inner.version()
    }

    pub async fn wait_for_change(&self, since_version: u64) {
        self.inner.wait_for_change(since_version).await;
    }
}
