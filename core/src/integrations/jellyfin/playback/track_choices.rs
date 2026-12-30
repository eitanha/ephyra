use std::sync::Arc;

use async_trait::async_trait;
use serde::{Serialize, de::DeserializeOwned};

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{
        Requests,
        api::{self, DisplayPreferences, UserConfiguration, display_preferences, users},
    },
    library::ItemId,
    playback::{self, Remembered, TrackChoice, TrackChoices},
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
    async fn send<T: Send + 'static>(&self, request: api::Request<T>) -> Result<T, Error> {
        let (server_id, token) = self.credentials.get().await?;
        self.requests.send(&server_id, Some(&token), request).await
    }

    /// What the account remembers, and what is saved for the series
    async fn load(&self, series_id: &ItemId) -> Result<(UserConfiguration, DisplayPreferences), Error> {
        let user = self.send(users::me());
        let preferences = self.send(display_preferences::get(&series_id.0, APP));
        let (user, preferences) = tokio::try_join!(user, preferences)?;
        Ok((user.configuration, preferences))
    }
}

#[async_trait]
impl playback::TrackChoiceStore for TrackChoiceStore {
    async fn get(&self, series_id: &ItemId) -> Result<(TrackChoices, Remembered), Error> {
        let (user, preferences) = self.load(series_id).await?;
        let choices = TrackChoices { audio: read(&preferences, AUDIO), subtitles: read(&preferences, SUBTITLES) };
        let remembered =
            Remembered { audio: user.remember_audio_selections, subtitles: user.remember_subtitle_selections };
        Ok((choices, remembered))
    }

    /// Sends everything back, since a save replaces it
    async fn save(&self, series_id: &ItemId, choice: TrackChoice) -> Result<(), Error> {
        let (remembers, mut preferences) = self.load(series_id).await?;

        let (is_remembered, name, value) = match &choice {
            TrackChoice::Audio(track) => (remembers.remember_audio_selections, AUDIO, to_text(track)?),
            TrackChoice::Subtitles(subtitles) => {
                (remembers.remember_subtitle_selections, SUBTITLES, to_text(subtitles)?)
            }
        };
        if !is_remembered {
            return Ok(());
        }

        preferences.custom_prefs.insert(name.into(), Some(value));
        self.send(display_preferences::save(&series_id.0, APP, &preferences)).await
    }
}

/// One that cannot be read counts as none, and the next choice replaces it
fn read<T: DeserializeOwned>(preferences: &DisplayPreferences, name: &str) -> Option<T> {
    let text = preferences.custom_prefs.get(name)?.as_deref()?;
    serde_json::from_str(text).inspect_err(|error| tracing::warn!("cannot read the saved {name}: {error}")).ok()
}

fn to_text(value: &impl Serialize) -> Result<String, Error> {
    serde_json::to_string(value).map_err(Error::internal)
}
