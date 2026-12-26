use std::{collections::HashMap, sync::Arc};

use async_trait::async_trait;
use url::Url;

use super::profile::{MAX_BITRATE, profile};
use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{
        Requests,
        api::{self, links},
    },
    playback::{
        self, Capabilities, Method, SelectedStream, Stream, StreamRequest, SubtitleFile, SubtitleFormat, Subtitles,
    },
    server::Addresses,
};

/// Asks for streams over HTTP
pub struct Streams {
    pub api: api::Client,
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
    pub addresses: Arc<dyn Addresses>,
}

#[async_trait]
impl playback::Streams for Streams {
    async fn select(&self, request: &StreamRequest, capabilities: &Capabilities) -> Result<SelectedStream, Error> {
        let (server_id, token) = self.credentials.get().await?;
        let info_request = api::playback::info(
            &request.item_id.0,
            &api::playback::PlaybackInfoRequest {
                media_source_id: &request.version_id,
                audio_stream_index: request.tracks.audio,
                subtitle_stream_index: request.tracks.subtitles.map_or(-1, i64::from),
                max_streaming_bitrate: MAX_BITRATE,
                enable_direct_play: true,
                enable_direct_stream: true,
                enable_transcoding: true,
                device_profile: profile(capabilities),
            },
        );
        let answer = self.requests.send(&server_id, Some(&token), info_request).await?;

        let address = self.addresses.current(&server_id).await?;
        selected_stream(answer, request, address.url(), self.api.headers(&token))
    }

    async fn release(&self, stream_id: &str) -> Result<(), Error> {
        let (server_id, token) = self.credentials.get().await?;
        self.requests
            .send(&server_id, Some(&token), api::playback::stop_encoding(self.api.device_id(), stream_id))
            .await
    }
}

fn selected_stream(
    answer: api::PlaybackInfo,
    request: &StreamRequest,
    server_url: &Url,
    headers: HashMap<String, String>,
) -> Result<SelectedStream, Error> {
    let refused = answer.error_code.unwrap_or_else(|| "the server offers no stream".into());
    let id = answer.play_session_id.unwrap_or_default();
    let source = answer.media_sources.into_iter().find(|source| source.id == request.version_id);
    let source = source.ok_or_else(|| Error::Unplayable { detail: refused.clone() })?;

    let (method, url) = match &source.transcoding_url {
        _ if source.supports_direct_play => {
            (Method::Direct, links::file(server_url, &request.item_id.0, &request.version_id, &id))
        }
        Some(link) => (Method::Transcoded, links::without_token(server_url, link)),
        None => return Err(Error::Unplayable { detail: refused }),
    };
    let tracks = source.media_streams.unwrap_or_default();
    let attachments = source.media_attachments.unwrap_or_default();
    let stream = Stream {
        url: url.into(),
        headers,
        audio: if method == Method::Direct { audio(&tracks) } else { Vec::new() },
        subtitles: tracks.iter().filter_map(|track| subtitles(track, server_url)).collect(),
        fonts: if method == Method::Direct { Vec::new() } else { fonts(&attachments, server_url) },
        tracks: request.tracks,
    };
    Ok(SelectedStream { id, method, stream })
}

fn audio(tracks: &[api::MediaStream]) -> Vec<u32> {
    let inside = tracks.iter().filter(|track| track.kind == "Audio" && !track.is_external);
    inside.filter_map(|track| track.index.try_into().ok()).collect()
}

fn fonts(attachments: &[api::MediaAttachment], server_url: &Url) -> Vec<String> {
    let fonts = attachments.iter().filter(|attachment| is_font(attachment));
    fonts.filter_map(|font| Some(links::without_token(server_url, font.delivery_url.as_ref()?).into())).collect()
}

/// Files name their type in many ways, and some only say that it is a file
fn is_font(attachment: &api::MediaAttachment) -> bool {
    let mime = attachment.mime_type.as_deref().unwrap_or_default().to_ascii_lowercase();
    let name = attachment.file_name.as_deref().unwrap_or_default().to_ascii_lowercase();
    mime.contains("font")
        || mime.contains("opentype")
        || [".ttf", ".otf", ".ttc", ".otc"].iter().any(|extension| name.ends_with(extension))
}

/// None when only the server can show them, by drawing them into the video
fn subtitles(track: &api::MediaStream, server_url: &Url) -> Option<Subtitles> {
    if track.kind != "Subtitle" {
        return None;
    }
    let file = match track.delivery_method.as_deref()? {
        "Embed" => None,
        "External" => Some(subtitle_file(links::without_token(server_url, track.delivery_url.as_ref()?))?),
        _ => return None,
    };
    Some(Subtitles { index: track.index.try_into().ok()?, file })
}

/// The link ends in what the server turns the subtitles into
fn subtitle_file(url: Url) -> Option<SubtitleFile> {
    let format = match url.path().rsplit('.').next()?.to_ascii_lowercase().as_str() {
        "srt" | "subrip" => SubtitleFormat::SubRip,
        "vtt" | "webvtt" => SubtitleFormat::WebVtt,
        "ass" | "ssa" => SubtitleFormat::Ass,
        _ => return None,
    };
    Some(SubtitleFile { url: url.into(), format })
}
