use std::sync::Arc;

use crate::{
    Error,
    image::{Finder, Image},
};

/// Says where pictures are, for the UIs. Passes each call on
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreImages"))]
pub struct Images {
    inner: Arc<dyn Finder>,
}

impl Images {
    pub(super) fn new(inner: Arc<dyn Finder>) -> Self {
        Self { inner }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreImages"))]
impl Images {
    /// `width` is how many pixels wide it is drawn. Waits while there is no address yet
    pub async fn url(&self, image: Image, width: u32) -> Result<String, Error> {
        self.inner.url(&image, width).await
    }
}
