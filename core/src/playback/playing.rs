use std::sync::Arc;

use tokio::{
    select,
    sync::{mpsc, watch},
};

use super::{Chosen, Event, EventSender, Method, PlayerBackend, Report, Streams, Tracks, Wanted};
use crate::Error;

/// What plays now, and what becomes of it with each call and event.
///
/// It can be dropped at any `.await`: what was reported last is still true then.
pub struct Playing {
    streams: Arc<dyn Streams>,
    player: Arc<dyn PlayerBackend>,
    wanted: Wanted,
    chosen: Chosen,
    events: mpsc::UnboundedReceiver<Event>,
    /// What the server should know. Everything about the playback that others can see
    report: watch::Sender<Report>,
}

impl Playing {
    /// Starts the player
    pub fn start(
        streams: Arc<dyn Streams>,
        player: Arc<dyn PlayerBackend>,
        wanted: Wanted,
        chosen: Chosen,
        start_ms: u64,
    ) -> Self {
        let report = watch::Sender::new(Report {
            item: wanted.item.clone(),
            version: wanted.version.clone(),
            tracks: wanted.tracks,
            stream: chosen.id.clone(),
            method: chosen.method,
            position_ms: start_ms,
            paused: false,
        });
        let (sender, events) = EventSender::new();
        player.load(chosen.stream.clone(), start_ms, sender);

        Self { streams, player, wanted, chosen, events, report }
    }

    pub fn report(&self) -> watch::Receiver<Report> {
        self.report.subscribe()
    }

    /// Returns when the video has ended, or cannot be played
    pub async fn run(&mut self, selected: &mut mpsc::UnboundedReceiver<Tracks>) -> Result<(), Error> {
        loop {
            let event = select! {
                Some(tracks) = selected.recv() => {
                    self.select(tracks).await;
                    continue;
                }
                Some(event) = self.events.recv() => event,
                else => std::future::pending().await,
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

    /// Without a stream for the new tracks, the old ones play on
    async fn select(&mut self, tracks: Tracks) {
        if self.is_inside(tracks) {
            return self.switch(tracks);
        }
        let wanted = Wanted { tracks, ..self.wanted.clone() };
        let Ok(chosen) = self.streams.choose(&wanted, &self.player.capabilities()).await else {
            return;
        };
        if self.chosen.method == Method::Direct && chosen.method == Method::Direct {
            return self.switch(tracks);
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
        let position = self.report.borrow().position_ms;
        self.player.load(chosen.stream.clone(), position, sender);

        self.report.send_modify(|report| {
            report.tracks = wanted.tracks;
            report.stream.clone_from(&chosen.id);
            report.method = chosen.method;
            report.paused = false;
        });
        self.events = events;
        self.wanted = wanted;
        let old = std::mem::replace(&mut self.chosen, chosen);

        if old.method == Method::Transcoded {
            let _ = self.streams.release(&old.id).await;
        }
    }

    /// Asks once more, since a server that does not answer is the better reason
    async fn failed(&self, detail: String) -> Error {
        tracing::warn!("the player failed: {detail}");
        let again = self.streams.choose(&self.wanted, &self.player.capabilities()).await;
        again.err().unwrap_or(Error::Unplayable { detail })
    }
}
