use std::{
    sync::{Arc, Mutex},
    time::Duration,
};

use tokio::{
    sync::OnceCell,
    time::{Instant, sleep, timeout},
};

use super::{Playing, PlayingItems, SavedStop, StopSender, StopStore};
use crate::{
    Error,
    library::{Item, ItemId},
};

/// How long Play and a mark wait for a playback that closes at the same moment. Provisional
const MAX_CLOSING_TIME: Duration = Duration::from_secs(1);

/// How long to wait before each new attempt to send one. After that it waits until a page gets an answer. Provisional
const RETRY_DELAYS: [Duration; 4] =
    [Duration::from_secs(1), Duration::from_secs(5), Duration::from_secs(20), Duration::from_secs(60)];

/// How long to leave the server alone after everything was tried. It can refuse a stop forever. Provisional
const ROUND_INTERVAL: Duration = Duration::from_secs(60);

/// Where the user left each video, until the server has it.
///
/// What is in memory counts. The store is only for the next start of the app, so one that fails loses nothing before that
pub struct SavedStops {
    store: Arc<dyn StopStore>,
    sender: Arc<dyn StopSender>,
    /// Makes the stored answers out of date, and the open pages ask again
    on_change: Arc<dyn Fn() + Send + Sync>,
    stops: Mutex<Stops>,
    /// What plays, or is closing. Its stop is still to come
    unsaved: PlayingItems,
    /// The same, until its last report is over too. Before that, no stop of it is sent
    playing: PlayingItems,
    /// Set once the store was read
    read: OnceCell<()>,
    /// Guards no data, only the order in which the store hears of changes
    writing: tokio::sync::Mutex<()>,
    /// The same for the server: a late stop would undo the one after it, or a mark
    sending: tokio::sync::Mutex<()>,
    last_round: Mutex<Option<Instant>>,
}

#[derive(Clone, Default)]
pub struct Stops {
    pub saved: Vec<SavedStop>,
    /// The server does not need them any more, but has not answered about their items since. So what is stored is older
    pub settled: Vec<SavedStop>,
}

impl Stops {
    /// Takes the place of the one that its item had
    fn replace(&mut self, stop: &SavedStop) {
        let is_other = |other: &SavedStop| other.report.item_id != stop.report.item_id;
        self.saved.retain(is_other);
        self.settled.retain(is_other);
        self.saved.push(stop.clone());
    }

    fn settle(&mut self, stop: &SavedStop) {
        self.settled.extend(self.saved.extract_if(.., |other| other == stop));
    }

    /// Adds what an earlier start of the app has stored. What was saved since then is newer
    fn add_stored(&mut self, mut stored: Vec<SavedStop>) {
        stored.retain(|stop| !self.saved.iter().any(|other| other.report.item_id == stop.report.item_id));
        self.saved.extend(stored);
    }
}

impl SavedStops {
    pub fn new(store: Arc<dyn StopStore>, sender: Arc<dyn StopSender>, on_change: Arc<dyn Fn() + Send + Sync>) -> Self {
        let (stops, unsaved, playing, read, writing, sending, last_round) = Default::default();
        Self { store, sender, on_change, stops, unsaved, playing, read, writing, sending, last_round }
    }

    pub async fn all(&self) -> Stops {
        self.read().await;
        self.stops.lock().unwrap().clone()
    }

    /// The server has now answered about the item of this one, so what is stored is newer
    pub fn drop_settled(&self, stop: &SavedStop) {
        self.stops.lock().unwrap().settled.retain(|other| other != stop);
    }

    /// Until the first is dropped, the stop of the item is still to come. Until the second is, none of it is sent
    pub fn start_playing(&self, item: &Item) -> (Playing, Playing) {
        (self.unsaved.start(item), self.playing.start(item))
    }

    /// Where Play goes on
    pub async fn find(&self, item_id: &ItemId) -> Option<SavedStop> {
        self.wait_until_saved(item_id).await;
        self.all().await.saved.into_iter().find(|stop| stop.report.item_id == *item_id)
    }

    /// Saves where a playback is that goes on. No page hears of it
    pub async fn save(&self, stop: &SavedStop) {
        self.read().await;
        self.stops.lock().unwrap().replace(stop);
        self.write(stop).await;
    }

    /// The user left. From now on the pages and Play go on from here
    pub async fn save_last(&self, stop: &SavedStop) {
        self.read().await;
        self.stops.lock().unwrap().replace(stop);
        (self.on_change)();
        self.write(stop).await;
    }

    /// The server has it, or something newer. A newer one of the same item stays. The stored answers do not have it yet, so
    /// over those it stays too, or a page would go back to where the user was before
    pub async fn forget(&self, stop: &SavedStop) {
        {
            let mut stops = self.stops.lock().unwrap();
            stops.settle(stop);
            // Before anyone can see that it is gone, or they could go on from a stored answer that is older
            (self.on_change)();
        }
        let _order = self.writing.lock().await;
        let _ = self.store.delete(stop).await; // It was logged
    }

    /// Forgets that of an item, or those of the episodes in it, once the work is done, such as a mark. None is sent
    /// meanwhile, so none arrives after it and undoes it
    pub async fn forget_after(
        &self,
        item_id: &ItemId,
        work: impl Future<Output = Result<(), Error>>,
    ) -> Result<(), Error> {
        self.wait_until_saved(item_id).await;
        let _sending = self.sending.lock().await;
        work.await?;
        for stop in self.all().await.saved.iter().filter(|stop| stop.is_in(item_id)) {
            self.forget(stop).await;
        }
        Ok(())
    }

    /// Tries for a while. Then `send_all` takes over. `Ok` also when it is no longer needed
    pub async fn send(&self, stop: &SavedStop) -> Result<(), Error> {
        let mut result = self.attempt(stop, true).await;
        for delay in RETRY_DELAYS {
            if !matches!(result, Err(Error::Unreachable { .. } | Error::Server { .. })) {
                break;
            }
            sleep(delay).await;
            result = self.attempt(stop, false).await;
        }
        result
    }

    /// Sends what is left of earlier playbacks. For when a page just got an answer
    pub async fn send_all(&self) {
        if !self.start_round() {
            return;
        }
        for stop in self.all().await.saved {
            if !self.playing.contains(&stop.report.item_id) {
                let _ = self.attempt(&stop, false).await; // It was logged, and stays saved
            }
        }
    }

    /// Not while the item plays. It can reach the server twice when an answer is lost, which does no harm
    async fn attempt(&self, stop: &SavedStop, is_first: bool) -> Result<(), Error> {
        self.playing.wait_until_over(&stop.report.item_id).await;
        let _sending = self.sending.lock().await;
        // It arrived meanwhile, or the item was played or marked since
        if !self.contains(stop) {
            return Ok(());
        }
        self.sender.send(stop, is_first).await?;
        self.forget(stop).await;
        Ok(())
    }

    /// Whether the last one is long enough ago
    fn start_round(&self) -> bool {
        let mut last = self.last_round.lock().unwrap();
        if last.is_some_and(|last| last.elapsed() < ROUND_INTERVAL) {
            return false;
        }
        *last = Some(Instant::now());
        true
    }

    /// Play and a mark can be pressed before the last playback has closed. For a series, it waits for its episodes
    async fn wait_until_saved(&self, item_id: &ItemId) {
        let _ = timeout(MAX_CLOSING_TIME, self.unsaved.wait_until_over(item_id)).await;
    }

    /// Whether exactly this one is still saved
    fn contains(&self, stop: &SavedStop) -> bool {
        self.stops.lock().unwrap().saved.contains(stop)
    }

    /// Tries again the next time when it fails
    async fn read(&self) {
        let read = self.read.get_or_try_init(async || {
            let stored = self.store.all().await?;
            self.stops.lock().unwrap().add_stored(stored);
            Ok::<_, Error>(())
        });
        let _ = read.await; // It was logged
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

    use tokio::time::{Duration, sleep};

    use crate::playback::fakes::{Tv, leave, stop, unreachable};

    #[tokio::test]
    async fn a_newer_one_takes_the_place_of_an_older_one() {
        let tv = Tv::new();
        let (old, new) = (stop("m1", 100, 0, &[]), stop("m1", 200, 5, &[]));
        tv.stops.save(&old).await;
        tv.stops.save(&new).await;
        assert_eq!((tv.stops.all().await.saved, tv.stored()), (vec![new.clone()], vec![200]));

        tv.stops.forget(&old).await;
        tv.stops.write(&old).await; // It had to wait for the disk
        assert_eq!((tv.stops.all().await.saved, tv.stored()), (vec![new.clone()], vec![200]));

        tv.stops.forget(&new).await;
        assert_eq!((tv.stops.all().await.saved, tv.stored()), (vec![], vec![]));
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
        assert_eq!(tv.stops.all().await.saved, [stop("m1", 150, 5, &[])]);

        tv.store.fails.store(false, Ordering::Relaxed);
        let positions: Vec<_> = tv.stops.all().await.saved.iter().map(|stop| stop.report.position.as_secs()).collect();
        assert_eq!(positions, [150, 200], "it is read again, and what is in memory is newer");
    }

    #[tokio::test(start_paused = true)]
    async fn a_stop_that_does_not_arrive_is_sent_again() {
        let tv = Tv::new();
        tv.server.lost_stops.store(2, Ordering::Relaxed);

        assert_eq!(leave(&tv, 7).await, Ok(()));

        let expected =
            [(0, "start", 5), (0, "stop", 7), (1, "question", 0), (1, "stop", 7), (6, "question", 0), (6, "stop", 7)];
        assert_eq!(tv.server.heard(), expected);
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_server_that_stays_away_gets_it_later() {
        let tv = Tv::new();
        tv.server.lost_stops.store(5, Ordering::Relaxed);

        assert_eq!(leave(&tv, 7).await, Err(unreachable()));
        assert_eq!(tv.stored(), [7]);

        tv.stops.send_all().await;
        assert_eq!(tv.server.heard().last(), Some(&(86, "stop", 7)));
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_server_that_always_refuses_is_asked_once_a_minute() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1000, Ordering::Relaxed);
        tv.stops.save(&stop("m1", 100, 0, &[])).await;

        for _ in 0..120 {
            tv.stops.send_all().await;
            sleep(Duration::from_secs(1)).await;
        }

        assert_eq!(tv.server.heard().iter().filter(|(_, what, _)| *what == "stop").count(), 2);
        assert_eq!(tv.stored(), [100]);
    }
}
