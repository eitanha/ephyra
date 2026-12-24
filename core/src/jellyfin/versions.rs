//! The shapes in which Jellyfin sends an item's files.

use std::collections::HashMap;

use serde::Deserialize;

use super::number;
use crate::media::{AudioTrack, Previews, Range, SubtitleTrack, Version, VideoTrack};

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct VersionJson {
    id: String,
    name: Option<String>,
    container: Option<String>,
    size: Option<i64>,
    bitrate: Option<i64>,
    media_streams: Option<Vec<TrackJson>>,
    default_audio_stream_index: Option<i64>,
    /// -1 when the user turned them off
    default_subtitle_stream_index: Option<i64>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct TrackJson {
    #[serde(rename = "Type")]
    kind: String,
    index: i64,
    codec: Option<String>,
    profile: Option<String>,
    language: Option<String>,
    title: Option<String>,

    width: Option<i64>,
    height: Option<i64>,
    video_range_type: Option<String>,
    real_frame_rate: Option<f32>,
    bit_rate: Option<i64>,
    aspect_ratio: Option<String>,

    channels: Option<i64>,
    #[serde(default)]
    is_forced: bool,
    #[serde(default)]
    is_external: bool,
}

/// By the id of the file, and then by width. Jellyfin calls its previews this
pub type TrickplayJson = HashMap<String, HashMap<String, SheetsJson>>;

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct SheetsJson {
    width: i64,
    height: i64,
    /// How many are next to each other, and below each other
    tile_width: i64,
    tile_height: i64,
    thumbnail_count: i64,
    interval: i64,
}

impl SheetsJson {
    /// None when a number makes no sense, since the app divides by some of them
    fn previews(&self, server: &str, of: &str) -> Option<Previews> {
        let some = |json: i64| number(Some(json)).filter(|number| *number > 0);

        Some(Previews {
            server: server.into(),
            of: of.into(),
            width: some(self.width)?,
            height: some(self.height)?,
            columns: some(self.tile_width)?,
            rows: some(self.tile_height)?,
            count: some(self.thumbnail_count)?,
            interval_ms: some(self.interval)?,
        })
    }
}

impl VersionJson {
    pub fn on(self, server: &str, trickplay: &TrickplayJson) -> Version {
        let sheets = trickplay.get(&self.id).into_iter().flat_map(HashMap::values);
        let mut previews: Vec<_> = sheets.filter_map(|sheets| sheets.previews(server, &self.id)).collect();
        previews.sort_by_key(|previews| previews.width);

        let tracks = self.media_streams.unwrap_or_default();
        let of = |kind: &'static str| tracks.iter().filter(move |track| track.kind == kind);

        Version {
            id: self.id,
            name: self.name.unwrap_or_default(),
            container: self.container,
            size: self.size.and_then(|size| size.try_into().ok()),
            bitrate: number(self.bitrate),
            video: of("Video").find_map(TrackJson::video),
            audio: of("Audio").filter_map(TrackJson::audio).collect(),
            subtitles: of("Subtitle").filter_map(TrackJson::subtitles).collect(),
            default_audio: number(self.default_audio_stream_index),
            default_subtitles: number(self.default_subtitle_stream_index),
            previews,
        }
    }
}

impl TrackJson {
    fn video(&self) -> Option<VideoTrack> {
        Some(VideoTrack {
            codec: self.codec.clone().unwrap_or_default(),
            profile: self.profile.clone(),
            width: number(self.width)?,
            height: number(self.height)?,
            range: range(self.video_range_type.as_deref().unwrap_or_default()),
            frame_rate: self.real_frame_rate,
            bitrate: number(self.bit_rate),
            aspect_ratio: self.aspect_ratio.clone(),
        })
    }

    fn audio(&self) -> Option<AudioTrack> {
        Some(AudioTrack {
            index: number(Some(self.index))?,
            language: self.language.clone(),
            title: self.title.clone(),
            codec: self.codec.clone().unwrap_or_default(),
            profile: self.profile.clone(),
            channels: number(self.channels),
        })
    }

    fn subtitles(&self) -> Option<SubtitleTrack> {
        Some(SubtitleTrack {
            index: number(Some(self.index))?,
            language: self.language.clone(),
            title: self.title.clone(),
            codec: self.codec.clone().unwrap_or_default(),
            forced: self.is_forced,
            external: self.is_external,
        })
    }
}

/// Jellyfin also says which layers a video has, such as "DOVIWithHDR10"
fn range(name: &str) -> Range {
    match name {
        "HDR10" => Range::Hdr10,
        "HDR10Plus" => Range::Hdr10Plus,
        "HLG" => Range::Hlg,
        _ if name.starts_with("DOVI") && name != "DOVIInvalid" => Range::DolbyVision,
        _ => Range::Sdr,
    }
}
