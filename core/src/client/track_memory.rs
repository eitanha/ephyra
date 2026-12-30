use crate::{
    Error,
    library::{Item, Version},
    playback::{self, Selection},
    runtime::Runtime,
};

/// A session's memory of chosen tracks, for the UIs. The library already gives each episode the tracks in it
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreTrackMemory"))]
pub struct TrackMemory {
    inner: playback::TrackMemory,
    runtime: Runtime,
}

impl TrackMemory {
    pub(super) fn new(inner: playback::TrackMemory, runtime: Runtime) -> Self {
        Self { inner, runtime }
    }
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreTrackMemory"))]
impl TrackMemory {
    /// The user chose this track in a menu. In an episode, the others of its series then start with it too
    pub async fn choose(&self, item: Item, version: Version, selection: Selection) -> Result<(), Error> {
        let memory = self.inner.clone();
        self.runtime.run_command(async move { memory.choose(&item, &version, selection).await }).await
    }
}
