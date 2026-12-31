use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use super::{Capabilities, Stream, Tracks};
use crate::{Error, library::ItemId};

/// Asks the server for streams
#[async_trait]
pub trait Streams: Send + Sync {
    async fn select(&self, request: &StreamRequest, capabilities: &Capabilities) -> Result<SelectedStream, Error>;
    /// Nothing plays this stream any more, so the server can stop converting it
    async fn release(&self, stream_id: &str) -> Result<(), Error>;
}

/// What to ask the server for
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct StreamRequest {
    pub item_id: ItemId,
    pub version_id: String,
    pub tracks: Tracks,
}

/// How a video is played. Also kept in a [`SavedStop`](super::SavedStop)
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Method {
    /// The original file
    Direct,
    /// What the server makes of it during playback
    Transcoded,
}

/// The server's answer to a [`StreamRequest`]
#[derive(Debug, Clone)]
pub struct SelectedStream {
    /// The server's name for this one stream
    pub id: String,
    pub method: Method,
    pub stream: Stream,
}
