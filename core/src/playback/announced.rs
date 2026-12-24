use std::sync::Arc;

use async_trait::async_trait;

use super::{Report, Reports};
use crate::Error;

/// Says when a playback has changed what the server knows, so that open pages ask again
pub struct Announced {
    pub reports: Arc<dyn Reports>,
    pub changed: Arc<dyn Fn() + Send + Sync>,
}

#[async_trait]
impl Reports for Announced {
    async fn start(&self, report: &Report) -> Result<(), Error> {
        self.reports.start(report).await
    }

    async fn progress(&self, report: &Report) -> Result<(), Error> {
        self.reports.progress(report).await
    }

    async fn stop(&self, report: &Report) -> Result<(), Error> {
        self.reports.stop(report).await?;
        (self.changed)();
        Ok(())
    }
}
