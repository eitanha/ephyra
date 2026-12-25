use std::{collections::HashMap, sync::Arc};

use async_trait::async_trait;
use reqwest::Method as Verb;
use serde::Deserialize;
use serde_json::json;
use url::Url;

use super::{
    Call, Exchange, Identity,
    profile::{BITRATE, profile},
    read,
};
use crate::{
    Error,
    account::Credentials,
    playback::{Capabilities, Chosen, Method, Stream, Streams, SubtitleFile, SubtitleFormat, Subtitles, Wanted},
    server::{Address, Addresses},
};

/// Asks for streams over HTTP
pub struct ServerStreams {
    pub exchange: Arc<dyn Exchange>,
    pub credentials: Arc<dyn Credentials>,
    pub addresses: Arc<dyn Addresses>,
    pub identity: Identity,
}

#[async_trait]
impl Streams for ServerStreams {
    async fn choose(&self, wanted: &Wanted, player: &Capabilities) -> Result<Chosen, Error> {
        let (server, token) = self.credentials.get().await?;
        let body = json!({
            "MediaSourceId": wanted.version,
            "AudioStreamIndex": wanted.tracks.audio,
            // Without it, the server would choose some by itself
            "SubtitleStreamIndex": wanted.tracks.subtitles.map_or(-1, i64::from),
            "MaxStreamingBitrate": BITRATE,
            "EnableDirectPlay": true,
            "EnableDirectStream": true,
            "EnableTranscoding": true,
            "DeviceProfile": profile(player),
        });
        let path = format!("/Items/{}/PlaybackInfo", wanted.item);
        let call = Call { token: Some(token.clone()), body: Some(body), ..Call::new(Verb::POST, &server, &path) };
        let answer: AnswerJson = read(&self.exchange.send(call).await?)?;

        let headers = self.identity.headers(&token);
        answer.chosen(wanted, &self.addresses.current(&server).await?, headers)
    }

    async fn release(&self, id: &str) -> Result<(), Error> {
        let (server, token) = self.credentials.get().await?;
        let params = vec![("deviceId", self.identity.device().into()), ("playSessionId", id.into())];
        let call = Call { token: Some(token), params, ..Call::new(Verb::DELETE, &server, "/Videos/ActiveEncodings") };
        self.exchange.send(call).await.map(drop)
    }
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct AnswerJson {
    #[serde(default)]
    media_sources: Vec<SourceJson>,
    play_session_id: Option<String>,
    error_code: Option<String>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct SourceJson {
    id: String,
    #[serde(default)]
    supports_direct_play: bool,
    transcoding_url: Option<String>,
    #[serde(default)]
    media_streams: Vec<TrackJson>,
    #[serde(default)]
    media_attachments: Vec<AttachmentJson>,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct TrackJson {
    #[serde(rename = "Type")]
    kind: String,
    index: i64,
    #[serde(default)]
    is_external: bool,
    delivery_method: Option<String>,
    delivery_url: Option<String>,
}

/// A file inside the video file
#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct AttachmentJson {
    file_name: Option<String>,
    mime_type: Option<String>,
    delivery_url: Option<String>,
}

impl AnswerJson {
    fn chosen(self, wanted: &Wanted, address: &Address, headers: HashMap<String, String>) -> Result<Chosen, Error> {
        let refused = self.error_code.unwrap_or_else(|| "the server offers no stream".into());
        let id = self.play_session_id.unwrap_or_default();
        let source = self.media_sources.into_iter().find(|source| source.id == wanted.version);
        let source = source.ok_or_else(|| Error::Unplayable { detail: refused.clone() })?;

        let (method, url) = match &source.transcoding_url {
            _ if source.supports_direct_play => (Method::Direct, file(address, wanted, &id)),
            Some(link) => (Method::Transcoded, without_token(address, link)),
            None => return Err(Error::Unplayable { detail: refused }),
        };
        let stream = Stream {
            url: url.into(),
            headers,
            audio: if method == Method::Direct { source.audio() } else { Vec::new() },
            subtitles: source.media_streams.iter().filter_map(|track| track.subtitles(address)).collect(),
            fonts: if method == Method::Direct { Vec::new() } else { source.fonts(address) },
            tracks: wanted.tracks,
        };
        Ok(Chosen { id, method, stream })
    }
}

impl SourceJson {
    fn audio(&self) -> Vec<u32> {
        let inside = self.media_streams.iter().filter(|track| track.kind == "Audio" && !track.is_external);
        inside.filter_map(|track| track.index.try_into().ok()).collect()
    }

    fn fonts(&self, address: &Address) -> Vec<String> {
        let fonts = self.media_attachments.iter().filter(|attachment| attachment.is_font());
        fonts.filter_map(|font| Some(without_token(address, font.delivery_url.as_ref()?).into())).collect()
    }
}

impl AttachmentJson {
    /// Files name their type in many ways, and some only say that it is a file
    fn is_font(&self) -> bool {
        let mime = self.mime_type.as_deref().unwrap_or_default().to_ascii_lowercase();
        let name = self.file_name.as_deref().unwrap_or_default().to_ascii_lowercase();
        mime.contains("font")
            || mime.contains("opentype")
            || [".ttf", ".otf", ".ttc", ".otc"].iter().any(|ending| name.ends_with(ending))
    }
}

impl TrackJson {
    /// None when only the server can show them, by drawing them into the video
    fn subtitles(&self, address: &Address) -> Option<Subtitles> {
        if self.kind != "Subtitle" {
            return None;
        }
        let file = match self.delivery_method.as_deref()? {
            "Embed" => None,
            "External" => Some(subtitle_file(without_token(address, self.delivery_url.as_ref()?))?),
            _ => return None,
        };
        Some(Subtitles { index: self.index.try_into().ok()?, file })
    }
}

/// The original file
fn file(address: &Address, wanted: &Wanted, id: &str) -> Url {
    let mut url = address.join(&format!("/Videos/{}/stream", wanted.item));
    url.query_pairs_mut()
        .append_pair("static", "true")
        .append_pair("mediaSourceId", &wanted.version)
        .append_pair("playSessionId", id);
    url
}

/// The server puts the user's token in its links. It goes in a header instead, so it never shows up in a log
fn without_token(address: &Address, link: &str) -> Url {
    let (path, query) = link.split_once('?').unwrap_or((link, ""));
    let is_token = |param: &&str| {
        let name = param.split('=').next().unwrap_or_default();
        ["api_key", "apikey"].iter().any(|token| name.eq_ignore_ascii_case(token))
    };
    let rest: Vec<_> = query.split('&').filter(|param| !param.is_empty() && !is_token(param)).collect();

    let mut url = address.join(path);
    url.set_query((!rest.is_empty()).then(|| rest.join("&")).as_deref());
    url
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_link_loses_its_token_and_nothing_else() {
        let address = "https://example.com/jellyfin".parse().unwrap();
        let url = |link| without_token(&address, link).to_string();

        let expected = "https://example.com/jellyfin/videos/a/master.m3u8?VideoCodec=h264&Reasons=A%2cB";
        assert_eq!(url("/videos/a/master.m3u8?VideoCodec=h264&api_key=secret&Reasons=A%2cB"), expected);
        assert_eq!(url("/videos/a/master.m3u8?ApiKey=secret&VideoCodec=h264&Reasons=A%2cB"), expected);
        assert_eq!(url("/Videos/a/Stream.vtt?api_key=secret"), "https://example.com/jellyfin/Videos/a/Stream.vtt");
    }
}
