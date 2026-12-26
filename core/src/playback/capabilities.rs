use crate::library::Range;

/// What a player can play right now. Each list starts with what it prefers
#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record), uniffi(name = "PlayerCapabilities"))]
pub struct Capabilities {
    pub containers: Vec<Container>,
    pub video: Vec<VideoSupport>,
    pub audio: Vec<AudioSupport>,
    /// What the screen shows as it was meant
    pub ranges: Vec<Range>,
    pub subtitles: Vec<SubtitleFormat>,
}

/// What a file is packed in
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum), uniffi(name = "MediaContainer"))]
pub enum Container {
    /// Also WebM
    Matroska,
    Mp4,
    MpegTs,
}

#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct VideoSupport {
    pub codec: VideoCodec,
    /// The highest level, ten times: 51 is level 5.1
    pub level: Option<u32>,
    pub width: u32,
    pub height: u32,
    /// Whether it decodes 10 bits for each color. HDR needs that
    pub ten_bit: bool,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum VideoCodec {
    H264,
    Hevc,
    Av1,
    Vp9,
    Vp8,
    Mpeg2,
}

#[derive(Debug, Clone, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Record))]
pub struct AudioSupport {
    pub codec: AudioCodec,
    pub channels: u32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum AudioCodec {
    Aac,
    Ac3,
    Eac3,
    Dts,
    DtsHd,
    TrueHd,
    Flac,
    Opus,
    Vorbis,
    Mp3,
    Mp2,
    Pcm,
    Alac,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum SubtitleFormat {
    SubRip,
    WebVtt,
    /// Also its older form, SSA
    Ass,
    /// The text inside MP4 files
    MovText,
    /// Pictures, as on a Blu-ray
    Pgs,
    /// Pictures, as on a DVD
    VobSub,
    /// Pictures, as on television
    Dvb,
}
