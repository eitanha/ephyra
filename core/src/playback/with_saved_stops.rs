use std::sync::Arc;

use async_trait::async_trait;

use super::{SavedStop, SavedStops, StopSender};
use crate::{
    Error,
    library::{Cached, Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Source},
    runtime::Runtime,
};

/// Shows where the user left something, also while the server does not have it yet.
///
/// It is in front of the cache, so what is stored is only ever what the server said
pub struct WithSavedStops {
    library: Arc<dyn Cached>,
    stops: Arc<SavedStops>,
    sender: Arc<StopSender>,
    runtime: Runtime,
}

impl WithSavedStops {
    pub fn new(library: Arc<dyn Cached>, stops: Arc<SavedStops>, sender: Arc<StopSender>, runtime: Runtime) -> Self {
        Self { library, stops, sender, runtime }
    }

    /// The server answers, so it can have what is saved now. Nobody waits for that
    fn send(&self, stops: &[SavedStop]) {
        if !stops.is_empty() {
            let sender = self.sender.clone();
            self.runtime.spawn(async move { sender.send_saved().await });
        }
    }
}

/// Most of the time nothing is saved
fn apply<'a>(stops: &[SavedStop], items: impl IntoIterator<Item = &'a mut Item>) {
    if stops.is_empty() {
        return;
    }
    for item in items {
        if let Some(stop) = stops.iter().find(|stop| stop.report.item_id == item.id) {
            item.position = stop.position(item);
        }
    }
}

/// What is saved is read before the library is asked: when it is gone by then, the stored answers are out of date already
#[async_trait]
impl Source for WithSavedStops {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let stops = self.stops.all().await;
        let mut items = self.library.items(query, limit).await?;
        self.send(&stops);
        apply(&stops, &mut items);
        Ok(items)
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        self.library.count(filter).await
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.library.genres(kind).await
    }

    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        let stops = self.stops.all().await;
        let mut details = self.library.details(item_id).await?;
        self.send(&stops);
        apply(&stops, [&mut details.item]);
        Ok(details)
    }

    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error> {
        self.library.intro(version_id).await
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        match mark {
            Mark::Watched(watched) => self.sender.mark(self.library.as_ref(), item_id, watched).await,
            Mark::Favorite(_) => self.library.mark(item_id, mark).await,
        }
    }
}

#[async_trait]
impl Cached for WithSavedStops {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>> {
        let stops = self.stops.all().await;
        let mut items = self.library.cached_items(query, limit).await?;
        apply(&stops, &mut items);
        Some(items)
    }

    async fn cached_count(&self, filter: &Filter) -> Option<u32> {
        self.library.cached_count(filter).await
    }

    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>> {
        self.library.cached_genres(kind).await
    }

    async fn cached_details(&self, item_id: &ItemId) -> Option<Details> {
        let stops = self.stops.all().await;
        let mut details = self.library.cached_details(item_id).await?;
        apply(&stops, [&mut details.item]);
        Some(details)
    }

    fn version(&self) -> u64 {
        self.library.version()
    }

    async fn wait_for_change(&self, since_version: u64) {
        self.library.wait_for_change(since_version).await;
    }
}
