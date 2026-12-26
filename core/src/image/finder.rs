use async_trait::async_trait;

use super::{Image, Previews, Sheet};
use crate::Error;

/// Finds where pictures are now. It works signed out
#[async_trait]
pub trait Finder: Send + Sync {
    /// `width` is how many pixels wide it is drawn. Waits while its server has no address yet
    async fn url(&self, image: &Image, width: u32) -> Result<String, Error>;
}

/// Finds where the sheets of previews are, for one user
#[async_trait]
pub trait SheetFinder: Send + Sync {
    /// The first is 0
    async fn sheet(&self, previews: &Previews, number: u32) -> Result<Sheet, Error>;
}
