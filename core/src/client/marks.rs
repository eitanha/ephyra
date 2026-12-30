use std::sync::Arc;

use crate::{
    Error,
    library::{self, ItemId, Mark},
    runtime::Runtime,
};

/// What a session's user says about items, for the UIs
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreMarks"))]
pub struct Marks {
    inner: Arc<dyn library::Marks>,
    runtime: Runtime,
}

impl Marks {
    pub(super) fn new(inner: Arc<dyn library::Marks>, runtime: Runtime) -> Self {
        Self { inner, runtime }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreMarks"))]
impl Marks {
    pub async fn set(&self, item_id: ItemId, mark: Mark) -> Result<(), Error> {
        let marks = self.inner.clone();
        self.runtime.run_command(async move { marks.set(&item_id, mark).await }).await
    }
}
