use std::{
    sync::{Arc, Mutex},
    time::Duration,
};

use tokio::{sync::OnceCell, time::timeout};

use super::{Playing, PlayingItems, SavedStop, StopStore};
use crate::{
    Error,
    library::{Item, ItemId},
};

/// How long Play and a mark wait for a playback that closes at the same moment. Provisional
const MAX_CLOSING_TIME: Duration = Duration::from_secs(1);

/// Where the user left each video that the server does not know about yet.
///
/// What is in memory counts. The store is only for the next start of the app, so one that fails loses nothing before that
pub struct SavedStops {
    store: Arc<dyn StopStore>,
    /// Makes the stored answers out of date, and the open pages ask again
    on_change: Arc<dyn Fn() + Send + Sync>,
    stops: Mutex<Stops>,
    /// What plays, or is closing. Its stop is still to come
    unsaved: PlayingItems,
    /// Set once the store was read
    read: OnceCell<()>,
    /// Guards no data, only the order in which the store hears of changes
    writing: tokio::sync::Mutex<()>,
}

#[derive(Default)]
struct Stops {
    saved: Vec<SavedStop>,
    /// The server does not need them any more, but has not answered about their items since. So what is stored is older
    settled: Vec<SavedStop>,
}

impl SavedStops {
    pub fn new(store: Arc<dyn StopStore>, on_change: Arc<dyn Fn() + Send + Sync>) -> Self {
        let (stops, unsaved, read, writing) = Default::default();
        Self { store, on_change, stops, unsaved, read, writing }
    }

    pub async fn all(&self) -> Vec<SavedStop> {
        self.read().await;
        self.stops.lock().unwrap().saved.clone()
    }

    /// Those that are newer than a stored answer: also the ones that the server got after it gave that answer
    pub async fn newer_than_stored(&self) -> Vec<SavedStop> {
        self.read().await;
        let stops = self.stops.lock().unwrap();
        [&stops.saved[..], &stops.settled].concat()
    }

    /// The server does not need them any more, and has not answered about their items since
    pub fn settled(&self) -> Vec<SavedStop> {
        self.stops.lock().unwrap().settled.clone()
    }

    /// The server has now answered about the items of these, so what is stored is newer
    pub fn drop_settled(&self, answered: &[&SavedStop]) {
        self.stops.lock().unwrap().settled.retain(|stop| !answered.contains(&stop));
    }

    /// Until this is dropped, a stop of the item is still to come
    pub fn expect(&self, item: &Item) -> Playing {
        self.unsaved.start(item)
    }

    /// Play and a mark can be pressed before the last playback has closed. For a series, it waits for its episodes
    pub async fn wait_until_saved(&self, item_id: &ItemId) {
        let _ = timeout(MAX_CLOSING_TIME, self.unsaved.wait_until_over(item_id)).await;
    }

    /// Where Play goes on
    pub async fn find(&self, item_id: &ItemId) -> Option<SavedStop> {
        self.wait_until_saved(item_id).await;
        self.all().await.into_iter().find(|stop| stop.report.item_id == *item_id)
    }

    /// Whether exactly this one is still saved
    pub fn contains(&self, stop: &SavedStop) -> bool {
        self.stops.lock().unwrap().saved.contains(stop)
    }

    /// Saves where a playback is that goes on. No page hears of it
    pub async fn save(&self, stop: &SavedStop) {
        self.read().await;
        self.replace(stop);
        self.write(stop).await;
    }

    /// The user left. From now on the pages and Play go on from here
    pub async fn save_last(&self, stop: &SavedStop) {
        self.read().await;
        self.replace(stop);
        (self.on_change)();
        self.write(stop).await;
    }

    /// The server has it, or something newer. A newer one of the same item stays. The stored answers do not have it yet, so
    /// over those it stays too, or a page would go back to where the user was before
    pub async fn forget(&self, stop: &SavedStop) {
        {
            let mut stops = self.stops.lock().unwrap();
            let settled: Vec<_> = stops.saved.extract_if(.., |other| other == stop).collect();
            stops.settled.extend(settled);
            // Before anyone can see that it is gone, or they could go on from a stored answer that is older
            (self.on_change)();
        }
        let _order = self.writing.lock().await;
        let _ = self.store.delete(stop).await; // It was logged
    }

    /// Forgets that of an item, or those of the episodes in it
    pub async fn forget_in(&self, item_id: &ItemId) {
        for stop in self.all().await.iter().filter(|stop| stop.is_in(item_id)) {
            self.forget(stop).await;
        }
    }

    /// Tries again the next time when it fails
    async fn read(&self) {
        let read = self.read.get_or_try_init(async || {
            let stored = self.store.all().await?;
            let mut stops = self.stops.lock().unwrap();
            let is_new =
                |stop: &SavedStop| !stops.saved.iter().any(|other| other.report.item_id == stop.report.item_id);
            let stored: Vec<_> = stored.into_iter().filter(is_new).collect();
            stops.saved.extend(stored);
            Ok::<_, Error>(())
        });
        let _ = read.await; // It was logged
    }

    fn replace(&self, stop: &SavedStop) {
        let mut stops = self.stops.lock().unwrap();
        let is_other = |other: &SavedStop| other.report.item_id != stop.report.item_id;
        stops.saved.retain(is_other);
        stops.settled.retain(is_other);
        stops.saved.push(stop.clone());
    }

    async fn write(&self, stop: &SavedStop) {
        let _order = self.writing.lock().await;
        // It can have waited for its turn, and be gone by now
        if self.contains(stop) {
            let _ = self.store.save(stop).await; // It was logged
        }
    }
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::Ordering;

    use crate::playback::fakes::{Tv, stop};

    #[tokio::test]
    async fn a_newer_one_takes_the_place_of_an_older_one() {
        let tv = Tv::new();
        let (old, new) = (stop("m1", 100, 0, &[]), stop("m1", 200, 5, &[]));
        tv.stops.save(&old).await;
        tv.stops.save(&new).await;
        assert_eq!((tv.stops.all().await, tv.stored()), (vec![new.clone()], vec![200]));

        tv.stops.forget(&old).await;
        tv.stops.write(&old).await; // It had to wait for the disk
        assert_eq!((tv.stops.all().await, tv.stored()), (vec![new.clone()], vec![200]));

        tv.stops.forget(&new).await;
        assert_eq!((tv.stops.all().await, tv.stored()), (vec![], vec![]));
    }

    #[tokio::test]
    async fn the_pages_ask_again_once_for_each_change() {
        let tv = Tv::new();
        let changes = || tv.changes.load(Ordering::Relaxed);

        tv.stops.save_last(&stop("m1", 100, 0, &[])).await;
        assert_eq!(changes(), 1);
        tv.stops.forget(&stop("m1", 100, 0, &[])).await;
        assert_eq!(changes(), 2);
    }

    #[tokio::test]
    async fn a_store_that_fails_loses_nothing_before_the_app_closes() {
        let tv = Tv::new();
        *tv.store.stops.lock().unwrap() = vec![stop("m1", 100, 0, &[]), stop("m2", 200, 0, &[])];
        tv.store.fails.store(true, Ordering::Relaxed);

        tv.stops.save_last(&stop("m1", 150, 5, &[])).await;
        assert_eq!(tv.stops.all().await, [stop("m1", 150, 5, &[])]);

        tv.store.fails.store(false, Ordering::Relaxed);
        let positions: Vec<_> = tv.stops.all().await.iter().map(|stop| stop.report.position.as_secs()).collect();
        assert_eq!(positions, [150, 200], "it is read again, and what is in memory is newer");
    }
}
