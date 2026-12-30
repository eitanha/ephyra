//! Deciding how to play an item, and with which tracks, and telling the server about it. The platform's player does the
//! playing.

mod active_playback;
mod capabilities;
mod config;
mod intro;
mod player;
mod refresh;
mod reporter;
mod reports;
mod saved_tracks;
mod session;
mod starter;
mod streams;
mod track_choices;
mod track_description;
mod with_track_choices;

pub use capabilities::{AudioCodec, AudioSupport, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport};
pub use config::Config;
pub use intro::{Intro, IntroFinder};
pub use player::{Event, EventSender, PlayerBackend, Selection, Start, Stream, SubtitleFile, Subtitles, Tracks};
pub(crate) use refresh::WithRefresh;
pub(crate) use reporter::Clock;
pub use reports::{Report, Reports};
pub(crate) use saved_tracks::SavedTracks;
pub use session::Session;
pub(crate) use starter::Starter;
pub use streams::{Method, SelectedStream, StreamRequest, Streams};
pub use track_choices::{Remembered, SubtitleChoice, TrackChoice, TrackChoiceStore, TrackChoices};
pub use track_description::TrackDescription;
pub(crate) use with_track_choices::WithTrackChoices;
