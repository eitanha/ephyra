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
        let (server_id, token) = self.credentials.get().await?;
        self.requests.send(&server_id, Some(&token), request).await
    }
}

#[async_trait]
impl playback::Reports for Reports {
    async fn start(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::report_start(&to_api_report(report))).await
    }

    async fn progress(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::report_progress(&to_api_report(report))).await
    }

    async fn stop(&self, report: &Report) -> Result<(), Error> {
        self.send(api::playback::report_stop(&to_api_report(report))).await
    }
}

fn to_api_report(report: &Report) -> api::playback::Report<'_> {
    api::playback::Report {
        item_id: &report.item_id.0,
        media_source_id: &report.version_id,
        play_session_id: &report.stream_id,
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
