//! What items are, how a page asks for them, and marking them.

mod item;
mod query;
mod version;

use async_trait::async_trait;

pub use item::{Airing, Chapter, Details, Extra, ExtraKind, Intro, Item, ItemId, Job, Kind, Mark, Person};
pub use query::{Filter, Query, Sort};
pub use version::{AudioTrack, Previews, Range, SubtitleTrack, Version, VideoTrack};

use crate::Error;

/// Finds and marks items
#[async_trait]
pub trait Library: Send + Sync {
    /// At most `limit` items. A list that is as long may have more
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
    /// How many items there are
    async fn count(&self, filter: &Filter) -> Result<u32, Error>;
    /// The genres that items of this kind have, by name
    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error>;
    async fn details(&self, id: &ItemId) -> Result<Details, Error>;
    /// Where the intro of one file is, when the server has marked it. `version` is the file's id
    async fn intro(&self, version: &str) -> Result<Option<Intro>, Error>;
    async fn mark(&self, id: &ItemId, mark: Mark) -> Result<(), Error>;
}

/// A library that also remembers its answers, and knows when they changed
#[async_trait]
pub trait CachedLibrary: Library {
    async fn cached(&self, query: &Query, limit: u32) -> Option<Vec<Item>>;
    async fn cached_count(&self, filter: &Filter) -> Option<u32>;
    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>>;
    async fn cached_details(&self, id: &ItemId) -> Option<Details>;
    /// Goes up with every change
    fn version(&self) -> u64;
    async fn wait_for_change(&self, since: u64);
}
