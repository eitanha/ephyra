use std::sync::Arc;

use futures_util::future::join;
use tokio::{
    select,
    sync::{mpsc, watch},
};
use tokio_util::sync::{CancellationToken, DropGuard};

use super::{PlayerBackend, Selection, playing::Playing, reporter::Reporter};
use crate::{Error, runtime::Runtime};

type Outcome = Option<Result<(), Error>>;

/// One playback. It stops when it is dropped, and the server is still told
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlaybackSession"))]
pub struct Session {
    selected: mpsc::UnboundedSender<Selection>,
    stop: CancellationToken,
    _stop_when_dropped: DropGuard,
    finished: watch::Receiver<Outcome>,
    reported: watch::Receiver<Outcome>,
}

impl Session {
    /// Returns at once, so that whoever asked for it always has the session to stop. What goes wrong while it is `starting`
    /// comes out of `finished`. From then on it takes the calls and the events one at a time, a stop before everything else
    pub(super) fn start(
        starting: impl Future<Output = Result<(Playing, Reporter), Error>> + Send + 'static,
        player: Arc<dyn PlayerBackend>,
        runtime: &Runtime,
    ) -> Arc<Self> {
        let (selected, mut selections) = mpsc::unbounded_channel();
        let (finish, finished) = watch::channel(None);
        let (report, reported) = watch::channel(None);
        let stop = CancellationToken::new();
        let stopped = stop.clone();

        runtime.spawn(async move {
            let started = select! {
                biased;
                () = stopped.cancelled() => Ok(None),
                started = starting => started.map(Some),
            };
            let (mut playing, reporter) = match started {
                Ok(Some(started)) => started,
                // The server never heard of it, so there is nothing to report
                nothing => {
                    finish.send_replace(Some(nothing.map(drop)));
                    report.send_replace(Some(Ok(())));
                    return;
                }
            };
            let latest = playing.report();
            let play = async move {
                let end = select! {
                    biased;
                    () = stopped.cancelled() => Ok(()),
                    end = playing.run(&mut selections) => end,
                };
                player.stop();
                finish.send_replace(Some(end));
                // `playing` ends here, which is what the reporter waits for
            };
            let ((), last) = join(play, reporter.run(latest)).await;
            report.send_replace(Some(last));
        });
        Arc::new(Self { selected, stop: stop.clone(), _stop_when_dropped: stop.drop_guard(), finished, reported })
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "PlaybackSession"))]
impl Session {
    /// Changes to other tracks as soon as it can. The player says when it has
    pub fn select(&self, selection: Selection) {
        let _ = self.selected.send(selection);
    }

    /// Waits for the end of the video, or for what went wrong. `Unplayable` when neither the player nor the server can
    pub async fn finished(&self) -> Result<(), Error> {
        outcome(&self.finished).await
    }

    /// Returns once the server knows where the user stopped
    pub async fn stop(&self) -> Result<(), Error> {
        self.stop.cancel();
        outcome(&self.reported).await
    }
}

async fn outcome(of: &watch::Receiver<Outcome>) -> Result<(), Error> {
    let mut of = of.clone();
    let outcome = of.wait_for(Option::is_some).await.map_err(Error::internal)?;
    outcome.clone().unwrap_or(Ok(()))
}
