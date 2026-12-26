//! Turns Jellyfin's files of an item into ours.

use std::collections::HashMap;

use super::{ticks_to_ms, to_u32};
use crate::{
    image::Previews,
    integrations::jellyfin::api,
    library::{AudioTrack, Intro, Range, SubtitleTrack, Version, VideoTrack},
};

/// `server_id` is who sent it
pub fn version(source: api::MediaSource, server_id: &str, trickplay: &api::Trickplay) -> Version {
    let sheets = trickplay.get(&source.id).into_iter().flat_map(HashMap::values);
    let mut previews: Vec<_> = sheets.filter_map(|sheets| self::previews(sheets, server_id, &source.id)).collect();
    previews.sort_by_key(|previews| previews.width);

    let tracks = source.media_streams.unwrap_or_default();
    let tracks_of = |kind: &'static str| tracks.iter().filter(move |track| track.kind == kind);

    Version {
        id: source.id,
        name: source.name.unwrap_or_default(),
        container: source.container,
        size: source.size.and_then(|size| size.try_into().ok()),
        bitrate: to_u32(source.bitrate),
        video: tracks_of("Video").find_map(video),
        audio: tracks_of("Audio").filter_map(audio).collect(),
        subtitles: tracks_of("Subtitle").filter_map(subtitles).collect(),
        default_audio: to_u32(source.default_audio_stream_index),
        default_subtitles: to_u32(source.default_subtitle_stream_index),
        previews,
    }
}

/// None when a number makes no sense, since the app divides by some of them
fn previews(sheets: &api::TrickplayInfo, server_id: &str, version_id: &str) -> Option<Previews> {
    let positive = |json: i64| to_u32(Some(json)).filter(|to_u32| *to_u32 > 0);

    Some(Previews {
        server_id: server_id.into(),
        version_id: version_id.into(),
        width: positive(sheets.width)?,
        height: positive(sheets.height)?,
        columns: positive(sheets.tile_width)?,
        rows: positive(sheets.tile_height)?,
        count: positive(sheets.thumbnail_count)?,
        interval_ms: positive(sheets.interval)?,
    })
}

fn video(track: &api::MediaStream) -> Option<VideoTrack> {
    Some(VideoTrack {
        codec: track.codec.clone().unwrap_or_default(),
        profile: track.profile.clone(),
        width: to_u32(track.width)?,
        height: to_u32(track.height)?,
        range: range(track.video_range_type.as_deref().unwrap_or_default()),
        frame_rate: track.real_frame_rate,
        bitrate: to_u32(track.bit_rate),
        aspect_ratio: track.aspect_ratio.clone(),
    })
}

fn audio(track: &api::MediaStream) -> Option<AudioTrack> {
    Some(AudioTrack {
        index: to_u32(Some(track.index))?,
        language: track.language.clone(),
        title: track.title.clone(),
        codec: track.codec.clone().unwrap_or_default(),
        profile: track.profile.clone(),
        channels: to_u32(track.channels),
    })
}

fn subtitles(track: &api::MediaStream) -> Option<SubtitleTrack> {
    Some(SubtitleTrack {
        index: to_u32(Some(track.index))?,
        language: track.language.clone(),
        title: track.title.clone(),
        codec: track.codec.clone().unwrap_or_default(),
        forced: track.is_forced,
        external: track.is_external,
    })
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

pub fn intro(segment: &api::Segment) -> Option<Intro> {
    Some(Intro { start_ms: ticks_to_ms(Some(segment.start_ticks))?, end_ms: ticks_to_ms(Some(segment.end_ticks))? })
}
