use std::{
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};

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
/// Choices are saved in their order. Until one is saved, it is known here, so nobody waits for the save.
#[derive(Clone)]
pub struct TrackMemory {
    store: Arc<dyn TrackChoiceStore>,
    runtime: Runtime,
    /// Makes the stored episodes out of date, since they have other defaults after a choice
    on_change: Arc<dyn Fn() + Send + Sync>,
    /// The newest last
    unsaved: Arc<Mutex<Vec<(ItemId, TrackChoice)>>>,
    /// Held by the choice that is being saved
    saving: Arc<tokio::sync::Mutex<()>>,
}

impl TrackMemory {
    pub fn new(store: Arc<dyn TrackChoiceStore>, runtime: Runtime, on_change: Arc<dyn Fn() + Send + Sync>) -> Self {
        Self { store, runtime, on_change, unsaved: Arc::default(), saving: Arc::default() }
    }

    /// Does nothing for a movie
    pub async fn choose(&self, item: &Item, version: &Version, selection: Selection) -> Result<(), Error> {
        let Some(series_id) = series_of(item) else {
            return Ok(());
        };
        let missing = || Error::NotFound { detail: format!("{} has no {selection:?} in {}", item.id, version.id) };
        let choice = TrackChoice::new(version, selection).ok_or_else(missing)?;

        let unsaved = (series_id.clone(), choice.clone());
        self.unsaved.lock().unwrap().push(unsaved.clone());
        (self.on_change)();

        let _saving = self.saving.lock().await;
        let start = Instant::now();
        let result = self.store.save(series_id, choice).await;
        self.forget(&unsaved);
        if result.is_err() || start.elapsed() >= TIMEOUT {
            // Episodes that were asked for in the meantime are stored with a choice that is gone, or without one that is
            // saved now, since they did not get an answer in time
            (self.on_change)();
        }
        result
    }

    /// None of them for a movie, and when the answer fails or takes too long: an episode plays without them too
    pub async fn choices(&self, item: &Item) -> TrackChoices {
        let Some(series_id) = series_of(item).cloned() else {
            return TrackChoices::default();
        };

        // Before the server is asked: one that is saved after this may be missing from its answer
        let unsaved = self.unsaved(&series_id);
        let store = self.store.clone();
        let get = async move {
            let (saved, remembered) = store.get(&series_id).await?;
            Ok(unsaved.into_iter().fold(saved, TrackChoices::with).only(remembered))
        };
        self.runtime.run_with_timeout(TIMEOUT, get).await.unwrap_or_else(|error| {
            tracing::warn!("{} starts without the choices for its series: {error}", item.id);
            TrackChoices::default()
        })
    }

    fn unsaved(&self, series_id: &ItemId) -> Vec<TrackChoice> {
        let unsaved = self.unsaved.lock().unwrap();
        unsaved.iter().filter(|(id, _)| id == series_id).map(|(_, choice)| choice.clone()).collect()
    }

    /// Only the oldest of two that are the same, since the other still has to be saved
    fn forget(&self, saved: &(ItemId, TrackChoice)) {
        let mut unsaved = self.unsaved.lock().unwrap();
        if let Some(index) = unsaved.iter().position(|one| one == saved) {
            unsaved.remove(index);
        }
    }
}

fn series_of(item: &Item) -> Option<&ItemId> {
    item.series_id.as_ref().filter(|_| item.kind == Kind::Episode)
}
