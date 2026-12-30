use std::sync::Arc;

use crate::{
    Error,
    library::{Item, Version},
    playback::{self, Selection},
    runtime::Runtime,
};

/// The tracks that a session's user chose, for the UIs. The library already gives each episode the tracks in it
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreSavedTracks"))]
pub struct SavedTracks {
    inner: Arc<playback::SavedTracks>,
    runtime: Runtime,
}

impl SavedTracks {
    pub(super) fn new(inner: Arc<playback::SavedTracks>, runtime: Runtime) -> Self {
        Self { inner, runtime }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreSavedTracks"))]
impl SavedTracks {
    /// The user chose this track in a menu. In an episode, the others of its series then start with it too
    pub async fn choose(&self, item: Item, version: Version, selection: Selection) -> Result<(), Error> {
        let tracks = self.inner.clone();
        self.runtime.run_command(async move { tracks.choose(&item, &version, selection).await }).await
    }
}
