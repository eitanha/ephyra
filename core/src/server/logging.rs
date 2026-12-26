use std::sync::Arc;

use async_trait::async_trait;

use super::{Address, Finder, Info};
use crate::Error;

/// Logs what every address answered
pub(crate) struct WithLogging {
    inner: Arc<dyn Finder>,
}

impl WithLogging {
    pub fn new(inner: Arc<dyn Finder>) -> Self {
        Self { inner }
    }
}

#[async_trait]
impl Finder for WithLogging {
    fn meant_by(&self, typed: &str) -> Vec<Address> {
        self.inner.meant_by(typed)
    }

    async fn info(&self, address: &Address) -> Result<Info, Error> {
        let answer = self.inner.info(address).await;

        match &answer {
            Ok(info) => tracing::info!("{address} is a server with version {}", info.version),
            Err(error) => tracing::warn!("{address}: {error}"),
        }
        answer
    }
}
