use std::sync::Arc;

use futures_util::future::join;
use tokio::{
    select,
    sync::{mpsc, watch},
};
use tokio_util::sync::{CancellationToken, DropGuard};

use super::{PlayerBackend, Selection, active_playback::ActivePlayback, reporter::Reporter};
use crate::{Error, runtime::Runtime};

type Outcome = Option<Result<(), Error>>;

/// One playback. It stops when it is dropped, and the server is still told
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlaybackSession"))]
pub struct Session {
    selections: mpsc::UnboundedSender<Selection>,
    cancellation: CancellationToken,
    _cancel_when_dropped: DropGuard,
    outcome: watch::Receiver<Outcome>,
    report_outcome: watch::Receiver<Outcome>,
}

impl Session {
    /// Returns at once, so that whoever asked for it always has the session to stop. What goes wrong during `startup`
    /// comes out of `wait_until_finished`
    pub(super) fn start(
        startup: impl Future<Output = Result<(ActivePlayback, Reporter), Error>> + Send + 'static,
        player: Arc<dyn PlayerBackend>,
        runtime: &Runtime,
    ) -> Arc<Self> {
        let (selection_sender, selections) = mpsc::unbounded_channel();
        let (outcome_sender, outcome) = watch::channel(None);
        let (report_sender, report_outcome) = watch::channel(None);
        let cancellation = CancellationToken::new();

        let worker = Worker {
            player,
            selections,
            cancellation: cancellation.clone(),
            outcome: outcome_sender,
            report_outcome: report_sender,
        };
        runtime.spawn(worker.run(startup));
        Arc::new(Self {
            selections: selection_sender,
            cancellation: cancellation.clone(),
            _cancel_when_dropped: cancellation.drop_guard(),
            outcome,
            report_outcome,
        })
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "PlaybackSession"))]
impl Session {
    /// Changes to other tracks as soon as it can. The player says when it has
    pub fn select(&self, selection: Selection) {
        let _ = self.selections.send(selection);
    }

    /// Waits for the end of the video, or for what went wrong. `Unplayable` when neither the player nor the server can
    pub async fn wait_until_finished(&self) -> Result<(), Error> {
        wait_for_outcome(&self.outcome).await
    }

    /// Returns once the server knows where the user stopped, or something newer has taken its place
    pub async fn stop(&self) -> Result<(), Error> {
        self.cancellation.cancel();
        wait_for_outcome(&self.report_outcome).await
    }
}

/// What a session does in the background. It says how that went through the two channels
struct Worker {
    player: Arc<dyn PlayerBackend>,
    selections: mpsc::UnboundedReceiver<Selection>,
    cancellation: CancellationToken,
    outcome: watch::Sender<Outcome>,
    report_outcome: watch::Sender<Outcome>,
}

impl Worker {
    async fn run(self, startup: impl Future<Output = Result<(ActivePlayback, Reporter), Error>>) {
        match run_until_cancelled(&self.cancellation, startup).await {
            Some(Ok((playback, reporter))) => self.play(playback, reporter).await,
            Some(Err(error)) => self.finish_unstarted(Err(error)),
            None => self.finish_unstarted(Ok(())),
        }
    }

    /// The server never heard of it, so there is nothing to report
    fn finish_unstarted(self, end: Result<(), Error>) {
        self.outcome.send_replace(Some(end));
        self.report_outcome.send_replace(Some(Ok(())));
    }

    /// Takes the calls and the events one at a time, a stop before everything else, and reports until after the end
    async fn play(self, mut playback: ActivePlayback, reporter: Reporter) {
        let Self { player, mut selections, cancellation, outcome, report_outcome } = self;
        let latest = playback.report();
        let play = async move {
            let end = run_until_cancelled(&cancellation, playback.run(&mut selections)).await;
            player.stop();
            outcome.send_replace(Some(end.unwrap_or(Ok(()))));
            // `playback` ends here, which is what the reporter waits for
        };
        let ((), reported) = join(play, reporter.run(latest)).await;
        report_outcome.send_replace(Some(reported));
    }
}

/// None when it was cancelled first, also when both are true at once
async fn run_until_cancelled<T>(cancellation: &CancellationToken, work: impl Future<Output = T>) -> Option<T> {
    select! {
        biased;
        () = cancellation.cancelled() => None,
        done = work => Some(done),
    }
}

async fn wait_for_outcome(receiver: &watch::Receiver<Outcome>) -> Result<(), Error> {
    let mut receiver = receiver.clone();
    let outcome = receiver.wait_for(Option::is_some).await.map_err(Error::internal)?;
    outcome.clone().unwrap_or(Ok(()))
}
