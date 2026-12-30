use std::sync::Arc;

use async_trait::async_trait;

use super::ItemId;
use crate::{Error, runtime::Runtime};

/// What a user can say about an item
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Mark {
    Watched(bool),
    Favorite(bool),
}

/// Keeps what the user says about items
#[async_trait]
pub trait MarkStore: Send + Sync {
    async fn save(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error>;
}

/// What the user says about items. The library shows it once the server has it
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreMarks"))]
pub struct Marks {
    pub(crate) store: Arc<dyn MarkStore>,
    pub(crate) runtime: Runtime,
    /// Makes every stored answer out of date, so that open pages ask again
    pub(crate) on_change: Arc<dyn Fn() + Send + Sync>,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreMarks"))]
impl Marks {
    pub async fn set(&self, item_id: ItemId, mark: Mark) -> Result<(), Error> {
        let (store, on_change) = (self.store.clone(), self.on_change.clone());
        let save = async move {
            store.save(&item_id, mark).await?;
            on_change();
            Ok(())
        };
        self.runtime.run_command(save).await
    }
}
