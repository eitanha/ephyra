use std::sync::Arc;

use async_trait::async_trait;
use serde::{Serialize, de::DeserializeOwned};

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{
        Requests,
        api::{DisplayPreferences, display_preferences, users},
    },
    library::ItemId,
    playback::{self, Remembered, TrackChoices},
};

/// The name that the choices are saved under. Another one would lose those that users already have
const APP: &str = "Ephyra";

const AUDIO: &str = "audio";
const SUBTITLES: &str = "subtitles";

/// Keeps the choices in the user's account, so that all their devices know them
pub struct TrackChoiceStore {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

impl TrackChoiceStore {
    /// What is saved for the series, and what the account remembers
    async fn load(&self, series_id: &ItemId) -> Result<(DisplayPreferences, Remembered), Error> {
        let user = self.requests.send_as(&*self.credentials, users::me());
        let preferences = self.requests.send_as(&*self.credentials, display_preferences::get(&series_id.0, APP));
        let (user, preferences) = tokio::try_join!(user, preferences)?;

        let settings = user.configuration;
        let remembered =
            Remembered { audio: settings.remember_audio_selections, subtitles: settings.remember_subtitle_selections };
        Ok((preferences, remembered))
    }
}

#[async_trait]
impl playback::TrackChoiceStore for TrackChoiceStore {
    async fn get(&self, series_id: &ItemId) -> Result<(TrackChoices, Remembered), Error> {
        let (preferences, remembered) = self.load(series_id).await?;
        let choices = TrackChoices { audio: read(&preferences, AUDIO), subtitles: read(&preferences, SUBTITLES) };
        Ok((choices, remembered))
    }

    /// Sends everything back, since a save replaces it
    async fn save(&self, series_id: &ItemId, choices: TrackChoices) -> Result<(), Error> {
        let (mut preferences, remembered) = self.load(series_id).await?;
        let choices = choices.only(remembered);
        if choices == TrackChoices::default() {
            return Ok(());
        }

        write(&mut preferences, AUDIO, choices.audio.as_ref())?;
        write(&mut preferences, SUBTITLES, choices.subtitles.as_ref())?;
        let request = display_preferences::save(&series_id.0, APP, &preferences);
        self.requests.send_as(&*self.credentials, request).await
    }
}

/// One that cannot be read counts as none, and the next choice replaces it
fn read<T: DeserializeOwned>(preferences: &DisplayPreferences, name: &str) -> Option<T> {
    let text = preferences.custom_prefs.get(name)?.as_deref()?;
    serde_json::from_str(text).inspect_err(|error| tracing::warn!("cannot read the saved {name}: {error}")).ok()
}

/// One that was not chosen now stays as it is saved
fn write(preferences: &mut DisplayPreferences, name: &str, choice: Option<&impl Serialize>) -> Result<(), Error> {
    if let Some(choice) = choice {
        let text = serde_json::to_string(choice).map_err(Error::internal)?;
        preferences.custom_prefs.insert(name.into(), Some(text));
    }
    Ok(())
}
