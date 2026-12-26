//! What a player can play, in the words of Jellyfin.

use serde_json::{Value, json};

use crate::{
    library::Range,
    playback::{AudioCodec, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport},
};

/// As much as any file has, so that only the player and the connection are a limit
pub const MAX_BITRATE: u64 = 200_000_000;

/// More channels than this make a converted video only bigger
const MAX_CHANNELS: u32 = 6;

/// How the server packs what it converts. ExoPlayer and mpv play every codec below from it
const SEGMENT_CONTAINER: &str = "ts";

/// Tells the server what this player can play, and how to convert everything else
pub fn profile(capabilities: &Capabilities) -> Value {
    let containers = names(&capabilities.containers, container);
    let video = names(capabilities.video.iter().map(|video| &video.codec), video);
    let audio = names(capabilities.audio.iter().map(|audio| &audio.codec), audio);
    let channels = capabilities.audio.iter().map(|audio| audio.channels).max().unwrap_or(2);

    let direct = json!({ "Type": "Video", "Container": containers, "VideoCodec": video, "AudioCodec": audio });
    let transcoding = json!({
        "Type": "Video",
        "Context": "Streaming",
        "Protocol": "hls",
        "Container": SEGMENT_CONTAINER,
        "VideoCodec": transcoding_video_codecs(capabilities),
        "AudioCodec": transcoding_audio_codecs(capabilities),
        "MaxAudioChannels": channels.min(MAX_CHANNELS).to_string(),
        "BreakOnNonKeyFrames": true,
    });

    json!({
        "Name": "Ephyra",
        "MaxStreamingBitrate": MAX_BITRATE,
        "MaxStaticBitrate": MAX_BITRATE,
        "DirectPlayProfiles": [direct],
        "TranscodingProfiles": [transcoding],
        "CodecProfiles": codec_profiles(capabilities),
        "SubtitleProfiles": subtitles(&capabilities.subtitles),
    })
}

/// The first one is what the server converts to. The others it only copies.
///
/// Every server can make H.264. Many have no hardware for the others
fn transcoding_video_codecs(capabilities: &Capabilities) -> &'static str {
    let hevc = capabilities.video.iter().any(|video| video.codec == VideoCodec::Hevc);
    if hevc { "h264,hevc" } else { "h264" }
}

/// In the player's order, but only what fits in the segments and what a server can make
fn transcoding_audio_codecs(capabilities: &Capabilities) -> String {
    let supported = [AudioCodec::Aac, AudioCodec::Ac3, AudioCodec::Eac3, AudioCodec::Mp3];
    let codecs = capabilities.audio.iter().map(|audio| &audio.codec).filter(|codec| supported.contains(codec));
    let names = names(codecs, audio);
    if names.is_empty() { "aac".into() } else { names }
}

/// What the player can play of each codec
fn codec_profiles(capabilities: &Capabilities) -> Vec<Value> {
    let ranges = names(&capabilities.ranges, range);
    let video = capabilities.video.iter().map(|support| {
        let mut conditions = vec![
            condition("LessThanEqual", "Width", support.width.to_string()),
            condition("LessThanEqual", "Height", support.height.to_string()),
            condition("LessThanEqual", "VideoBitDepth", if support.ten_bit { "10" } else { "8" }.into()),
        ];
        if !ranges.is_empty() {
            conditions.push(condition("EqualsAny", "VideoRangeType", ranges.replace(',', "|")));
        }
        conditions.extend(level(support).map(|level| condition("LessThanEqual", "VideoLevel", level.to_string())));
        json!({ "Type": "Video", "Codec": video(support.codec), "Conditions": conditions })
    });
    let audio = capabilities.audio.iter().map(|support| {
        let conditions = [condition("LessThanEqual", "AudioChannels", support.channels.to_string())];
        json!({ "Type": "VideoAudio", "Codec": audio(support.codec), "Conditions": conditions })
    });
    video.chain(audio).collect()
}

/// A video that does not say it, passes
fn condition(comparison: &str, property: &str, value: String) -> Value {
    json!({ "Condition": comparison, "Property": property, "Value": value, "IsRequired": false })
}

/// Each codec counts its levels in its own way
fn level(support: &VideoSupport) -> Option<u32> {
    let level = support.level?;
    match support.codec {
        VideoCodec::H264 => Some(level),
        VideoCodec::Hevc => Some(level * 3),
        VideoCodec::Av1 => Some((level / 10).checked_sub(2)? * 4 + level % 10),
        VideoCodec::Vp9 | VideoCodec::Vp8 | VideoCodec::Mpeg2 => None,
    }
}

/// Text can also come as a file, and the server turns what is not listed into the first one that is
fn subtitles(formats: &[SubtitleFormat]) -> Vec<Value> {
    let is_text = |format: &&SubtitleFormat| {
        matches!(format, SubtitleFormat::SubRip | SubtitleFormat::WebVtt | SubtitleFormat::Ass)
    };
    let profiles = |formats: Vec<&SubtitleFormat>, method: &'static str| {
        let names = formats.into_iter().flat_map(|format| subtitle(*format).split(','));
        names.map(move |name| json!({ "Format": name, "Method": method })).collect::<Vec<_>>()
    };
    let embedded = profiles(formats.iter().collect(), "Embed");
    let external = profiles(formats.iter().filter(is_text).collect(), "External");
    [embedded, external].concat()
}

fn names<'a, T: Copy + 'a>(values: impl IntoIterator<Item = &'a T>, name: fn(T) -> &'static str) -> String {
    values.into_iter().map(|value| name(*value)).collect::<Vec<_>>().join(",")
}

fn container(container: Container) -> &'static str {
    match container {
        Container::Matroska => "mkv,webm",
        Container::Mp4 => "mp4,m4v,mov",
        Container::MpegTs => "ts,mpegts,m2ts",
    }
}

fn video(codec: VideoCodec) -> &'static str {
    match codec {
        VideoCodec::H264 => "h264",
        VideoCodec::Hevc => "hevc",
        VideoCodec::Av1 => "av1",
        VideoCodec::Vp9 => "vp9",
        VideoCodec::Vp8 => "vp8",
        VideoCodec::Mpeg2 => "mpeg2video",
    }
}

fn audio(codec: AudioCodec) -> &'static str {
    match codec {
        AudioCodec::Aac => "aac",
        AudioCodec::Ac3 => "ac3",
        AudioCodec::Eac3 => "eac3",
        // Jellyfin calls every kind of DTS the same. A player without DTS-HD plays the part of it that is DTS
        AudioCodec::Dts | AudioCodec::DtsHd => "dts,dca",
        AudioCodec::TrueHd => "truehd",
        AudioCodec::Flac => "flac",
        AudioCodec::Opus => "opus",
        AudioCodec::Vorbis => "vorbis",
        AudioCodec::Mp3 => "mp3",
        AudioCodec::Mp2 => "mp2",
        AudioCodec::Pcm => "pcm_s16le,pcm_s24le",
        AudioCodec::Alac => "alac",
    }
}

/// A screen that shows one of these also shows Dolby Vision with that as its base
fn range(range: Range) -> &'static str {
    match range {
        Range::Sdr => "SDR,DOVIWithSDR",
        Range::Hdr10 => "HDR10,HDR10Plus,DOVIWithHDR10,DOVIWithHDR10Plus,DOVIWithEL,DOVIWithELHDR10Plus",
        Range::Hdr10Plus => "HDR10Plus",
        Range::Hlg => "HLG,DOVIWithHLG",
        Range::DolbyVision => "DOVI",
    }
}

fn subtitle(format: SubtitleFormat) -> &'static str {
    match format {
        SubtitleFormat::SubRip => "srt,subrip",
        SubtitleFormat::WebVtt => "vtt,webvtt",
        SubtitleFormat::Ass => "ass,ssa",
        SubtitleFormat::MovText => "mov_text",
        SubtitleFormat::Pgs => "pgssub,pgs",
        SubtitleFormat::VobSub => "dvdsub",
        SubtitleFormat::Dvb => "dvbsub",
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::playback::AudioSupport;

    fn tv() -> Capabilities {
        let video = |codec, level, ten_bit| VideoSupport { codec, level, width: 3840, height: 2160, ten_bit };
        Capabilities {
            containers: vec![Container::Matroska, Container::Mp4],
            video: vec![
                video(VideoCodec::H264, Some(51), false),
                video(VideoCodec::Hevc, Some(51), true),
                video(VideoCodec::Av1, Some(51), true),
            ],
            audio: vec![
                AudioSupport { codec: AudioCodec::Eac3, channels: 6 },
                AudioSupport { codec: AudioCodec::Dts, channels: 8 },
                AudioSupport { codec: AudioCodec::Aac, channels: 8 },
            ],
            ranges: vec![Range::Sdr, Range::Hdr10],
            subtitles: vec![SubtitleFormat::SubRip, SubtitleFormat::Pgs],
        }
    }

    #[test]
    fn it_names_what_the_player_can_do() {
        let profile = profile(&tv());

        let expected = json!({
            "Type": "Video", "Container": "mkv,webm,mp4,m4v,mov", "VideoCodec": "h264,hevc,av1", "AudioCodec": "eac3,dts,dca,aac",
        });
        assert_eq!(profile["DirectPlayProfiles"], json!([expected]));
        assert_eq!(profile["TranscodingProfiles"][0]["AudioCodec"], "eac3,aac", "DTS cannot be made");
        assert_eq!(profile["TranscodingProfiles"][0]["MaxAudioChannels"], "6");
    }

    #[test]
    fn each_codec_has_its_own_levels() {
        let profile = profile(&tv());

        let level = |codec: usize| {
            let conditions = profile["CodecProfiles"][codec]["Conditions"].as_array().unwrap();
            conditions.iter().find(|condition| condition["Property"] == "VideoLevel").unwrap()["Value"].clone()
        };
        assert_eq!([level(0), level(1), level(2)], ["51", "153", "13"]);
    }

    #[test]
    fn only_text_subtitles_come_as_files() {
        let profile = profile(&tv());

        let values = profile["SubtitleProfiles"].as_array().unwrap();
        let external: Vec<_> =
            values.iter().filter(|value| value["Method"] == "External").map(|value| &value["Format"]).collect();
        assert_eq!(external, ["srt", "subrip"]);
        assert!(values.iter().any(|value| value["Format"] == "pgssub" && value["Method"] == "Embed"));
    }
}
