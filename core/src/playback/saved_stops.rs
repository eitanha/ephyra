use std::{
    sync::{Arc, Mutex},
    time::Duration,
};

use tokio::{sync::OnceCell, time::timeout};

use super::{Playing, PlayingItems, SavedStop, StopStore};
use crate::{Error, library::ItemId};

/// How long Play waits for the playback before it, which closes at the same moment. Provisional
const MAX_CLOSING_TIME: Duration = Duration::from_secs(1);

/// Where the user left each video that the server does not know about yet.
///
/// What is in memory counts. The store is only for the next start of the app, so one that fails loses nothing before that
pub struct SavedStops {
    store: Arc<dyn StopStore>,
    /// Makes the stored answers out of date, and the open pages ask again
    on_change: Arc<dyn Fn() + Send + Sync>,
    stops: Mutex<Vec<SavedStop>>,
    /// What plays, or is closing. Its stop is still to come
    unsaved: PlayingItems,
    /// Set once the store was read
    read: OnceCell<()>,
    /// Guards no data, only the order in which the store hears of changes
    writing: tokio::sync::Mutex<()>,
}

impl SavedStops {
    pub fn new(store: Arc<dyn StopStore>, on_change: Arc<dyn Fn() + Send + Sync>) -> Self {
        let (stops, unsaved, read, writing) = Default::default();
        Self { store, on_change, stops, unsaved, read, writing }
    }

    pub async fn all(&self) -> Vec<SavedStop> {
        self.read().await;
        self.stops.lock().unwrap().clone()
    }

    /// Until this is dropped, a stop of the item is still to come
    pub fn expect(&self, item_id: ItemId) -> Playing {
        self.unsaved.start(item_id)
    }

    /// Where Play goes on. It can be pressed before the last playback has closed
    pub async fn find(&self, item_id: &ItemId) -> Option<SavedStop> {
        let _ = timeout(MAX_CLOSING_TIME, self.unsaved.wait_until_over(item_id)).await;
        self.all().await.into_iter().find(|stop| stop.report.item_id == *item_id)
    }

    /// Whether exactly this one is still saved
    pub fn contains(&self, stop: &SavedStop) -> bool {
        self.stops.lock().unwrap().contains(stop)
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

    /// The server has it, or something newer. A newer one of the same item stays
    pub async fn forget(&self, stop: &SavedStop) {
        {
            let mut stops = self.stops.lock().unwrap();
            stops.retain(|other| other != stop);
            // Before anyone can see that it is gone, or they could go on from a stored answer that is older
            (self.on_change)();
        }
        let _order = self.writing.lock().await;
        let _ = self.store.delete(stop).await; // It was logged
    }

    /// Tries again the next time when it fails
    async fn read(&self) {
        let read = self.read.get_or_try_init(async || {
            let stored = self.store.all().await?;
            let mut stops = self.stops.lock().unwrap();
            let is_new = |stop: &SavedStop| !stops.iter().any(|other| other.report.item_id == stop.report.item_id);
            let stored: Vec<_> = stored.into_iter().filter(is_new).collect();
            stops.extend(stored);
            Ok::<_, Error>(())
        });
        let _ = read.await; // It was logged
    }

    fn replace(&self, stop: &SavedStop) {
        let mut stops = self.stops.lock().unwrap();
        stops.retain(|other| other.report.item_id != stop.report.item_id);
        stops.push(stop.clone());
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
