//! Deciding how to play an item, and telling the server about it. The platform's player does the playing.

mod announced;
mod capabilities;
mod player;
mod playing;
mod reporter;
mod session;
mod starter;

use async_trait::async_trait;

pub(crate) use announced::Announced;
pub use capabilities::{AudioCodec, AudioSupport, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport};
pub use player::{Event, EventSender, PlayerBackend, Selection, Start, Stream, SubtitleFile, Subtitles, Tracks};
pub(crate) use reporter::Clock;
pub use session::Session;
pub(crate) use starter::Starter;

use crate::{Error, library::ItemId};

/// What a caller can choose about a playback. What it leaves out follows from the item and the user's account
#[derive(Debug, Clone, Default, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackConfig"))]
pub struct Config {
    /// Where the user stopped the last time, by default
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub start_ms: Option<u64>,
    /// Only opens it, for a user who had paused it
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub paused: bool,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub version: Option<String>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub tracks: Option<Tracks>,
}

/// What to ask the server for
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Wanted {
    pub item: ItemId,
    pub version: String,
    pub tracks: Tracks,
}

/// How a video is played
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Method {
    /// The original file
    Direct,
    /// What the server makes of it during playback
    Transcoded,
}

/// The server's answer to what is [`Wanted`]
#[derive(Debug, Clone)]
pub struct Chosen {
    /// The server's name for this one stream
    pub id: String,
    pub method: Method,
    pub stream: Stream,
}

/// Asks the server for streams
#[async_trait]
pub trait Streams: Send + Sync {
    async fn choose(&self, wanted: &Wanted, player: &Capabilities) -> Result<Chosen, Error>;
    /// Nothing plays this stream any more, so the server can stop converting it
    async fn release(&self, id: &str) -> Result<(), Error>;
}

/// Where a playback is
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Report {
    pub item: ItemId,
    pub version: String,
    pub tracks: Tracks,
    pub stream: String,
    pub method: Method,
    pub position_ms: u64,
    pub paused: bool,
}

/// Tells the server about a playback
#[async_trait]
pub trait Reports: Send + Sync {
    async fn start(&self, report: &Report) -> Result<(), Error>;
    async fn progress(&self, report: &Report) -> Result<(), Error>;
    /// Also saves where to go on the next time, and ends what the server converts
    async fn stop(&self, report: &Report) -> Result<(), Error>;
}
