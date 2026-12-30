use std::sync::Arc;

use async_trait::async_trait;

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{Requests, api},
    library::{self, ItemId, Mark},
};

/// The marks of one user, on the server
pub struct Marks {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl library::Marks for Marks {
    async fn set(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        let request = match mark {
            Mark::Watched(on) => api::items::set_played(&item_id.0, on),
            Mark::Favorite(on) => api::items::set_favorite(&item_id.0, on),
        };
        let (server_id, token) = self.credentials.get().await?;
        self.requests.send(&server_id, Some(&token), request).await
    }
}
