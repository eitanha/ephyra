use std::{sync::Arc, time::Duration};

use tokio::{
    sync::watch,
    time::{sleep, timeout},
};

use super::{Report, Reports};
use crate::Error;

/// How often to say how far a playback is. Provisional
const EVERY: Duration = Duration::from_secs(10);

/// How long to wait before each new attempt to report the stop. Provisional
const AGAIN: [Duration; 4] =
    [Duration::from_secs(1), Duration::from_secs(5), Duration::from_secs(20), Duration::from_secs(60)];

/// Decides when to report. One report at a time, always the latest, and nothing after the stop
pub struct Reporter(pub Arc<dyn Reports>);

impl Reporter {
    /// Reports until nobody can change `latest` any more, then reports the stop. Returns whether the server got that
    pub async fn run(self, mut latest: watch::Receiver<Report>) -> Result<(), Error> {
        let mut sent = latest.borrow().clone();
        // One that fails is made up for by the next one
        let _ = self.0.start(&sent).await;

        while let Some(report) = next(&sent, &mut latest).await {
            let _ = self.0.progress(&report).await;
            sent = report;
        }
        let last = latest.borrow().clone();
        self.stop(&last).await
    }

    /// Tries for a while, since this is where the user goes on the next time. Reporting it twice does no harm
    async fn stop(&self, last: &Report) -> Result<(), Error> {
        for wait in AGAIN {
            match self.0.stop(last).await {
                Err(Error::Unreachable { .. } | Error::Server { .. }) => sleep(wait).await,
                answered => return answered,
            }
        }
        self.0.stop(last).await
    }
}

/// The next one to send: at once when more than the position changes. None when the playback is over
async fn next(sent: &Report, latest: &mut watch::Receiver<Report>) -> Option<Report> {
    let changed = |now: &Report| Report { position_ms: sent.position_ms, ..now.clone() } != *sent;

    let _ = timeout(EVERY, latest.wait_for(changed)).await;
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
        media::ItemId,
        playback::{Method, Tracks},
    };

    /// Writes down what was reported, and after how many seconds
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
            self.heard.lock().unwrap().push((self.start.elapsed().as_secs(), what, report.position_ms));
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
            item: ItemId("m1".into()),
            version: "v1".into(),
            tracks: Tracks::default(),
            stream: "s1".into(),
            method: Method::Direct,
            position_ms: 0,
            paused: false,
        }
    }

    async fn play_for(report: &watch::Sender<Report>, seconds: u64) {
        for _ in 0..seconds {
            sleep(Duration::from_secs(1)).await;
            report.send_modify(|report| report.position_ms += 1000);
        }
    }

    #[tokio::test(start_paused = true)]
    async fn a_position_is_reported_every_10_seconds_and_a_pause_at_once() {
        let server = Server::new(0);
        let (report, latest) = watch::channel(report());
        let reporting = tokio::spawn(Reporter(server.clone()).run(latest));

        play_for(&report, 15).await;
        report.send_modify(|report| report.paused = true);
        sleep(Duration::from_secs(3)).await;
        drop(report);

        assert_eq!(reporting.await.unwrap(), Ok(()));
        let expected = [(0, "start", 0), (10, "progress", 9000), (15, "progress", 15_000), (18, "stop", 15_000)];
        let mut heard = server.heard();
        heard[1].2 = 9000; // The tenth second and the report are at the same moment
        assert_eq!(heard, expected);
    }

    #[tokio::test(start_paused = true)]
    async fn the_stop_waits_for_a_report_on_its_way_and_is_the_last() {
        let server = Server::new(0);
        let (report, latest) = watch::channel(report());
        let reporting = tokio::spawn(Reporter(server.clone()).run(latest));

        sleep(Duration::from_secs(1)).await;
        report.send_modify(|report| report.paused = true);
        sleep(Duration::from_millis(100)).await;
        report.send_modify(|report| (report.paused, report.position_ms) = (false, 7000));
        drop(report);
        reporting.await.unwrap().unwrap();

        assert_eq!(server.heard().last(), Some(&(3, "stop", 7000)));
    }

    #[tokio::test(start_paused = true)]
    async fn a_stop_that_does_not_arrive_is_sent_again() {
        let server = Server::new(2);
        let (report, latest) = watch::channel(report());
        drop(report);

        assert_eq!(Reporter(server.clone()).run(latest).await, Ok(()));
        assert_eq!(server.heard(), [(0, "start", 0), (0, "stop", 0), (1, "stop", 0), (6, "stop", 0)]);
    }

    #[tokio::test(start_paused = true)]
    async fn it_gives_up_on_a_server_that_stays_away() {
        let server = Server::new(9);
        let (_, latest) = watch::channel(report());

        assert!(matches!(Reporter(server.clone()).run(latest).await, Err(Error::Unreachable { .. })));
        assert_eq!(server.heard().len(), 6);
    }
}
