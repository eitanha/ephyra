use std::sync::Arc;

use async_trait::async_trait;

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{
        Requests,
        api::{self, PlayMethod},
    },
    playback::{self, Method, Report},
};

/// Reports over HTTP
pub struct Reports {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

impl Reports {
    async fn send(&self, request: api::Request<()>) -> Result<(), Error> {
        let (server, token) = self.credentials.get().await?;
        self.requests.send(&server, Some(&token), request).await
    }
}

#[async_trait]
impl playback::Reports for Reports {
    async fn start(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::started(&in_jellyfins_words(report))).await
    }

    async fn progress(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::progressed(&in_jellyfins_words(report))).await
    }

    async fn stop(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::stopped(&in_jellyfins_words(report))).await
    }
}

fn in_jellyfins_words(report: &Report) -> api::playback::Report<'_> {
    api::playback::Report {
        item_id: &report.item.0,
        media_source_id: &report.version,
        play_session_id: &report.stream,
        play_method: match report.method {
            Method::Direct => PlayMethod::DirectPlay,
            Method::Transcoded => PlayMethod::Transcode,
        },
        audio_stream_index: report.tracks.audio,
        subtitle_stream_index: report.tracks.subtitles.map_or(-1, i64::from),
        position_ticks: report.position_ms * api::TICKS_PER_MS,
        is_paused: report.paused,
        can_seek: true,
    }
}
