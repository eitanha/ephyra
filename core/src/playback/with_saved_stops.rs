use std::sync::Arc;

use async_trait::async_trait;

use super::{SavedStop, SavedStops, StopSender};
use crate::{
    Error,
    library::{Cached, Details, Filter, Item, ItemId, Kind, Query, Source},
    runtime::Runtime,
};

/// The library with the saved stops in it: shows where the user left something while the server does not have it yet.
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

    /// What the library answered. `stops` and `settled` are from before it was asked
    fn receive(&self, stops: &[SavedStop], settled: &[SavedStop], mut items: Vec<&mut Item>) {
        let is_answered = |stop: &&SavedStop| items.iter().any(|item| item.id == stop.report.item_id);
        self.stops.drop_settled(&settled.iter().filter(is_answered).collect::<Vec<_>>());

        if !stops.is_empty() {
            // The answer is 30 seconds old at most, so the server is probably there. Nobody waits for this
            let sender = self.sender.clone();
            self.runtime.spawn(async move { sender.send_saved().await });
        }
        apply(stops, items.iter_mut().map(|item| &mut **item));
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
        let (stops, settled) = (self.stops.all().await, self.stops.settled());
        let mut items = self.library.items(query, limit).await?;
        self.receive(&stops, &settled, items.iter_mut().collect());
        Ok(items)
    }

    async fn count(&self, filter: &Filter) -> Result<u32, Error> {
        self.library.count(filter).await
    }

    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error> {
        self.library.genres(kind).await
    }

    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        let (stops, settled) = (self.stops.all().await, self.stops.settled());
        let mut details = self.library.details(item_id).await?;
        self.receive(&stops, &settled, vec![&mut details.item]);
        Ok(details)
    }
}

#[async_trait]
impl Cached for WithSavedStops {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>> {
        let stops = self.stops.newer_than_stored().await;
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
        let stops = self.stops.newer_than_stored().await;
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

#[cfg(test)]
mod tests {
    use super::*;
    use crate::playback::fakes::{Tv, item, stop};

    fn list() -> Query {
        Query::Items(Filter::default())
    }

    fn position(items: &[Item]) -> u64 {
        items[0].position.as_secs()
    }

    #[tokio::test]
    async fn a_page_does_not_go_back_to_the_old_position_when_the_stop_arrives() {
        let tv = Tv::new();
        let says =
            |position, last_played| *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", position, last_played)));
        let saved = stop("m1", 900, 1000, &[]);
        says(50, Some(400));
        tv.stops.save_last(&saved).await;
        assert_eq!(position(&tv.library.items(&list(), 1).await.unwrap()), 900, "and 50 is stored");

        tv.stops.forget(&saved).await;
        assert_eq!(position(&tv.library.cached_items(&list(), 1).await.unwrap()), 900);

        // Somebody set it to unwatched, so it has no date to compare
        says(0, None);
        assert_eq!(position(&tv.library.items(&list(), 1).await.unwrap()), 0);
        assert_eq!(position(&tv.library.cached_items(&list(), 1).await.unwrap()), 0, "the server has answered since");
    }
}
