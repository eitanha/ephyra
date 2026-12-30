//! Deciding how to play an item, and with which tracks, and telling the server about it. The platform's player does the
//! playing.

mod active_playback;
mod capabilities;
mod clock;
mod config;
#[cfg(test)]
mod fakes;
mod intro;
mod player;
mod playing_items;
mod reporter;
mod reports;
mod saved_stop;
mod saved_stops;
mod saved_tracks;
mod session;
mod sqlite;
mod starter;
mod stop_sender;
mod streams;
mod track_choices;
mod track_description;
mod with_forgotten_stops;
mod with_saved_stops;
mod with_track_choices;

pub use capabilities::{AudioCodec, AudioSupport, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport};
pub use clock::Clock;
pub use config::Config;
pub use intro::{Intro, IntroFinder};
pub use player::{Event, EventSender, PlayerBackend, Selection, Start, Stream, SubtitleFile, Subtitles, Tracks};
use playing_items::{Playing, PlayingItems};
pub(crate) use reporter::{Reporter, ReporterFactory};
pub use reports::{Report, Reports};
pub use saved_stop::{SavedStop, StopStore};
pub(crate) use saved_stops::{SavedStops, Stops};
pub use saved_tracks::SavedTracks;
pub use session::Session;
pub(crate) use sqlite::SqliteStopStore;
pub(crate) use starter::Starter;
pub(crate) use stop_sender::CheckedStopSender;
pub use stop_sender::StopSender;
pub use streams::{Method, SelectedStream, StreamRequest, Streams};
pub use track_choices::{Remembered, SubtitleChoice, TrackChoiceStore, TrackChoices};
pub use track_description::TrackDescription;
pub(crate) use with_forgotten_stops::WithForgottenStops;
pub(crate) use with_saved_stops::WithSavedStops;
pub(crate) use with_track_choices::WithTrackChoices;
