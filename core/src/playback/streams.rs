use async_trait::async_trait;

use super::{Capabilities, Stream, Tracks};
use crate::{Error, library::ItemId};

/// Asks the server for streams
#[async_trait]
pub trait Streams: Send + Sync {
    async fn choose(&self, wanted: &Wanted, player: &Capabilities) -> Result<Chosen, Error>;
    /// Nothing plays this stream any more, so the server can stop converting it
    async fn release(&self, id: &str) -> Result<(), Error>;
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
