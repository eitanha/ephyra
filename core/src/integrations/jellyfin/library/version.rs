//! Turns Jellyfin's files of an item into ours.

use std::collections::HashMap;

use super::{ms, number};
use crate::{
    image::Previews,
    integrations::jellyfin::api,
    library::{AudioTrack, Intro, Range, SubtitleTrack, Version, VideoTrack},
};

/// `server` is who sent it
pub fn version(source: api::MediaSource, server: &str, trickplay: &api::Trickplay) -> Version {
    let sheets = trickplay.get(&source.id).into_iter().flat_map(HashMap::values);
    let mut previews: Vec<_> = sheets.filter_map(|sheets| self::previews(sheets, server, &source.id)).collect();
    previews.sort_by_key(|previews| previews.width);

    let tracks = source.media_streams.unwrap_or_default();
    let of = |kind: &'static str| tracks.iter().filter(move |track| track.kind == kind);

    Version {
        id: source.id,
        name: source.name.unwrap_or_default(),
        container: source.container,
        size: source.size.and_then(|size| size.try_into().ok()),
        bitrate: number(source.bitrate),
        video: of("Video").find_map(video),
        audio: of("Audio").filter_map(audio).collect(),
        subtitles: of("Subtitle").filter_map(subtitles).collect(),
        default_audio: number(source.default_audio_stream_index),
        default_subtitles: number(source.default_subtitle_stream_index),
        previews,
    }
}

/// None when a number makes no sense, since the app divides by some of them
fn previews(sheets: &api::TrickplayInfo, server: &str, of: &str) -> Option<Previews> {
    let some = |json: i64| number(Some(json)).filter(|number| *number > 0);

    Some(Previews {
        server: server.into(),
        of: of.into(),
        width: some(sheets.width)?,
        height: some(sheets.height)?,
        columns: some(sheets.tile_width)?,
        rows: some(sheets.tile_height)?,
        count: some(sheets.thumbnail_count)?,
        interval_ms: some(sheets.interval)?,
    })
}

fn video(track: &api::MediaStream) -> Option<VideoTrack> {
    Some(VideoTrack {
        codec: track.codec.clone().unwrap_or_default(),
        profile: track.profile.clone(),
        width: number(track.width)?,
        height: number(track.height)?,
        range: range(track.video_range_type.as_deref().unwrap_or_default()),
        frame_rate: track.real_frame_rate,
        bitrate: number(track.bit_rate),
        aspect_ratio: track.aspect_ratio.clone(),
    })
}

fn audio(track: &api::MediaStream) -> Option<AudioTrack> {
    Some(AudioTrack {
        index: number(Some(track.index))?,
        language: track.language.clone(),
        title: track.title.clone(),
        codec: track.codec.clone().unwrap_or_default(),
        profile: track.profile.clone(),
        channels: number(track.channels),
    })
}

fn subtitles(track: &api::MediaStream) -> Option<SubtitleTrack> {
    Some(SubtitleTrack {
        index: number(Some(track.index))?,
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
    Some(Intro { start_ms: ms(Some(segment.start_ticks))?, end_ms: ms(Some(segment.end_ticks))? })
}
