use std::sync::Arc;

use tokio::sync::RwLock;

use super::{Selection, SubtitleChoice, TrackChoice, TrackChoiceStore};
use crate::{
    Error,
    library::{Cached, Details, ItemId, Kind, Source, Version},
};

/// Remembers a track that the user chose in an episode, for the whole series
#[derive(Clone)]
pub struct ChooseTrack {
    pub library: Arc<dyn Cached>,
    /// For what is not stored. It must not wait for `saving`, as [`WithTrackChoices`](super::WithTrackChoices) does
    pub source: Arc<dyn Source>,
    pub choices: Arc<dyn TrackChoiceStore>,
    /// Held from the moment the user chose, so that choices are saved in their order
    pub saving: Arc<RwLock<()>>,
    /// Called once it is saved, since the episodes then have other defaults
    pub on_change: Arc<dyn Fn() + Send + Sync>,
}

impl ChooseTrack {
    /// Does nothing for a movie
    pub async fn run(&self, item_id: &ItemId, version_id: &str, selection: Selection) -> Result<(), Error> {
        let _saving = self.saving.write().await;
        let details = self.details(item_id).await?;
        let Some(series_id) = details.item.series_id.filter(|_| details.item.kind == Kind::Episode) else {
            return Ok(());
        };

        let version = details.versions.iter().find(|version| version.id == version_id);
        let choice = version.and_then(|version| describe(version, selection));
        let missing = || Error::NotFound { detail: format!("{item_id} has no {selection:?} in {version_id}") };

        self.choices.save(&series_id, choice.ok_or_else(missing)?).await?;
        (self.on_change)();
        Ok(())
    }

    /// The menu was made from the stored ones, and only their tracks are needed
    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        match self.library.cached_details(item_id).await {
            Some(details) => Ok(details),
            None => self.source.details(item_id).await,
        }
    }
}

/// None when the file has no such track
fn describe(version: &Version, selection: Selection) -> Option<TrackChoice> {
    match selection {
        Selection::Audio(index) => {
            let track = version.audio.iter().find(|track| track.index == index)?;
            Some(TrackChoice::Audio(track.into()))
        }
        Selection::Subtitles(None) => Some(TrackChoice::Subtitles(SubtitleChoice::Off)),
        Selection::Subtitles(Some(index)) => {
            let track = version.subtitles.iter().find(|track| track.index == index)?;
            Some(TrackChoice::Subtitles(SubtitleChoice::Track(track.into())))
        }
    }
}
