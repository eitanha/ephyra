//! What a player can play, in the words of Jellyfin.

use serde_json::{Value, json};

use crate::{
    library::Range,
    playback::{AudioCodec, Capabilities, Container, SubtitleFormat, VideoCodec, VideoSupport},
};

/// As much as any file has, so that only the player and the connection are a limit
pub const BITRATE: u64 = 200_000_000;

/// More channels than this make a converted video only bigger
const CHANNELS: u32 = 6;

/// How the server packs what it converts. ExoPlayer and mpv play every codec below from it
const SEGMENTS: &str = "ts";

/// Tells the server what this player can play, and how to convert everything else
pub fn profile(player: &Capabilities) -> Value {
    let containers = names(&player.containers, container);
    let video = names(player.video.iter().map(|video| &video.codec), video);
    let audio = names(player.audio.iter().map(|audio| &audio.codec), audio);
    let channels = player.audio.iter().map(|audio| audio.channels).max().unwrap_or(2);

    let direct = json!({ "Type": "Video", "Container": containers, "VideoCodec": video, "AudioCodec": audio });
    let converted = json!({
        "Type": "Video",
        "Context": "Streaming",
        "Protocol": "hls",
        "Container": SEGMENTS,
        "VideoCodec": converted_video(player),
        "AudioCodec": converted_audio(player),
        "MaxAudioChannels": channels.min(CHANNELS).to_string(),
        "BreakOnNonKeyFrames": true,
    });

    json!({
        "Name": "Ephyra",
        "MaxStreamingBitrate": BITRATE,
        "MaxStaticBitrate": BITRATE,
        "DirectPlayProfiles": [direct],
        "TranscodingProfiles": [converted],
        "CodecProfiles": limits(player),
        "SubtitleProfiles": subtitles(&player.subtitles),
    })
}

/// The first one is what the server converts to. The others it only copies.
///
/// Every server can make H.264. Many have no hardware for the others
fn converted_video(player: &Capabilities) -> &'static str {
    let hevc = player.video.iter().any(|video| video.codec == VideoCodec::Hevc);
    if hevc { "h264,hevc" } else { "h264" }
}

/// In the player's order, but only what fits in the segments and what a server can make
fn converted_audio(player: &Capabilities) -> String {
    let fits = [AudioCodec::Aac, AudioCodec::Ac3, AudioCodec::Eac3, AudioCodec::Mp3];
    let codecs = player.audio.iter().map(|audio| &audio.codec).filter(|codec| fits.contains(codec));
    let names = names(codecs, audio);
    if names.is_empty() { "aac".into() } else { names }
}

/// What the player can play of each codec
fn limits(player: &Capabilities) -> Vec<Value> {
    let ranges = names(&player.ranges, range);
    let video = player.video.iter().map(|support| {
        let mut conditions = vec![
            limit("LessThanEqual", "Width", support.width.to_string()),
            limit("LessThanEqual", "Height", support.height.to_string()),
            limit("LessThanEqual", "VideoBitDepth", if support.ten_bit { "10" } else { "8" }.into()),
        ];
        if !ranges.is_empty() {
            conditions.push(limit("EqualsAny", "VideoRangeType", ranges.replace(',', "|")));
        }
        conditions.extend(level(support).map(|level| limit("LessThanEqual", "VideoLevel", level.to_string())));
        json!({ "Type": "Video", "Codec": video(support.codec), "Conditions": conditions })
    });
    let audio = player.audio.iter().map(|support| {
        let conditions = [limit("LessThanEqual", "AudioChannels", support.channels.to_string())];
        json!({ "Type": "VideoAudio", "Codec": audio(support.codec), "Conditions": conditions })
    });
    video.chain(audio).collect()
}

/// A video that does not say it, passes
fn limit(condition: &str, property: &str, value: String) -> Value {
    json!({ "Condition": condition, "Property": property, "Value": value, "IsRequired": false })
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
    let named = |formats: Vec<&SubtitleFormat>, method: &'static str| {
        let names = formats.into_iter().flat_map(|format| subtitle(*format).split(','));
        names.map(move |name| json!({ "Format": name, "Method": method })).collect::<Vec<_>>()
    };
    let inside = named(formats.iter().collect(), "Embed");
    let files = named(formats.iter().filter(is_text).collect(), "External");
    [inside, files].concat()
}

fn names<'a, T: Copy + 'a>(all: impl IntoIterator<Item = &'a T>, name: fn(T) -> &'static str) -> String {
    all.into_iter().map(|one| name(*one)).collect::<Vec<_>>().join(",")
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
            conditions.iter().find(|limit| limit["Property"] == "VideoLevel").unwrap()["Value"].clone()
        };
        assert_eq!([level(0), level(1), level(2)], ["51", "153", "13"]);
    }

    #[test]
    fn only_text_subtitles_come_as_files() {
        let profile = profile(&tv());

        let all = profile["SubtitleProfiles"].as_array().unwrap();
        let files: Vec<_> = all.iter().filter(|one| one["Method"] == "External").map(|one| &one["Format"]).collect();
        assert_eq!(files, ["srt", "subrip"]);
        assert!(all.iter().any(|one| one["Format"] == "pgssub" && one["Method"] == "Embed"));
    }
}
