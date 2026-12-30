use std::time::Duration;

use super::Selection;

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
    /// Only what the user chose. The rest are the defaults of the version
    #[cfg_attr(feature = "uniffi", uniffi(default))]
    pub selections: Vec<Selection>,
}
