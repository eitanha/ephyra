use std::{collections::HashMap, fmt};

use serde::{Deserialize, Serialize};

/// Small pictures of a video, one for each `interval_ms`. They come in sheets of `columns` × `rows`, in the order of a text
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "VideoPreviews"))]
pub struct Previews {
    pub server_id: String,
    /// The id of the version they are of
    pub version_id: String,
    /// Of one picture, in pixels
    pub width: u32,
    pub height: u32,
    pub columns: u32,
    pub rows: u32,
    pub count: u32,
    pub interval_ms: u32,
}

/// Where to download one sheet of previews. Only a signed-in user may, unlike with other pictures
#[derive(Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PreviewSheet"))]
pub struct Sheet {
    pub url: String,
    /// They hold the user's token, so they must never reach a log
    pub headers: HashMap<String, String>,
}

impl fmt::Debug for Sheet {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.debug_struct("Sheet").field("url", &self.url).finish_non_exhaustive()
    }
}
