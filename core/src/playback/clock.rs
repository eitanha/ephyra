use std::time::SystemTime;

use async_trait::async_trait;

/// Tells the time of day by the clock of the server, which is also the one that dates what was played
#[async_trait]
pub trait Clock: Send + Sync {
    async fn now(&self) -> SystemTime;
}
