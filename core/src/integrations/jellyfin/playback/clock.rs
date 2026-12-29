use std::{sync::Arc, time::SystemTime};

use async_trait::async_trait;

use crate::{account::Credentials, integrations::jellyfin::Requests, playback};

/// The clock of the server that an account is on
pub struct Clock {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl playback::Clock for Clock {
    async fn now(&self) -> SystemTime {
        match self.credentials.get().await {
            Ok((server_id, _)) => self.requests.now(&server_id),
            Err(_) => SystemTime::now(),
        }
    }
}
