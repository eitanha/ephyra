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
    /// comes out of `finished`
    pub(super) fn start(
        starting: impl Future<Output = Result<(Playing, Reporter), Error>> + Send + 'static,
        player: Arc<dyn PlayerBackend>,
        runtime: &Runtime,
    ) -> Arc<Self> {
        let (selected, selections) = mpsc::unbounded_channel();
        let (finish, finished) = watch::channel(None);
        let (report, reported) = watch::channel(None);
        let stop = CancellationToken::new();

        let work = Work { player, selections, stopped: stop.clone(), finish, report };
        runtime.spawn(work.run(starting));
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

/// What a session does in the background. It says how that went through the two channels
struct Work {
    player: Arc<dyn PlayerBackend>,
    selections: mpsc::UnboundedReceiver<Selection>,
    stopped: CancellationToken,
    finish: watch::Sender<Outcome>,
    report: watch::Sender<Outcome>,
}

impl Work {
    async fn run(self, starting: impl Future<Output = Result<(Playing, Reporter), Error>>) {
        match unless(&self.stopped, starting).await {
            Some(Ok((playing, reporter))) => self.play(playing, reporter).await,
            Some(Err(error)) => self.never_started(Err(error)),
            None => self.never_started(Ok(())),
        }
    }

    /// The server never heard of it, so there is nothing to report
    fn never_started(self, end: Result<(), Error>) {
        self.finish.send_replace(Some(end));
        self.report.send_replace(Some(Ok(())));
    }

    /// Takes the calls and the events one at a time, a stop before everything else, and reports until after the end
    async fn play(self, mut playing: Playing, reporter: Reporter) {
        let Self { player, mut selections, stopped, finish, report } = self;
        let latest = playing.report();
        let play = async move {
            let end = unless(&stopped, playing.run(&mut selections)).await;
            player.stop();
            finish.send_replace(Some(end.unwrap_or(Ok(()))));
            // `playing` ends here, which is what the reporter waits for
        };
        let ((), last) = join(play, reporter.run(latest)).await;
        report.send_replace(Some(last));
    }
}

/// None when it was `stopped` first, also when both are true at once
async fn unless<T>(stopped: &CancellationToken, work: impl Future<Output = T>) -> Option<T> {
    select! {
        biased;
        () = stopped.cancelled() => None,
        done = work => Some(done),
    }
}

async fn outcome(of: &watch::Receiver<Outcome>) -> Result<(), Error> {
    let mut of = of.clone();
    let outcome = of.wait_for(Option::is_some).await.map_err(Error::internal)?;
    outcome.clone().unwrap_or(Ok(()))
}
