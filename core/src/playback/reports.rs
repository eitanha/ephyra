use std::time::Duration;

use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use super::{Method, Tracks};
use crate::{Error, library::ItemId};

/// Tells the server about a playback
#[async_trait]
pub trait Reports: Send + Sync {
    async fn start(&self, report: &Report) -> Result<(), Error>;
    async fn progress(&self, report: &Report) -> Result<(), Error>;
    /// Also saves where to go on the next time, and ends what the server converts
    async fn stop(&self, report: &Report) -> Result<(), Error>;
}

/// Where a playback is.
///
/// It is also kept on the device: a new field needs a default for serde, or what was saved before cannot be read
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct Report {
    pub item_id: ItemId,
    pub version_id: String,
    pub tracks: Tracks,
    pub stream_id: String,
    pub method: Method,
    pub position: Duration,
    pub paused: bool,
}
