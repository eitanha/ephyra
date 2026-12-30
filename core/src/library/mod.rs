//! What items are, how a page asks for them, and marking them.

mod cache;
mod details;
mod item;
#[expect(clippy::module_inception, reason = "the library itself, beside what is in it")]
mod library;
mod marks;
mod query;
mod refresh;
mod version;

pub(crate) use cache::WithCaching;
pub use details::{Airing, Chapter, Details, Extra, ExtraKind, Job, Person};
pub use item::{Item, ItemId, Kind};
pub use library::{Cached, Source};
pub use marks::{Mark, Marks};
pub use query::{Filter, Query, Sort};
pub(crate) use refresh::WithRefresh;
pub use version::{AudioTrack, Range, SubtitleTrack, Version, VideoTrack};
