use std::sync::Arc;

use futures_util::future::join;
use tokio::{
    select,
    sync::{mpsc, watch},
};
use tokio_util::sync::{CancellationToken, DropGuard};

use super::{PlayerBackend, Tracks, playing::Playing, reporter::Reporter};
use crate::{Error, runtime::Runtime};

type Outcome = Option<Result<(), Error>>;

/// One playback. It stops when it is dropped, and the server is still told
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlaybackSession"))]
pub struct Session {
    selected: mpsc::UnboundedSender<Tracks>,
    stop: CancellationToken,
    _stop_when_dropped: DropGuard,
    finished: watch::Receiver<Outcome>,
    reported: watch::Receiver<Outcome>,
}

impl Session {
    /// Takes the calls and the events one at a time, a stop before everything else
    pub(super) fn start(
        mut playing: Playing,
        player: Arc<dyn PlayerBackend>,
        reporter: Reporter,
        runtime: &Runtime,
    ) -> Arc<Self> {
        let (selected, mut selections) = mpsc::unbounded_channel();
        let (finish, finished) = watch::channel(None);
        let (report, reported) = watch::channel(None);
        let stop = CancellationToken::new();
        let stopped = stop.clone();

        runtime.spawn(async move {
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
    pub fn select(&self, tracks: Tracks) {
        let _ = self.selected.send(tracks);
    }

    /// Waits for the end of the video, or for what went wrong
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
