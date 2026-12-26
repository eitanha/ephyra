use std::collections::HashMap;

use serde::Deserialize;

/// One file of an item
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct MediaSource {
    pub id: String,
    pub name: Option<String>,
    pub container: Option<String>,
    pub size: Option<i64>,
    pub bitrate: Option<i64>,
    pub media_streams: Option<Vec<MediaStream>>,
    pub default_audio_stream_index: Option<i64>,
    /// -1 when the user turned them off
    pub default_subtitle_stream_index: Option<i64>,

    /// This and the next two only say something in a [`PlaybackInfo`](super::PlaybackInfo)
    #[serde(default)]
    pub supports_direct_play: bool,
    pub transcoding_url: Option<String>,
    pub media_attachments: Option<Vec<MediaAttachment>>,
}

/// One track of a file
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct MediaStream {
    /// "Video", "Audio" or "Subtitle", among others
    #[serde(rename = "Type")]
    pub kind: String,
    pub index: i64,
    pub codec: Option<String>,
    pub profile: Option<String>,
    pub language: Option<String>,
    pub title: Option<String>,

    pub width: Option<i64>,
    pub height: Option<i64>,
    pub video_range_type: Option<String>,
    pub real_frame_rate: Option<f32>,
    pub bit_rate: Option<i64>,
    pub aspect_ratio: Option<String>,

    pub channels: Option<i64>,
    #[serde(default)]
    pub is_forced: bool,
    #[serde(default)]
    pub is_external: bool,

    /// How the player gets it: "Embed" or "External", among others
    pub delivery_method: Option<String>,
    pub delivery_url: Option<String>,
}

/// A file inside the video file, such as a font
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct MediaAttachment {
    pub file_name: Option<String>,
    pub mime_type: Option<String>,
    pub delivery_url: Option<String>,
}

/// By the id of the source, and then by width
pub type Trickplay = HashMap<String, HashMap<String, TrickplayInfo>>;

/// Small pictures of a video, many on one sheet
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct TrickplayInfo {
    pub width: i64,
    pub height: i64,
    /// How many are next to each other, and below each other
    pub tile_width: i64,
    pub tile_height: i64,
    pub thumbnail_count: i64,
    pub interval: i64,
}
