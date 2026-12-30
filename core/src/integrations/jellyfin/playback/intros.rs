use std::sync::Arc;

use async_trait::async_trait;

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{Requests, api},
    playback::{self, Intro},
};

/// Finds the intros that the server has marked
pub struct IntroFinder {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl playback::IntroFinder for IntroFinder {
    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error> {
        let intros = self.requests.send_as(&*self.credentials, api::items::intros(version_id)).await?;
        Ok(intros.items.first().and_then(intro))
    }
}

fn intro(segment: &api::Segment) -> Option<Intro> {
    Some(Intro { start: segment.start.duration()?, end: segment.end.duration()? })
}
