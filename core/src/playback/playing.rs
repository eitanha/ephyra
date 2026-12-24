use std::{future::pending, sync::Arc};

use futures_util::{FutureExt, future::BoxFuture};
use tokio::{
    select,
    sync::{mpsc, watch},
};

use super::{Chosen, Event, EventSender, Method, PlayerBackend, Report, Selection, Start, Streams, Tracks, Wanted};
use crate::Error;

/// What plays now, and what becomes of it with each call and event.
///
/// It can be dropped at any `.await`: what was reported last is still true then.
pub struct Playing {
    streams: Arc<dyn Streams>,
    player: Arc<dyn PlayerBackend>,
    wanted: Wanted,
    chosen: Chosen,
    asked: Option<Asked>,
    events: mpsc::UnboundedReceiver<Event>,
    /// What the server should know. Everything about the playback that others can see
    report: watch::Sender<Report>,
}

/// Other tracks, for which the server still looks for a stream
struct Asked {
    tracks: Tracks,
    answer: BoxFuture<'static, (Wanted, Result<Chosen, Error>)>,
}

impl Playing {
    /// Starts the player
    pub fn start(
        streams: Arc<dyn Streams>,
        player: Arc<dyn PlayerBackend>,
        wanted: Wanted,
        chosen: Chosen,
        start: Start,
    ) -> Self {
        let report = watch::Sender::new(Report {
            item: wanted.item.clone(),
            version: wanted.version.clone(),
            tracks: wanted.tracks,
            stream: chosen.id.clone(),
            method: chosen.method,
            position_ms: start.position_ms,
            paused: start.paused,
        });
        let (sender, events) = EventSender::new();
        player.load(chosen.stream.clone(), start, sender);

        Self { streams, player, wanted, chosen, asked: None, events, report }
    }

    pub fn report(&self) -> watch::Receiver<Report> {
        self.report.subscribe()
    }

    /// Returns when the video has ended, or cannot be played
    pub async fn run(&mut self, selected: &mut mpsc::UnboundedReceiver<Selection>) -> Result<(), Error> {
        loop {
            let event = select! {
                biased;
                Some(selection) = selected.recv() => {
                    self.select(selection);
                    continue;
                }
                // Before an answer, so that another stream goes on from where this one is by then
                Some(event) = self.events.recv() => event,
                (wanted, chosen) = answer(&mut self.asked) => {
                    self.answered(wanted, chosen).await;
                    continue;
                }
            };
            match event {
                Event::Playing => self.report.send_modify(|report| report.paused = false),
                Event::Paused => self.report.send_modify(|report| report.paused = true),
                Event::Position { ms } => self.report.send_modify(|report| report.position_ms = ms),
                Event::Ended => return Ok(()),
                Event::Failed { detail } => return Err(self.failed(detail).await),
            }
        }
    }

    /// The film plays on until the server has an answer. A new selection takes the place of one that still waits
    fn select(&mut self, selection: Selection) {
        let last = self.asked.take().map_or(self.wanted.tracks, |asked| asked.tracks);
        let tracks = last.with(selection);
        if self.is_inside(tracks) {
            return self.switch(tracks);
        }

        let (streams, player) = (self.streams.clone(), self.player.clone());
        let wanted = Wanted { tracks, ..self.wanted.clone() };
        let answer = async move {
            let chosen = streams.choose(&wanted, &player.capabilities()).await;
            (wanted, chosen)
        };
        self.asked = Some(Asked { tracks, answer: answer.boxed() });
    }

    /// Without a stream for the new tracks, the old ones play on
    async fn answered(&mut self, wanted: Wanted, chosen: Result<Chosen, Error>) {
        self.asked = None;
        let Ok(chosen) = chosen else {
            return;
        };
        if self.chosen.method == Method::Direct && chosen.method == Method::Direct {
            return self.switch(wanted.tracks);
        }
        self.load(wanted, chosen).await;
    }

    /// Whether the stream has these tracks. Subtitles that the server drew into the video do not go away
    fn is_inside(&self, tracks: Tracks) -> bool {
        let stream = &self.chosen.stream;
        let now = self.wanted.tracks;
        tracks.audio == now.audio && stream.has(now.subtitles) && stream.has(tracks.subtitles)
    }

    fn switch(&mut self, tracks: Tracks) {
        self.player.select(tracks);
        self.wanted.tracks = tracks;
        self.report.send_modify(|report| report.tracks = tracks);
    }

    async fn load(&mut self, wanted: Wanted, chosen: Chosen) {
        let (sender, events) = EventSender::new();
        let start = {
            let report = self.report.borrow();
            Start { position_ms: report.position_ms, paused: report.paused }
        };
        self.player.load(chosen.stream.clone(), start, sender);

        self.report.send_modify(|report| {
            report.tracks = wanted.tracks;
            report.stream.clone_from(&chosen.id);
            report.method = chosen.method;
        });
        self.events = events;
        self.wanted = wanted;
        let old = std::mem::replace(&mut self.chosen, chosen);

        if old.method == Method::Transcoded {
            let _ = self.streams.release(&old.id).await;
        }
    }

    /// Asks once more, since a server that does not answer is the better reason
    async fn failed(&mut self, detail: String) -> Error {
        tracing::warn!("the player failed: {detail}");
        let again = self.streams.choose(&self.wanted, &self.player.capabilities()).await;
        again.err().unwrap_or(Error::Unplayable { detail })
    }
}

/// The answer to what was asked last. Waits forever when nothing was
async fn answer(asked: &mut Option<Asked>) -> (Wanted, Result<Chosen, Error>) {
    match asked {
        Some(asked) => (&mut asked.answer).await,
        None => pending().await,
    }
}
