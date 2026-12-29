use std::sync::Arc;

use async_trait::async_trait;
use serde::{Serialize, de::DeserializeOwned};
use tokio::sync::Mutex;

use crate::{
    Error,
    account::Credentials,
    integrations::jellyfin::{
        Requests,
        api::{self, DisplayPreferences, UserConfiguration, display_preferences, users},
    },
    library::ItemId,
    playback::{self, TrackChoice, TrackChoices},
};

/// The name that the choices are saved under. Another one would lose those that users already have
const APP: &str = "Ephyra";

const AUDIO: &str = "audio";
const SUBTITLES: &str = "subtitles";

/// Keeps the choices in the user's account, so that all their devices know them
pub struct TrackChoiceStore {
    requests: Arc<Requests>,
    credentials: Arc<dyn Credentials>,
    /// Guards no data, only the order: a save sends everything back, so two at once could lose one
    saving: Mutex<()>,
}

impl TrackChoiceStore {
    pub fn new(requests: Arc<Requests>, credentials: Arc<dyn Credentials>) -> Self {
        Self { requests, credentials, saving: Mutex::new(()) }
    }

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
    async fn get(&self, series_id: &ItemId) -> Result<TrackChoices, Error> {
        let (remembers, preferences) = self.load(series_id).await?;
        Ok(TrackChoices {
            audio: remembers.remember_audio_selections.then(|| read(&preferences, AUDIO)).flatten(),
            subtitles: remembers.remember_subtitle_selections.then(|| read(&preferences, SUBTITLES)).flatten(),
        })
    }

    async fn save(&self, series_id: &ItemId, choice: TrackChoice) -> Result<(), Error> {
        let _order = self.saving.lock().await;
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
