use std::{future::pending, sync::Arc};

use futures_util::{FutureExt, future::BoxFuture};
use tokio::{
    select,
    sync::{mpsc, watch},
};

use super::{
    Event, EventSender, Method, PlayerBackend, Report, SelectedStream, Selection, Start, StreamRequest, Streams, Tracks,
};
use crate::Error;

/// What plays now, and what becomes of it with each call and event.
///
/// It can be dropped at any `.await`: what was reported last is still true then.
pub struct ActivePlayback {
    streams: Arc<dyn Streams>,
    player: Arc<dyn PlayerBackend>,
    request: StreamRequest,
    selected: SelectedStream,
    pending: Option<PendingStream>,
    events: mpsc::UnboundedReceiver<Event>,
    /// What the server should know. Everything about the playback that others can see
    report: watch::Sender<Report>,
}

/// Other tracks, for which the server still looks for a stream
struct PendingStream {
    tracks: Tracks,
    result: BoxFuture<'static, (StreamRequest, Result<SelectedStream, Error>)>,
}

impl ActivePlayback {
    /// Starts the player
    pub fn start(
        streams: Arc<dyn Streams>,
        player: Arc<dyn PlayerBackend>,
        request: StreamRequest,
        selected: SelectedStream,
        start: Start,
    ) -> Self {
        let report = watch::Sender::new(Report {
            item_id: request.item_id.clone(),
            version_id: request.version_id.clone(),
            tracks: request.tracks,
            stream_id: selected.id.clone(),
            method: selected.method,
            position_ms: start.position_ms,
            paused: start.paused,
        });
        let (sender, events) = EventSender::new();
        player.load(selected.stream.clone(), start, sender);

        Self { streams, player, request, selected, pending: None, events, report }
    }

    pub fn report(&self) -> watch::Receiver<Report> {
        self.report.subscribe()
    }

    /// Returns when the video has ended, or cannot be played
    pub async fn run(&mut self, selections: &mut mpsc::UnboundedReceiver<Selection>) -> Result<(), Error> {
        loop {
            let event = select! {
                biased;
                Some(selection) = selections.recv() => {
                    self.select(selection);
                    continue;
                }
                // Before an answer, so that another stream goes on from where this one is by then
                Some(event) = self.events.recv() => event,
                (request, selected) = wait_for_stream(&mut self.pending) => {
                    self.apply(request, selected).await;
                    continue;
                }
            };
            match event {
                Event::Playing => self.report.send_modify(|report| report.paused = false),
                Event::Paused => self.report.send_modify(|report| report.paused = true),
                Event::Position { ms } => self.report.send_modify(|report| report.position_ms = ms),
                Event::Ended => return Ok(()),
                Event::Failed { detail } => return Err(self.playback_error(detail).await),
            }
        }
    }

    /// The film plays on until the server has an answer. A new selection takes the place of one that still waits
    fn select(&mut self, selection: Selection) {
        let last = self.pending.take().map_or(self.request.tracks, |pending| pending.tracks);
        let tracks = last.with(selection);
        if self.has_tracks(tracks) {
            return self.switch_tracks(tracks);
        }

        let (streams, player) = (self.streams.clone(), self.player.clone());
        let request = StreamRequest { tracks, ..self.request.clone() };
        let result = async move {
            let selected = streams.select(&request, &player.capabilities()).await;
            (request, selected)
        };
        self.pending = Some(PendingStream { tracks, result: result.boxed() });
    }

    /// Without a stream for the new tracks, the old ones play on
    async fn apply(&mut self, request: StreamRequest, selected: Result<SelectedStream, Error>) {
        self.pending = None;
        let Ok(selected) = selected else {
            return;
        };
        if self.selected.method == Method::Direct && selected.method == Method::Direct {
            return self.switch_tracks(request.tracks);
        }
        self.load(request, selected).await;
    }

    /// Whether the stream has these tracks. Subtitles that the server drew into the video do not go away
    fn has_tracks(&self, tracks: Tracks) -> bool {
        let stream = &self.selected.stream;
        let current = self.request.tracks;
        tracks.audio == current.audio
            && stream.has_subtitles(current.subtitles)
            && stream.has_subtitles(tracks.subtitles)
    }

    fn switch_tracks(&mut self, tracks: Tracks) {
        self.player.select(tracks);
        self.request.tracks = tracks;
        self.report.send_modify(|report| report.tracks = tracks);
    }

    async fn load(&mut self, request: StreamRequest, selected: SelectedStream) {
        let (sender, events) = EventSender::new();
        let start = {
            let report = self.report.borrow();
            Start { position_ms: report.position_ms, paused: report.paused }
        };
        self.player.load(selected.stream.clone(), start, sender);

        self.report.send_modify(|report| {
            report.tracks = request.tracks;
            report.stream_id.clone_from(&selected.id);
            report.method = selected.method;
        });
        self.events = events;
        self.request = request;
        let old = std::mem::replace(&mut self.selected, selected);

        if old.method == Method::Transcoded {
            let _ = self.streams.release(&old.id).await;
        }
    }

    /// Asks once more, since a server that does not answer is the better reason
    async fn playback_error(&mut self, detail: String) -> Error {
        tracing::warn!("the player failed: {detail}");
        let retried = self.streams.select(&self.request, &self.player.capabilities()).await;
        retried.err().unwrap_or(Error::Unplayable { detail })
    }
}

/// The answer to what was asked last. Waits forever when nothing was
async fn wait_for_stream(pending_stream: &mut Option<PendingStream>) -> (StreamRequest, Result<SelectedStream, Error>) {
    match pending_stream {
        Some(stream) => (&mut stream.result).await,
        None => pending().await,
    }
}
