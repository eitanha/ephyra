//! Deciding how to play an item, and telling the server about it. The platform's player does the playing.

mod active_playback;
mod capabilities;
mod clock;
mod config;
#[cfg(test)]
mod fakes;
mod player;
mod playing_items;
mod reporter;
mod reports;
mod saved_stop;
mod saved_stops;
mod session;
mod sqlite;
mod starter;
mod stop_sender;
mod streams;
mod with_saved_stops;

pub use capabilities::{AudioCodec, AudioSupport, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport};
pub use clock::Clock;
pub use config::Config;
pub use player::{Event, EventSender, PlayerBackend, Selection, Start, Stream, SubtitleFile, Subtitles, Tracks};
use playing_items::{Playing, PlayingItems};
pub use reports::{Report, Reports};
pub use saved_stop::{SavedStop, StopStore};
pub(crate) use saved_stops::SavedStops;
pub use session::Session;
pub(crate) use sqlite::SqliteStopStore;
pub(crate) use starter::Starter;
pub(crate) use stop_sender::StopSender;
pub use streams::{Method, SelectedStream, StreamRequest, Streams};
pub(crate) use with_saved_stops::WithSavedStops;
