use std::{
    sync::{
        Arc, Mutex,
        atomic::{AtomicBool, Ordering},
    },
    time::Duration,
};

use futures_util::future::join;
use tokio::{sync::watch, time::timeout};

use super::{Clock, Playing, Report, Reports, SavedStop, SavedStops, StopSender};
use crate::{Error, library::Item};

/// How often to say how far a playback is. Provisional
const REPORT_INTERVAL: Duration = Duration::from_secs(10);

/// Makes the reporter for one playback, from its item and what an earlier playback of that left behind
pub type ReporterFactory = Arc<dyn Fn(Item, Option<SavedStop>) -> Reporter + Send + Sync>;

/// Decides when to report. One report at a time, always the latest, and nothing after the stop
pub struct Reporter {
    pub reports: Arc<dyn Reports>,
    pub stops: Arc<SavedStops>,
    pub sender: Arc<StopSender>,
    pub clock: Arc<dyn Clock>,
    /// What an earlier playback of the item left behind
    pub saved: Option<SavedStop>,
    /// As the server had it before it started to play
    pub item: Item,
}

impl Reporter {
    /// Reports until nobody can change `latest` any more, then reports the stop. Returns whether the server got that
    pub async fn run(self, latest: watch::Receiver<Report>) -> Result<(), Error> {
        let playing = self.sender.start_playing(&self.item);
        let unsaved = self.stops.expect(&self.item);
        let server = ServerState::new(&self.item, self.saved.as_ref());
        // At the same time: a server that is slow to answer must not hold up what the user sees next
        let reporting = self.report(latest.clone(), &server);
        let ((), stop) = join(reporting, self.save_at_end(latest, &server, unsaved)).await;
        drop(playing);

        self.sender.send(&stop).await
    }

    async fn report(&self, mut latest: watch::Receiver<Report>, server: &ServerState) {
        let mut saved = self.saved.clone();
        let mut sent = latest.borrow().clone();
        server.add(sent.position);
        // One that fails is made up for by the next one. From Jellyfin 12.2 on, one that was watched keeps the date it had
        if self.reports.start(&sent).await.is_ok() && !self.item.watched {
            server.is_dated.store(true, Ordering::Relaxed);
        }

        while let Some(report) = next_report(&sent, &mut latest).await {
            server.add(report.position);
            if self.reports.progress(&report).await.is_ok() {
                server.confirm(report.position);
                self.forget(saved.take()).await;
            } else if saved.as_ref().is_none_or(|stop| stop.report.position != report.position) {
                saved = self.save(report.clone(), &latest, server).await.or(saved);
            }
            sent = report;
        }
    }

    /// The server is further than what an earlier playback left
    async fn forget(&self, saved: Option<SavedStop>) {
        if let Some(stop) = saved {
            self.stops.forget(&stop).await;
        }
    }

    /// In case the app is killed while the server is away. None when the playback is over, since the end saves a newer one
    async fn save(&self, report: Report, latest: &watch::Receiver<Report>, server: &ServerState) -> Option<SavedStop> {
        let stop = self.to_saved_stop(report, server).await;
        if is_over(latest) {
            return None;
        }
        self.stops.save(&stop).await;
        Some(stop)
    }

    async fn save_at_end(
        &self,
        mut latest: watch::Receiver<Report>,
        server: &ServerState,
        unsaved: Playing,
    ) -> SavedStop {
        while latest.changed().await.is_ok() {}
        let last = latest.borrow().clone();
        let stop = self.to_saved_stop(last, server).await;
        self.stops.save_last(&stop).await;
        drop(unsaved);
        stop
    }

    async fn to_saved_stop(&self, report: Report, server: &ServerState) -> SavedStop {
        SavedStop {
            report,
            stopped_at: self.clock.now().await,
            server_positions: server.positions(),
            is_dated: server.is_dated.load(Ordering::Relaxed),
            series_id: self.item.series_id.clone(),
            season_id: self.item.season_id.clone(),
        }
    }
}

/// How the server can have the item when nobody watches it elsewhere
struct ServerState {
    /// Each report can arrive, also one that seems to fail
    positions: Mutex<Vec<Duration>>,
    /// Whether it has a date, from before or from the start of this playback
    is_dated: AtomicBool,
}

impl ServerState {
    fn new(item: &Item, saved: Option<&SavedStop>) -> Self {
        let positions = saved.map(|stop| stop.server_positions.clone()).unwrap_or_default();
        let server = Self { positions: Mutex::new(positions), is_dated: AtomicBool::new(item.last_played.is_some()) };
        server.add(item.position);
        if let Some(stop) = saved {
            server.add(stop.report.position);
        }
        server
    }

    fn add(&self, position: Duration) {
        let mut positions = self.positions.lock().unwrap();
        if !position.is_zero() && !positions.contains(&position) {
            positions.push(position);
        }
    }

    /// The server is there now, so it is no longer at an earlier one
    fn confirm(&self, position: Duration) {
        self.positions.lock().unwrap().clear();
        self.add(position);
    }

    fn positions(&self) -> Vec<Duration> {
        self.positions.lock().unwrap().clone()
    }
}

fn is_over(latest: &watch::Receiver<Report>) -> bool {
    latest.has_changed().is_err()
}

/// The next one to send: at once when more than the position changes. None when the playback is over
async fn next_report(sent: &Report, latest: &mut watch::Receiver<Report>) -> Option<Report> {
    let changed = |now: &Report| Report { position: sent.position, ..now.clone() } != *sent;

    let _ = timeout(REPORT_INTERVAL, latest.wait_for(changed)).await;
    // It fails once the playback is over
    if is_over(latest) { None } else { Some(latest.borrow().clone()) }
}

#[cfg(test)]
mod tests {
    use std::sync::atomic::Ordering;

    use tokio::time::sleep;

    use super::*;
    use crate::playback::fakes::{Tv, item, leave_at, play_for, stop};

    #[tokio::test(start_paused = true)]
    async fn a_position_is_reported_every_10_seconds_and_a_pause_at_once() {
        let tv = Tv::new();
        let (playback, reporting) = tv.play("m1", 0).await;

        play_for(&playback, Duration::from_secs(15)).await;
        playback.send_modify(|report| report.paused = true);
        sleep(Duration::from_secs(3)).await;
        drop(playback);

        assert_eq!(reporting.await.unwrap(), Ok(()));
        let expected = [(0, "start", 0), (10, "progress", 9), (15, "progress", 15), (18, "stop", 15)];
        let mut heard = tv.server.heard();
        heard[1].2 = 9; // The tenth second and the report are at the same moment
        assert_eq!(heard, expected);
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn the_stop_waits_for_a_report_on_its_way_but_is_saved_at_once() {
        let tv = Tv::new();
        let (playback, reporting) = tv.play("m1", 0).await;

        sleep(Duration::from_secs(1)).await;
        playback.send_modify(|report| report.paused = true);
        sleep(Duration::from_millis(100)).await;
        leave_at(playback, 7);
        sleep(Duration::from_millis(100)).await;

        assert_eq!(tv.stored(), [7]);
        assert_eq!(tv.server.heard().last(), Some(&(1, "progress", 0)));
        reporting.await.unwrap().unwrap();
        assert_eq!(tv.server.heard().last(), Some(&(3, "stop", 7)));
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_film_that_plays_on_without_the_server_is_saved_and_not_sent() {
        let tv = Tv::new();
        tv.server.loses_progress.store(true, Ordering::Relaxed);
        let (playback, _reporting) = tv.play("m1", 0).await;
        play_for(&playback, Duration::from_secs(30)).await;

        let saved = tv.store.stops.lock().unwrap()[0].clone();
        assert!(saved.report.position >= Duration::from_secs(20) && saved.server_positions.len() >= 2, "{saved:?}");
        assert_eq!(tv.changes.load(Ordering::Relaxed), 0, "no page has to know");
        tv.sender.send_saved().await;
        assert!(tv.server.heard().iter().all(|(_, what, _)| *what != "stop"), "it still plays");
    }

    #[tokio::test(start_paused = true)]
    async fn a_paused_film_without_the_server_writes_once() {
        let tv = Tv::new();
        tv.server.loses_progress.store(true, Ordering::Relaxed);
        let (playback, _reporting) = tv.play("m1", 100).await;
        playback.send_modify(|report| report.paused = true);

        sleep(Duration::from_secs(3600)).await;

        assert_eq!(tv.store.writes.load(Ordering::Relaxed), 1);
    }

    #[tokio::test(start_paused = true)]
    async fn an_earlier_stop_is_gone_once_the_server_is_further() {
        let tv = Tv::new();
        tv.server.lost_stops.store(1, Ordering::Relaxed);
        let (first, earlier) = tv.play("m1", 100).await;
        drop(first);
        sleep(Duration::from_millis(500)).await;
        assert_eq!(tv.stored(), [100]);

        let (second, reporting) = tv.play("m1", 100).await;
        play_for(&second, Duration::from_secs(15)).await;
        assert_eq!(tv.stored(), [0; 0]);
        drop(second);

        reporting.await.unwrap().unwrap();
        assert_eq!(earlier.await.unwrap(), Ok(()), "something newer took its place");
        let heard = tv.server.heard_in_order();
        assert_eq!(
            heard.iter().filter(|(what, _)| *what == "stop").collect::<Vec<_>>(),
            [&("stop", 100), &("stop", 115)]
        );
    }

    /// The older playback still waits for its last report when the newer one is over already
    #[tokio::test(start_paused = true)]
    async fn an_older_stop_never_follows_a_newer_one() {
        for lost_stops in [0, 1] {
            let tv = Tv::new();
            tv.server.lost_stops.store(lost_stops, Ordering::Relaxed);
            let (first, older) = tv.play("m1", 100).await;
            sleep(Duration::from_millis(100)).await;
            first.send_modify(|report| report.paused = true);
            sleep(Duration::from_millis(100)).await;
            drop(first);
            sleep(Duration::from_millis(100)).await;

            let (second, newer) = tv.play("m1", 100).await;
            sleep(Duration::from_millis(100)).await;
            leave_at(second, 900);

            assert_eq!((older.await.unwrap(), newer.await.unwrap()), (Ok(()), Ok(())));
            let heard = tv.server.heard_in_order();
            let stops: Vec<_> = heard.iter().filter(|(what, _)| *what == "stop").map(|(_, at)| *at).collect();
            assert_eq!(stops, vec![900; lost_stops + 1]);
            assert_eq!(tv.stored(), [0; 0]);
        }
    }

    /// Jellyfin ends a playback itself that it no longer hears of, with a new date
    #[tokio::test(start_paused = true)]
    async fn playing_again_remembers_where_the_server_can_be() {
        // The last report of the playback before, and its stop, which arrived late
        for server_position in [600, 906] {
            let tv = Tv::new();
            tv.stops.save(&stop("m1", 906, 0, &[600])).await;
            tv.server.lost_stops.store(1, Ordering::Relaxed);
            *tv.server.listed.lock().unwrap() = Ok(Some(item("m1", server_position, Some(300))));

            let (playback, reporting) = tv.play("m1", 1800).await;
            sleep(Duration::from_millis(100)).await;
            leave_at(playback, 1850);

            reporting.await.unwrap().unwrap();
            assert_eq!(tv.server.heard().last(), Some(&(1, "stop", 1850)), "{server_position}");
        }
    }

    #[tokio::test(start_paused = true)]
    async fn two_videos_left_in_quick_succession_both_arrive() {
        let tv = Tv::new();
        tv.server.lost_stops.store(2, Ordering::Relaxed);
        let (first, one) = tv.play("m1", 0).await;
        sleep(Duration::from_millis(100)).await;
        leave_at(first, 100);
        let (second, other) = tv.play("m2", 0).await;
        sleep(Duration::from_millis(100)).await;
        leave_at(second, 200);
        sleep(Duration::from_millis(100)).await;
        assert_eq!(tv.stored(), [100, 200]);

        assert_eq!((one.await.unwrap(), other.await.unwrap()), (Ok(()), Ok(())));
        assert_eq!(tv.stored(), [0; 0]);
    }

    #[tokio::test(start_paused = true)]
    async fn an_item_has_a_date_from_before_or_once_the_server_hears_of_the_start() {
        for (last_played, is_lost, is_dated) in [(None, false, true), (None, true, false), (Some(60), true, true)] {
            let tv = Tv::new();
            tv.server.loses_start.store(is_lost, Ordering::Relaxed);
            tv.server.lost_stops.store(5, Ordering::Relaxed);
            let (playback, reporting) = tv.play_item(item("m1", 0, last_played), 100).await;
            sleep(Duration::from_millis(100)).await;
            drop(playback);

            reporting.await.unwrap().unwrap_err();
            assert_eq!(tv.store.stops.lock().unwrap()[0].is_dated, is_dated);
        }
    }

    #[test]
    fn a_position_of_zero_says_nothing() {
        let server = ServerState::new(&item("m1", 0, None), Some(&stop("m1", 0, 0, &[600])));
        assert_eq!(server.positions(), [Duration::from_secs(600)]);

        server.confirm(Duration::ZERO);
        assert!(server.positions().is_empty());
    }
}
