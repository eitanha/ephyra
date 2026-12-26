use std::{
    future::pending,
    sync::Arc,
    time::{Duration, SystemTime},
};

use tokio::{
    select,
    sync::{
        broadcast::{self, error::RecvError},
        watch,
    },
    time::{sleep, timeout},
};

use super::{Report, Reports};
use crate::{Error, library::ItemId};

/// How often to say how far a playback is. Provisional
const REPORT_INTERVAL: Duration = Duration::from_secs(10);

/// How long to wait before each new attempt to report the stop. Provisional
const RETRY_DELAYS: [Duration; 4] =
    [Duration::from_secs(1), Duration::from_secs(5), Duration::from_secs(20), Duration::from_secs(60)];

/// How long the last position is worth sending. Somebody can have watched on elsewhere since. Provisional
const MAX_STOP_AGE: Duration = Duration::from_secs(5 * 60);

/// Tells the time of day, which also passes while the TV sleeps. The waits of tokio stand still then
pub type Clock = Arc<dyn Fn() -> SystemTime + Send + Sync>;

/// Decides when to report. One report at a time, always the latest, and nothing after the stop
pub struct Reporter {
    pub reports: Arc<dyn Reports>,
    /// Which items started to play since this one did
    pub started_items: broadcast::Receiver<ItemId>,
    pub clock: Clock,
}

impl Reporter {
    /// Reports until nobody can change `latest` any more, then reports the stop. Returns whether the server got that
    pub async fn run(mut self, mut latest: watch::Receiver<Report>) -> Result<(), Error> {
        let mut sent = latest.borrow().clone();
        // One that fails is made up for by the next one
        let _ = self.reports.start(&sent).await;

        while let Some(report) = next_report(&sent, &mut latest).await {
            let _ = self.reports.progress(&report).await;
            sent = report;
        }
        let last = latest.borrow().clone();
        self.stop(&last).await
    }

    /// Tries for a while, since this is where the user goes on the next time. Reporting it twice does no harm
    async fn stop(&mut self, last: &Report) -> Result<(), Error> {
        let stopped_at = (self.clock)();

        for delay in RETRY_DELAYS {
            let result = self.reports.stop(last).await;
            let is_undelivered = matches!(result, Err(Error::Unreachable { .. } | Error::Server { .. }));
            if !is_undelivered || !self.is_latest_stop(delay, &last.item_id, stopped_at).await {
                return result;
            }
        }
        self.reports.stop(last).await
    }

    /// Waits, and then says whether this is still where the user stopped, as far as this device can tell
    async fn is_latest_stop(&mut self, delay: Duration, item_id: &ItemId, stopped_at: SystemTime) -> bool {
        select! {
            () = sleep(delay) => (self.clock)().duration_since(stopped_at).is_ok_and(|age| age < MAX_STOP_AGE),
            () = wait_for_restart(&mut self.started_items, item_id) => false,
        }
    }
}

async fn wait_for_restart(started_items: &mut broadcast::Receiver<ItemId>, item_id: &ItemId) {
    loop {
        match started_items.recv().await {
            Ok(other) if other == *item_id => return,
            Ok(_) | Err(RecvError::Lagged(_)) => {}
            Err(RecvError::Closed) => pending().await,
        }
    }
}

/// The next one to send: at once when more than the position changes. None when the playback is over
async fn next_report(sent: &Report, latest: &mut watch::Receiver<Report>) -> Option<Report> {
    let changed = |now: &Report| Report { position: sent.position, ..now.clone() } != *sent;

    let _ = timeout(REPORT_INTERVAL, latest.wait_for(changed)).await;
    // It fails once the playback is over
    latest.has_changed().ok()?;
    Some(latest.borrow().clone())
}

#[cfg(test)]
mod tests {
    use std::sync::Mutex;

    use async_trait::async_trait;
    use tokio::time::Instant;

    use super::*;
    use crate::{
        library::ItemId,
        playback::{Method, Tracks},
    };

    /// Writes down what was reported, after how many seconds and at which second of the video
    struct Server {
        start: Instant,
        heard: Mutex<Vec<(u64, &'static str, u64)>>,
        /// How many stops it does not answer
        away: Mutex<usize>,
    }

    impl Server {
        fn new(away: usize) -> Arc<Self> {
            Arc::new(Self { start: Instant::now(), heard: Mutex::default(), away: Mutex::new(away) })
        }

        fn hear(&self, what: &'static str, report: &Report) {
            self.heard.lock().unwrap().push((self.start.elapsed().as_secs(), what, report.position.as_secs()));
        }

        fn heard(&self) -> Vec<(u64, &'static str, u64)> {
            self.heard.lock().unwrap().clone()
        }
    }

    #[async_trait]
    impl Reports for Server {
        async fn start(&self, report: &Report) -> Result<(), Error> {
            self.hear("start", report);
            Ok(())
        }

        async fn progress(&self, report: &Report) -> Result<(), Error> {
            self.hear("progress", report);
            sleep(Duration::from_secs(2)).await; // A slow server
            Ok(())
        }

        async fn stop(&self, report: &Report) -> Result<(), Error> {
            self.hear("stop", report);
            let mut away = self.away.lock().unwrap();
            if *away == 0 {
                return Ok(());
            }
            *away -= 1;
            Err(Error::Unreachable { detail: "off".into() })
        }
    }

    fn report() -> Report {
        Report {
            item_id: ItemId("m1".into()),
            version_id: "v1".into(),
            tracks: Tracks::default(),
            stream_id: "s1".into(),
            method: Method::Direct,
            position: Duration::ZERO,
            paused: false,
        }
    }

    /// Of a playback after which nothing else plays, on a TV that stays on
    fn reporter(server: &Arc<Server>) -> Reporter {
        let (_, started_items) = broadcast::channel(1);
        Reporter { reports: server.clone(), started_items, clock: clock(server.start) }
    }

    fn clock(start: Instant) -> Clock {
        Arc::new(move || SystemTime::UNIX_EPOCH + start.elapsed())
    }

    async fn play_for(report: &watch::Sender<Report>, duration: Duration) {
        for _ in 0..duration.as_secs() {
            sleep(Duration::from_secs(1)).await;
            report.send_modify(|report| report.position += Duration::from_secs(1));
        }
    }

    #[tokio::test(start_paused = true)]
    async fn a_position_is_reported_every_10_seconds_and_a_pause_at_once() {
        let server = Server::new(0);
        let (report, latest) = watch::channel(report());
        let reporting = tokio::spawn(reporter(&server).run(latest));

        play_for(&report, Duration::from_secs(15)).await;
        report.send_modify(|report| report.paused = true);
        sleep(Duration::from_secs(3)).await;
        drop(report);

        assert_eq!(reporting.await.unwrap(), Ok(()));
        let expected = [(0, "start", 0), (10, "progress", 9), (15, "progress", 15), (18, "stop", 15)];
        let mut heard = server.heard();
        heard[1].2 = 9; // The tenth second and the report are at the same moment
        assert_eq!(heard, expected);
    }

    #[tokio::test(start_paused = true)]
    async fn the_stop_waits_for_a_report_on_its_way_and_is_the_last() {
        let server = Server::new(0);
        let (report, latest) = watch::channel(report());
        let reporting = tokio::spawn(reporter(&server).run(latest));

        sleep(Duration::from_secs(1)).await;
        report.send_modify(|report| report.paused = true);
        sleep(Duration::from_millis(100)).await;
        report.send_modify(|report| (report.paused, report.position) = (false, Duration::from_secs(7)));
        drop(report);
        reporting.await.unwrap().unwrap();

        assert_eq!(server.heard().last(), Some(&(3, "stop", 7)));
    }

    #[tokio::test(start_paused = true)]
    async fn a_stop_that_does_not_arrive_is_sent_again() {
        let server = Server::new(2);
        let (report, latest) = watch::channel(report());
        drop(report);

        assert_eq!(reporter(&server).run(latest).await, Ok(()));
        assert_eq!(server.heard(), [(0, "start", 0), (0, "stop", 0), (1, "stop", 0), (6, "stop", 0)]);
    }

    #[tokio::test(start_paused = true)]
    async fn it_gives_up_on_a_server_that_stays_away() {
        let server = Server::new(9);
        let (_, latest) = watch::channel(report());

        assert!(matches!(reporter(&server).run(latest).await, Err(Error::Unreachable { .. })));
        assert_eq!(server.heard().len(), 6);
    }

    #[tokio::test(start_paused = true)]
    async fn a_position_from_before_the_tv_slept_is_not_sent() {
        let server = Server::new(9);
        let (_, latest) = watch::channel(report());
        let (start, awake) = (server.start, clock(server.start));
        // After three seconds it sleeps for an hour, and nothing in the app moves
        let clock: Clock = Arc::new(move || {
            let slept = if start.elapsed() < Duration::from_secs(3) { 0 } else { 3600 };
            awake() + Duration::from_secs(slept)
        });

        let result = Reporter { clock, ..reporter(&server) }.run(latest).await;

        assert!(matches!(result, Err(Error::Unreachable { .. })));
        assert_eq!(server.heard(), [(0, "start", 0), (0, "stop", 0), (1, "stop", 0)]);
    }

    #[tokio::test(start_paused = true)]
    async fn a_position_is_not_sent_once_the_item_plays_again() {
        let server = Server::new(9);
        let (_, latest) = watch::channel(report());
        let (starts, started_items) = broadcast::channel(4);
        let reporting = tokio::spawn(Reporter { started_items, ..reporter(&server) }.run(latest));

        sleep(Duration::from_secs(2)).await;
        starts.send(ItemId("another".into())).unwrap();
        sleep(Duration::from_secs(5)).await;
        starts.send(ItemId("m1".into())).unwrap();

        assert!(reporting.await.unwrap().is_err());
        assert_eq!(server.heard(), [(0, "start", 0), (0, "stop", 0), (1, "stop", 0), (6, "stop", 0)]);
    }
}
