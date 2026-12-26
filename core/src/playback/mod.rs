//! Deciding how to play an item, and telling the server about it. The platform's player does the playing.

mod capabilities;
mod config;
mod player;
mod playing;
mod refresh;
mod reporter;
mod reports;
mod session;
mod starter;
mod streams;

pub use capabilities::{AudioCodec, AudioSupport, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport};
pub use config::Config;
pub use player::{Event, EventSender, PlayerBackend, Selection, Start, Stream, SubtitleFile, Subtitles, Tracks};
pub(crate) use refresh::WithRefresh;
pub(crate) use reporter::Clock;
pub use reports::{Report, Reports};
pub use session::Session;
pub(crate) use starter::Starter;
pub use streams::{Chosen, Method, Streams, Wanted};
