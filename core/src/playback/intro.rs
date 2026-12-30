use std::time::Duration;

use async_trait::async_trait;

use crate::Error;

/// The part of a video with the opening titles
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct Intro {
    pub start: Duration,
    pub end: Duration,
}

/// Finds where the intro of a file is
#[async_trait]
pub trait IntroFinder: Send + Sync {
    /// None when the server has not marked it. `version_id` is the file's id
    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error>;
}
