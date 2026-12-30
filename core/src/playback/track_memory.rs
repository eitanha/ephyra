use std::{
    sync::Arc,
    time::{Duration, Instant},
};

use tokio::sync::RwLock;

use super::{Selection, TrackChoice, TrackChoiceStore, TrackChoices};
use crate::{
    Error,
    library::{Item, ItemId, Kind, Version},
    runtime::Runtime,
};

/// How long an episode waits for the choices. A slow answer about them must not keep it from playing
const TIMEOUT: Duration = Duration::from_secs(3);

/// Remembers the tracks that the user chose in an episode, for its whole series.
///
/// Choices are saved in their order, and whoever asks for them waits for one that is still being saved.
#[derive(Clone)]
pub struct TrackMemory {
    store: Arc<dyn TrackChoiceStore>,
    runtime: Runtime,
    /// Makes the stored episodes out of date, since they have other defaults after a choice
    on_change: Arc<dyn Fn() + Send + Sync>,
    saving: Arc<RwLock<()>>,
}

impl TrackMemory {
    pub fn new(store: Arc<dyn TrackChoiceStore>, runtime: Runtime, on_change: Arc<dyn Fn() + Send + Sync>) -> Self {
        Self { store, runtime, on_change, saving: Arc::default() }
    }

    /// Does nothing for a movie
    pub async fn choose(&self, item: &Item, version: &Version, selection: Selection) -> Result<(), Error> {
        let Some(series_id) = series_of(item) else {
            return Ok(());
        };
        let missing = || Error::NotFound { detail: format!("{} has no {selection:?} in {}", item.id, version.id) };
        let choice = TrackChoice::new(version, selection).ok_or_else(missing)?;

        let _saving = self.saving.write().await;
        let start = Instant::now();
        // Before the save, so that no episode starts from a stored answer in the meantime. It asks again, and then waits
        (self.on_change)();
        let result = self.store.save(series_id, choice).await;
        if start.elapsed() >= TIMEOUT {
            // Some may have stopped waiting, and are stored without the choice
            (self.on_change)();
        }
        result
    }

    /// None of them for a movie, and when the answer fails or takes too long: an episode plays without them too
    pub async fn choices(&self, item: &Item) -> TrackChoices {
        let Some(series_id) = series_of(item).cloned() else {
            return TrackChoices::default();
        };

        let (store, saving) = (self.store.clone(), self.saving.clone());
        let get = async move {
            let _saved = saving.read().await;
            store.get(&series_id).await
        };
        self.runtime.run_with_timeout(TIMEOUT, get).await.unwrap_or_else(|error| {
            tracing::warn!("{} starts without the choices for its series: {error}", item.id);
            TrackChoices::default()
        })
    }
}

fn series_of(item: &Item) -> Option<&ItemId> {
    item.series_id.as_ref().filter(|_| item.kind == Kind::Episode)
}
