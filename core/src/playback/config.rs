use std::time::Duration;

use super::Tracks;

/// What a caller can choose about a playback. What it leaves out follows from the item and the user's account
#[derive(Debug, Clone, Default, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlaybackConfig"))]
pub struct Config {
    /// Where the user stopped the last time, by default
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub start: Option<Duration>,
    /// Only opens it, for a user who had paused it
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub paused: bool,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub version_id: Option<String>,
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub tracks: Option<Tracks>,
}
