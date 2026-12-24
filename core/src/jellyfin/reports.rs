use std::sync::Arc;

use async_trait::async_trait;
use reqwest::Method as Verb;
use serde_json::json;

use super::{Call, Exchange, TICKS_PER_MS};
use crate::{
    Error,
    account::Credentials,
    playback::{Method, Report, Reports},
};

/// Reports over HTTP
pub struct ServerReports {
    pub exchange: Arc<dyn Exchange>,
    pub credentials: Arc<dyn Credentials>,
}

impl ServerReports {
    async fn send(&self, path: &str, report: &Report) -> Result<(), Error> {
        let (server, token) = self.credentials.get().await?;
        let method = match report.method {
            Method::Direct => "DirectPlay",
            Method::Transcoded => "Transcode",
        };
        let body = json!({
            "ItemId": report.item.to_string(),
            "MediaSourceId": report.version,
            "PlaySessionId": report.stream,
            "PlayMethod": method,
            "AudioStreamIndex": report.tracks.audio,
            "SubtitleStreamIndex": report.tracks.subtitles.map_or(-1, i64::from),
            "PositionTicks": report.position_ms * TICKS_PER_MS,
            "IsPaused": report.paused,
            "CanSeek": true,
        });
        let call = Call { token: Some(token), body: Some(body), ..Call::new(Verb::POST, &server, path) };
        self.exchange.send(call).await.map(drop)
    }
}

#[async_trait]
impl Reports for ServerReports {
    async fn start(&self, report: &Report) -> Result<(), Error> {
        self.send("/Sessions/Playing", report).await
    }

    async fn progress(&self, report: &Report) -> Result<(), Error> {
        self.send("/Sessions/Playing/Progress", report).await
    }

    async fn stop(&self, report: &Report) -> Result<(), Error> {
        self.send("/Sessions/Playing/Stopped", report).await
    }
}
