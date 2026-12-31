use std::sync::Arc;

use async_trait::async_trait;

use crate::{
    Error,
    integrations::jellyfin::{AccountRequests, api},
    library::{self, ItemId, Mark},
    playback::Clock,
};

/// Keeps the marks in the user's account
pub struct MarkStore {
    pub account: Arc<AccountRequests>,
    pub clock: Arc<dyn Clock>,
}

#[async_trait]
impl library::MarkStore for MarkStore {
    async fn save(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        let request = match mark {
            Mark::Watched(on) => api::items::set_played(&item_id.0, on, self.clock.now().await),
            Mark::Favorite(on) => api::items::set_favorite(&item_id.0, on),
        };
        self.account.send(request).await
    }
}
