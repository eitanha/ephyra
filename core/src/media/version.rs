use serde::{Deserialize, Serialize};

/// One file of an item. Most have one. Another can be a different cut or quality
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "MediaVersion"))]
pub struct Version {
    pub id: String,
    pub name: String,
    /// The kind of file, such as "mkv"
    pub container: Option<String>,
    /// In bytes
    pub size: Option<u64>,
    /// In bits per second
    pub bitrate: Option<u32>,
    pub video: Option<VideoTrack>,
    pub audio: Vec<AudioTrack>,
    pub subtitles: Vec<SubtitleTrack>,
    /// What plays when the user chooses nothing, from their account's preferences
    pub default_audio: Option<u32>,
    pub default_subtitles: Option<u32>,
    /// Pictures for choosing a place in the video, the narrowest first. Often the server has none
    #[serde(default)]
    pub previews: Vec<Previews>,
}

/// Small pictures of a video, one for each `interval_ms`. They come in sheets of `columns` × `rows`, in the order of a text
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "VideoPreviews"))]
pub struct Previews {
    pub server: String,
    /// The id of the version they are of
    pub of: String,
    /// Of one picture, in pixels
    pub width: u32,
    pub height: u32,
    pub columns: u32,
    pub rows: u32,
    pub count: u32,
    pub interval_ms: u32,
}

/// Codecs, here and below, have the names ffmpeg gives them, such as "hevc"
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct VideoTrack {
    pub codec: String,
    /// Such as "Main 10"
    pub profile: Option<String>,
    pub width: u32,
    pub height: u32,
    pub range: Range,
    /// In frames per second
    pub frame_rate: Option<f32>,
    /// In bits per second
    pub bitrate: Option<u32>,
    /// Such as "2.39:1"
    pub aspect_ratio: Option<String>,
}

/// How bright and colorful a picture can get
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "VideoRange"))]
pub enum Range {
    Sdr,
    Hdr10,
    Hdr10Plus,
    Hlg,
    DolbyVision,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct AudioTrack {
    /// The number the server gives it
    pub index: u32,
    /// As the file says it, such as "eng"
    pub language: Option<String>,
    /// Such as "Director's commentary"
    pub title: Option<String>,
    pub codec: String,
    /// Such as "Dolby TrueHD + Dolby Atmos"
    pub profile: Option<String>,
    pub channels: Option<u32>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct SubtitleTrack {
    /// The number the server gives it
    pub index: u32,
    pub language: Option<String>,
    pub title: Option<String>,
    pub codec: String,
    /// Only for what is said in another language than the rest
    pub forced: bool,
    /// In a file of its own
    pub external: bool,
}
