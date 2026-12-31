use std::{collections::HashMap, fmt, sync::Arc, time::Duration};

use serde::{Deserialize, Serialize};
use tokio::sync::mpsc;

use super::{Capabilities, SubtitleFormat};

/// Plays what the core chose. Each platform has one, and its methods return at once
#[cfg_attr(feature = "uniffi", uniffi::export(with_foreign))]
pub trait PlayerBackend: Send + Sync {
    /// Asked before each playback, since the user can plug in something else
    fn capabilities(&self) -> Capabilities;
    /// Opens a stream instead of the one before
    fn load(&self, stream: Stream, start: Start, events: Arc<EventSender>);
    /// Changes to tracks that the open stream has
    fn select(&self, tracks: Tracks);
    fn stop(&self);
}

/// How a stream begins
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackStart"))]
pub struct Start {
    pub position: Duration,
    /// Otherwise it plays as soon as it can
    pub paused: bool,
}

/// Everything a player needs to open a video
#[derive(Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackStream"))]
pub struct Stream {
    pub url: String,
    /// For every request. They hold the user's token, so they must never reach a log
    pub headers: HashMap<String, String>,
    /// The audio tracks inside, in the order of the file. None when there is nothing to choose
    pub audio: Vec<u32>,
    /// Every subtitle track that the player can show, those inside in the order of the file
    pub subtitles: Vec<Subtitles>,
    /// Where the fonts of its styled subtitles are. None when the stream has them inside
    pub fonts: Vec<String>,
    /// The ones to start with
    pub tracks: Tracks,
}

impl Stream {
    /// Whether the player can show these subtitles, or turn them off, without another stream
    pub fn has_subtitles(&self, subtitles: Option<u32>) -> bool {
        subtitles.is_none_or(|index| self.subtitles.iter().any(|track| track.index == index))
    }
}

impl fmt::Debug for Stream {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.debug_struct("Stream").field("url", &self.url).field("tracks", &self.tracks).finish_non_exhaustive()
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackSubtitles"))]
pub struct Subtitles {
    pub index: u32,
    /// None when they are inside the stream
    pub file: Option<SubtitleFile>,
}

#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct SubtitleFile {
    pub url: String,
    pub format: SubtitleFormat,
}

/// Which tracks play, by the numbers that the server gives them. Also kept in a [`SavedStop`](super::SavedStop)
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackTracks"))]
pub struct Tracks {
    /// The player's own choice, when the server does not know any
    pub audio: Option<u32>,
    /// None means off
    pub subtitles: Option<u32>,
}

impl Tracks {
    pub fn with(self, selection: Selection) -> Self {
        match selection {
            Selection::Audio(audio) => Self { audio: Some(audio), ..self },
            Selection::Subtitles(subtitles) => Self { subtitles, ..self },
        }
    }
}

/// One thing that the user changes about the tracks. The other stays as they chose it last
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "PlaybackSelection"))]
pub enum Selection {
    Audio(u32),
    /// None turns them off
    Subtitles(Option<u32>),
}

/// What a player tells about its stream
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "PlayerEvent"))]
pub enum Event {
    Playing,
    Paused,
    /// At most once a second, and at once after a jump
    Position {
        position: Duration,
    },
    Ended,
    /// `detail` is only for the log
    Failed {
        detail: String,
    },
}

/// Takes the events of one stream. Once another stream plays, nobody hears them
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "PlayerEventSender"))]
pub struct EventSender(mpsc::UnboundedSender<Event>);

impl EventSender {
    pub(super) fn new() -> (Arc<Self>, mpsc::UnboundedReceiver<Event>) {
        let (sender, events) = mpsc::unbounded_channel();
        (Arc::new(Self(sender)), events)
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "PlayerEventSender"))]
impl EventSender {
    /// Only queues it
    pub fn send(&self, event: Event) {
        let _ = self.0.send(event);
    }
}
