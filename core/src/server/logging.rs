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
    fn candidates(&self, input: &str) -> Vec<Address> {
        self.inner.candidates(input)
    }

    async fn info(&self, address: &Address) -> Result<Info, Error> {
        let result = self.inner.info(address).await;

        match &result {
            Ok(info) => tracing::info!("{address} is a server with version {}", info.version),
            Err(error) => tracing::warn!("{address}: {error}"),
        }
        result
    }
}
