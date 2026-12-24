use std::sync::Arc;

use async_trait::async_trait;

use super::Identity;
use crate::{
    Error,
    account::Credentials,
    image::{Sheet, Sheets},
    media::Previews,
    server::Addresses,
};

/// Says where a server has the sheets. The platform downloads them
pub struct ServerSheets {
    pub credentials: Arc<dyn Credentials>,
    pub addresses: Arc<dyn Addresses>,
    pub identity: Identity,
}

#[async_trait]
impl Sheets for ServerSheets {
    async fn sheet(&self, previews: &Previews, number: u32) -> Result<Sheet, Error> {
        let (_, token) = self.credentials.get().await?;
        let address = self.addresses.current(&previews.server).await?;
        let path = format!("/Videos/{}/Trickplay/{}/{number}.jpg", previews.of, previews.width);

        Ok(Sheet { url: address.join(&path).into(), headers: self.identity.headers(&token) })
    }
}
