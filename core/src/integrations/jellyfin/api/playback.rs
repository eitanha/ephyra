//! Choosing a stream, and reporting what is played.

use reqwest::Method;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use super::{MediaSource, Request, Ticks};

/// What to play, and what the player can do
#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
pub struct PlaybackInfoRequest<'a> {
    pub media_source_id: &'a str,
    pub audio_stream_index: Option<u32>,
    /// -1 for none. Without it, the server chooses some by itself
    pub subtitle_stream_index: i64,
    pub max_streaming_bitrate: u64,
    pub enable_direct_play: bool,
    pub enable_direct_stream: bool,
    pub enable_transcoding: bool,
    pub device_profile: Value,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
pub struct PlaybackInfo {
    #[serde(default)]
    pub media_sources: Vec<MediaSource>,
    pub play_session_id: Option<String>,
    pub error_code: Option<String>,
}

#[derive(Serialize)]
pub enum PlayMethod {
    DirectPlay,
    Transcode,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
pub struct Report<'a> {
    pub item_id: &'a str,
    pub media_source_id: &'a str,
    pub play_session_id: &'a str,
    pub play_method: PlayMethod,
    pub audio_stream_index: Option<u32>,
    /// -1 for none
    pub subtitle_stream_index: i64,
    #[serde(rename = "PositionTicks")]
    pub position: Ticks,
    pub is_paused: bool,
    pub can_seek: bool,
}

pub fn info(item_id: &str, request: &PlaybackInfoRequest) -> Request<PlaybackInfo> {
    Request::post(format!("/Items/{item_id}/PlaybackInfo")).body(json!(request))
}

/// Ends what the server converts for this device and playback
pub fn stop_encoding(device_id: &str, play_session_id: &str) -> Request<()> {
    let params = vec![("deviceId", device_id.into()), ("playSessionId", play_session_id.into())];
    Request::command(Method::DELETE, "/Videos/ActiveEncodings").params(params)
}

pub fn report_start(report: &Report) -> Request<()> {
    Request::command(Method::POST, "/Sessions/Playing").body(json!(report))
}

pub fn report_progress(report: &Report) -> Request<()> {
    Request::command(Method::POST, "/Sessions/Playing/Progress").body(json!(report))
}

pub fn report_stop(report: &Report) -> Request<()> {
    Request::command(Method::POST, "/Sessions/Playing/Stopped").body(json!(report))
}
