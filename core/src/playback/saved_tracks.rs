use std::{
    sync::{Arc, Mutex},
    time::{Duration, Instant},
};

use super::{Selection, TrackChoiceStore, TrackChoices};
use crate::{
    Error,
    library::{Item, ItemId, Kind, Version},
    runtime::Runtime,
};

/// How long an episode waits for the choices. A slow answer about them must not keep it from playing
const TIMEOUT: Duration = Duration::from_secs(3);

/// The tracks that the user chose in an episode, for its whole series.
///
/// Choices are saved in their order. Until one is saved, it is known here, so nobody waits for the save.
#[cfg_attr(feature = "uniffi", derive(uniffi::Object), uniffi(name = "CoreSavedTracks"))]
pub struct SavedTracks {
    store: Arc<dyn TrackChoiceStore>,
    runtime: Runtime,
    /// Makes the stored episodes out of date, since they have other defaults after a choice
    on_change: Arc<dyn Fn() + Send + Sync>,
    /// The newest last
    unsaved: Mutex<Vec<(ItemId, TrackChoices)>>,
    /// Held by the choice that is being saved
    saving: tokio::sync::Mutex<()>,
}

#[cfg_attr(feature = "uniffi", uniffi::export(name = "CoreSavedTracks"))]
impl SavedTracks {
    /// The user chose this track in a menu. In an episode, the others of its series then start with it too
    pub async fn choose(self: Arc<Self>, item: Item, version: Version, selection: Selection) -> Result<(), Error> {
        let runtime = self.runtime.clone();
        // It keeps all of `self`, since what is not saved yet and the order of the saves are shared with later choices
        runtime.run_command(async move { self.save(&item, &version, selection).await }).await
    }
}

impl SavedTracks {
    pub(crate) fn new(
        store: Arc<dyn TrackChoiceStore>,
        runtime: Runtime,
        on_change: Arc<dyn Fn() + Send + Sync>,
    ) -> Self {
        Self { store, runtime, on_change, unsaved: Mutex::default(), saving: tokio::sync::Mutex::default() }
    }

    /// Does nothing for a movie
    async fn save(&self, item: &Item, version: &Version, selection: Selection) -> Result<(), Error> {
        let Some(series_id) = series_of(item) else {
            return Ok(());
        };
        let missing = || Error::NotFound { detail: format!("{} has no {selection:?} in {}", item.id, version.id) };
        let choice = TrackChoices::new(version, selection).ok_or_else(missing)?;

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
    pub(super) async fn choices(&self, item: &Item) -> TrackChoices {
        let Some(series_id) = series_of(item).cloned() else {
            return TrackChoices::default();
        };

        // Before the server is asked: one that is saved after this may be missing from its answer
        let unsaved = self.unsaved(&series_id);
        let store = self.store.clone();
        let get = async move {
            let (saved, remembered) = store.get(&series_id).await?;
            Ok(unsaved.or(saved).only(remembered))
        };
        self.runtime.run_with_timeout(TIMEOUT, get).await.unwrap_or_else(|error| {
            tracing::warn!("{} starts without the choices for its series: {error}", item.id);
            TrackChoices::default()
        })
    }

    fn unsaved(&self, series_id: &ItemId) -> TrackChoices {
        let unsaved = self.unsaved.lock().unwrap();
        let choices = unsaved.iter().filter(|(id, _)| id == series_id).map(|(_, choice)| choice.clone());
        choices.fold(TrackChoices::default(), |older, newer| newer.or(older))
    }

    /// Only the oldest of two that are the same, since the other still has to be saved
    fn forget(&self, saved: &(ItemId, TrackChoices)) {
        let mut unsaved = self.unsaved.lock().unwrap();
        if let Some(index) = unsaved.iter().position(|one| one == saved) {
            unsaved.remove(index);
        }
    }
}

fn series_of(item: &Item) -> Option<&ItemId> {
    item.series_id.as_ref().filter(|_| item.kind == Kind::Episode)
}
