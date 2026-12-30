use async_trait::async_trait;

use super::ItemId;
use crate::Error;

/// What a user can say about an item
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[cfg_attr(feature = "uniffi", derive(uniffi::Enum))]
pub enum Mark {
    Watched(bool),
    Favorite(bool),
}

/// What the user says about items
#[async_trait]
pub trait Marks: Send + Sync {
    async fn set(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error>;
}
