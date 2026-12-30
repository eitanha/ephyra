use std::sync::Arc;

use async_trait::async_trait;

use super::{SavedStop, SavedStops, StopSender};
use crate::{
    Error,
    library::{Cached, Details, Filter, Intro, Item, ItemId, Kind, Mark, Query, Source},
    runtime::Runtime,
};

/// The library with the saved stops in it: shows where the user left something while the server does not have it yet, and
/// forgets it with a mark.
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

    /// After that it does not matter any more where the user was in it
    async fn mark_watched(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.stops.wait_until_saved(item_id).await;
        let _paused = self.sender.pause().await;
        self.library.mark(item_id, mark).await?;
        self.stops.forget_in(item_id).await;
        Ok(())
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

    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error> {
        self.library.intro(version_id).await
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        match mark {
            Mark::Watched(_) => self.mark_watched(item_id, mark).await,
            Mark::Favorite(_) => self.library.mark(item_id, mark).await,
        }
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
    use std::sync::atomic::Ordering;

    use tokio::time::{Duration, sleep};

    use super::*;
    use crate::playback::fakes::{Tv, item, leave_at, stop};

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

    #[tokio::test(start_paused = true)]
    async fn no_stop_follows_a_mark() {
        for marked in ["m1", "series"] {
            for is_closing in [false, true] {
                let tv = Tv::new();
                let (playback, reporting) = tv.play("m1", 100).await;
                sleep(Duration::from_millis(100)).await;
                playback.send_modify(|report| report.paused = true);
                sleep(Duration::from_millis(100)).await;
                tokio::spawn(async move {
                    // The page of the player can go away slowly. Then its stop waits for the report of the pause
                    sleep(Duration::from_millis(if is_closing { 500 } else { 0 })).await;
                    leave_at(playback, 700);
                });
                sleep(Duration::from_millis(100)).await;
                assert_eq!(tv.stored().is_empty(), is_closing);

                tv.library.mark(&ItemId(marked.into()), Mark::Watched(true)).await.unwrap();

                assert_eq!(reporting.await.unwrap(), Ok(()));
                assert_eq!(tv.server.heard_in_order(), [("start", 100), ("progress", 100), ("mark", 0)]);
                assert_eq!(tv.stored(), [0; 0]);
            }
        }
    }

    #[tokio::test(start_paused = true)]
    async fn no_stop_is_sent_while_the_server_works_on_a_mark() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1, Ordering::Relaxed);
        let (playback, reporting) = tv.play("m1", 100).await;
        sleep(Duration::from_millis(100)).await;
        leave_at(playback, 700);
        sleep(Duration::from_millis(900)).await; // The next attempt is a second after the first

        tv.library.mark(&ItemId("m1".into()), Mark::Watched(true)).await.unwrap();

        assert_eq!(reporting.await.unwrap(), Ok(()));
        assert_eq!(tv.server.heard_in_order(), [("start", 100), ("stop", 700), ("mark", 0)]);
    }
}
