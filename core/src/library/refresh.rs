use std::sync::Arc;

use async_trait::async_trait;

use super::{ItemId, Mark, Marks};
use crate::Error;

/// Says when a mark has changed what the server knows, so that open pages ask again
pub struct WithRefresh {
    pub marks: Arc<dyn Marks>,
    pub on_change: Arc<dyn Fn() + Send + Sync>,
}

#[async_trait]
impl Marks for WithRefresh {
    async fn set(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.marks.set(item_id, mark).await?;
        (self.on_change)();
        Ok(())
    }
}
