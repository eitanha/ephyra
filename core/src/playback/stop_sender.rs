use std::{
    sync::{Arc, Mutex},
    time::{Duration, SystemTime},
};

use tokio::{
    sync::watch,
    time::{Instant, sleep},
};

use super::{Clock, Reports, SavedStop, SavedStops};
use crate::{
    Error,
    library::{Filter, Item, ItemId, Mark, Query, Source},
};

/// How long to wait before each new attempt. After that it waits until a page gets an answer. Provisional
const RETRY_DELAYS: [Duration; 4] =
    [Duration::from_secs(1), Duration::from_secs(5), Duration::from_secs(20), Duration::from_secs(60)];

/// How soon after the user left nobody can have watched on elsewhere. A TV that goes to sleep can send much later. Provisional
const MAX_UNCHECKED_AGE: Duration = Duration::from_secs(10);

/// How long to leave the server alone after everything was tried. It can refuse a stop forever. Provisional
const ROUND_INTERVAL: Duration = Duration::from_secs(60);

/// Brings the last position of each playback to the server, unless the user has watched on elsewhere
pub struct StopSender {
    stops: Arc<SavedStops>,
    /// The server itself, since a stored answer does not say what happened elsewhere
    server: Arc<dyn Source>,
    reports: Arc<dyn Reports>,
    clock: Arc<dyn Clock>,
    /// What plays now. Its stop is not over yet
    playing: watch::Sender<Vec<ItemId>>,
    /// Guards no data, only the order: a late stop would undo the one after it, or a mark
    order: tokio::sync::Mutex<()>,
    last_round: Mutex<Option<Instant>>,
}

impl StopSender {
    pub fn new(
        stops: Arc<SavedStops>,
        server: Arc<dyn Source>,
        reports: Arc<dyn Reports>,
        clock: Arc<dyn Clock>,
    ) -> Self {
        let (playing, order, last_round) = Default::default();
        Self { stops, server, reports, clock, playing, order, last_round }
    }

    /// Until this is dropped, nothing that is saved for the item is sent
    pub fn start_playing(self: &Arc<Self>, item_id: ItemId) -> Playing {
        self.playing.send_modify(|items| items.push(item_id.clone()));
        Playing { sender: self.clone(), item_id }
    }

    /// Tries for a while. Then `send_saved` takes over. `Ok` also when it is no longer needed
    pub async fn send(&self, stop: &SavedStop) -> Result<(), Error> {
        self.wait_until_over(&stop.report.item_id).await;
        let mut result = self.attempt(stop, true).await;

        for delay in RETRY_DELAYS {
            if !matches!(result, Err(Error::Unreachable { .. } | Error::Server { .. })) {
                break;
            }
            sleep(delay).await;
            self.wait_until_over(&stop.report.item_id).await;
            result = self.attempt(stop, false).await;
        }
        result
    }

    /// Sends what is left of earlier playbacks. For when a page just got an answer
    pub async fn send_saved(&self) {
        if !self.start_round() {
            return;
        }
        for stop in self.stops.all().await {
            if !self.playing.borrow().contains(&stop.report.item_id) {
                let _ = self.attempt(&stop, false).await; // It was logged, and stays saved
            }
        }
    }

    /// Marks an item as watched or not, after which it does not matter any more where the user was in it
    pub async fn mark(&self, library: &dyn Source, item_id: &ItemId, watched: bool) -> Result<(), Error> {
        let _order = self.order.lock().await;
        library.mark(item_id, Mark::Watched(watched)).await?;
        for stop in self.stops.all().await.iter().filter(|stop| stop.is_in(item_id)) {
            self.stops.forget(stop).await;
        }
        Ok(())
    }

    /// It can reach the server twice when an answer is lost, which does no harm
    async fn attempt(&self, stop: &SavedStop, is_first: bool) -> Result<(), Error> {
        let _order = self.order.lock().await;
        // It arrived meanwhile, or the item was played or marked since
        if !self.stops.contains(stop) {
            return Ok(());
        }
        let must_ask = !is_first || !is_new(stop, self.clock.now().await);
        if !must_ask || self.is_wanted(stop).await? {
            self.reports.stop(&stop.report).await?;
        }
        self.stops.forget(stop).await;
        Ok(())
    }

    async fn is_wanted(&self, stop: &SavedStop) -> Result<bool, Error> {
        let is_wanted = |item: &Item| !stop.is_outdated(item) && !stop.was_set_to_unwatched(item);
        let item_id = &stop.report.item_id;
        let filter = Filter { ids: vec![item_id.clone()], ..Filter::default() };
        if let Some(item) = self.server.items(&Query::Items(filter), 1).await?.first() {
            return Ok(is_wanted(item));
        }
        // A list leaves out trailers and the other versions of a film
        match self.server.details(item_id).await {
            Ok(details) => Ok(is_wanted(&details.item)),
            // The server has just answered, so this does not come from a proxy in front of one that is off
            Err(Error::NotFound { .. }) => Ok(false),
            Err(error) => Err(error),
        }
    }

    async fn wait_until_over(&self, item_id: &ItemId) {
        // It cannot fail: this holds the sender
        let _ = self.playing.subscribe().wait_for(|items| !items.contains(item_id)).await;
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
}

/// The clock of the server is read again with each answer, so it can also be a moment before the stop
fn is_new(stop: &SavedStop, now: SystemTime) -> bool {
    let age = now.duration_since(stop.stopped_at).unwrap_or_else(|earlier| earlier.duration());
    age <= MAX_UNCHECKED_AGE
}

/// An item plays for as long as this exists
pub struct Playing {
    sender: Arc<StopSender>,
    item_id: ItemId,
}

impl Drop for Playing {
    fn drop(&mut self) {
        self.sender.playing.send_modify(|items| {
            // Only one of them: the same item can already play again
            if let Some(index) = items.iter().position(|item_id| *item_id == self.item_id) {
                items.swap_remove(index);
            }
        });
    }
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::Ordering;

    use super::*;
    use crate::playback::fakes::{Tv, item, leave_at, stop, unreachable};

    /// Opens a film at 0:05 and leaves it a moment later, at this second. The server is told once it is ready
    async fn leave(tv: &Tv, position: u64) -> Result<(), Error> {
        let (playback, reporting) = tv.play("m1", 5).await;
        sleep(Duration::from_millis(100)).await;
        leave_at(playback, position);
        reporting.await.unwrap()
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

    /// The progress of the pause brought the server to the same position
    #[tokio::test(start_paused = true)]
    async fn being_at_its_position_does_not_mean_that_it_arrived() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1, Ordering::Relaxed);
        let (playback, reporting) = tv.play("m1", 100).await;
        sleep(Duration::from_millis(100)).await;
        playback.send_modify(|report| report.paused = true);
        sleep(Duration::from_secs(4)).await;
        *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", 100, Some(60))));

        drop(playback);

        assert_eq!(reporting.await.unwrap(), Ok(()));
        assert_eq!(tv.server.heard_in_order()[2..], [("stop", 100), ("question", 0), ("stop", 100)]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_server_that_stays_away_gets_it_later() {
        let tv = Tv::new();
        tv.server.lost_stops.store(5, Ordering::Relaxed);

        assert_eq!(leave(&tv, 7).await, Err(unreachable()));
        assert_eq!(tv.stored(), [7]);

        tv.sender.send_saved().await;
        assert_eq!(tv.server.heard().last(), Some(&(86, "stop", 7)));
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_server_that_always_refuses_is_asked_once_a_minute() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1000, Ordering::Relaxed);
        tv.stops.save(&stop("m1", 100, 0, &[])).await;

        for _ in 0..120 {
            tv.sender.send_saved().await;
            sleep(Duration::from_secs(1)).await;
        }

        assert_eq!(tv.server.heard().iter().filter(|(_, what, _)| *what == "stop").count(), 2);
        assert_eq!(tv.stored(), [100]);
    }

    #[tokio::test(start_paused = true)]
    async fn after_the_tv_slept_it_undoes_nothing() {
        // While it slept, the user went on elsewhere, or Jellyfin ended the playback where this device had left it
        for (position, is_sent) in [(900, false), (5, true)] {
            for lost_stops in [0, 1] {
                let tv = Tv::new();
                tv.server.lost_stops.store(lost_stops, Ordering::Relaxed);
                *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", position, Some(1800))));
                let (playback, reporting) = tv.play("m1", 5).await;
                sleep(Duration::from_millis(100)).await;
                if lost_stops == 0 {
                    // The stop has to wait for this one, and then the TV sleeps
                    playback.send_modify(|report| report.paused = true);
                    sleep(Duration::from_millis(100)).await;
                }
                leave_at(playback, 12);
                sleep(Duration::from_millis(100)).await;
                *tv.server.slept.lock().unwrap() = Duration::from_secs(3600);

                assert_eq!(reporting.await.unwrap(), Ok(()));
                let last = if is_sent { ("stop", 12) } else { ("question", 0) };
                assert_eq!(tv.server.heard_in_order().last(), Some(&last), "{position} {lost_stops}");
                assert_eq!(tv.stored(), [0; 0]);
            }
        }
    }

    #[tokio::test(start_paused = true)]
    async fn a_mark_made_elsewhere_is_not_undone() {
        // As watched, which gives a new date, and as unwatched, which takes it away
        for last_played in [Some(1800), None] {
            let tv = Tv::new();
            tv.server.lost_stops.store(5, Ordering::Relaxed);
            assert_eq!(leave(&tv, 7).await, Err(unreachable()));
            *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", 0, last_played)));

            tv.sender.send_saved().await;

            assert_eq!(tv.server.heard().last(), Some(&(86, "question", 0)), "{last_played:?}");
            assert_eq!(tv.stored(), [0; 0]);
        }
    }

    #[tokio::test(start_paused = true)]
    async fn only_an_item_that_is_gone_is_given_up() {
        let not_found = || Error::NotFound { detail: "404 page not found".into() };
        let cases = [
            ("another version of a film, which no list has", Ok(None), Ok(item("m1", 0, None)), true, vec![]),
            ("deleted on the server", Ok(None), Err(not_found()), false, vec![]),
            ("a proxy in front of a server that is off", Err(not_found()), Err(not_found()), false, vec![100]),
            ("gone again while it was asked", Ok(None), Err(unreachable()), false, vec![100]),
        ];
        for (what, listed, page, is_sent, stored) in cases {
            let tv = Tv::new();
            *tv.server.listed.lock().unwrap() = listed;
            *tv.server.page.lock().unwrap() = page;
            tv.stops.save(&stop("m1", 100, 0, &[])).await;

            tv.sender.send_saved().await;

            assert_eq!(tv.server.heard_in_order().contains(&("stop", 100)), is_sent, "{what}");
            assert_eq!(tv.stored(), stored, "{what}");
        }
    }

    #[tokio::test(start_paused = true)]
    async fn no_stop_follows_a_mark() {
        for marked in ["m1", "series"] {
            let tv = Tv::new();
            let (playback, reporting) = tv.play("m1", 100).await;
            sleep(Duration::from_millis(100)).await;
            playback.send_modify(|report| report.paused = true);
            sleep(Duration::from_millis(100)).await;
            drop(playback); // Its stop waits for the report of the pause
            sleep(Duration::from_millis(100)).await;
            assert_eq!(tv.stored(), [100]);

            tv.sender.mark(tv.server.as_ref(), &ItemId(marked.into()), true).await.unwrap();

            assert_eq!(reporting.await.unwrap(), Ok(()));
            assert_eq!(tv.server.heard_in_order(), [("start", 100), ("progress", 100), ("mark", 0)]);
            assert_eq!(tv.stored(), [0; 0]);
        }
    }
}
