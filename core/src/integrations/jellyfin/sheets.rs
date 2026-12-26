use std::sync::Arc;

use async_trait::async_trait;

use super::api::{self, links};
use crate::{
    Error,
    account::Credentials,
    image::{Sheet, Sheets},
    media::Previews,
    server::Addresses,
};

/// Says where a server has the sheets. The platform downloads them
pub struct ServerSheets {
    pub api: api::Client,
    pub credentials: Arc<dyn Credentials>,
    pub addresses: Arc<dyn Addresses>,
}

#[async_trait]
impl Sheets for ServerSheets {
    async fn sheet(&self, previews: &Previews, number: u32) -> Result<Sheet, Error> {
        let (_, token) = self.credentials.get().await?;
        let address = self.addresses.current(&previews.server).await?;
        let url = links::trickplay(address.url(), &previews.of, previews.width, number);

        Ok(Sheet { url: url.into(), headers: self.api.headers(&token) })
    }
}
