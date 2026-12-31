use std::{sync::Arc, time::SystemTime};

use async_trait::async_trait;

use crate::{account::Credentials, integrations::jellyfin::Clocks, playback};

/// The clock of the server that an account is on. That of this device until the server has said what time it is
pub struct Clock {
    pub clocks: Arc<Clocks>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl playback::Clock for Clock {
    async fn now(&self) -> SystemTime {
        match self.credentials.get().await {
            Ok((server_id, _)) => self.clocks.get(&server_id, SystemTime::now()),
            Err(_) => SystemTime::now(),
        }
    }
}
