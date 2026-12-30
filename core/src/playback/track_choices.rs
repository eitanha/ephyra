use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use super::{Selection, TrackDescription};
use crate::{
    Error,
    library::{ItemId, Version},
};

/// Keeps what the user chose for a whole series
#[async_trait]
pub trait TrackChoiceStore: Send + Sync {
    /// What is kept, also when the user's account does not remember it any more
    async fn get(&self, series_id: &ItemId) -> Result<(TrackChoices, Remembered), Error>;
    /// Does nothing when the user's account does not remember them. One at a time: two at once could lose one
    async fn save(&self, series_id: &ItemId, choice: TrackChoice) -> Result<(), Error>;
}

/// Which choices the user's account remembers at all
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Remembered {
    pub audio: bool,
    pub subtitles: bool,
}

/// What every episode of a series starts with. None when the user never chose
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct TrackChoices {
    pub audio: Option<TrackDescription>,
    pub subtitles: Option<SubtitleChoice>,
}

impl TrackChoices {
    pub fn with(self, choice: TrackChoice) -> Self {
        match choice {
            TrackChoice::Audio(audio) => Self { audio: Some(audio), ..self },
            TrackChoice::Subtitles(subtitles) => Self { subtitles: Some(subtitles), ..self },
        }
    }

    pub fn only(self, remembered: Remembered) -> Self {
        Self {
            audio: self.audio.filter(|_| remembered.audio),
            subtitles: self.subtitles.filter(|_| remembered.subtitles),
        }
    }

    /// Makes them the defaults of a file. Where nothing fits, the server's stay
    pub fn apply(&self, version: &mut Version) {
        let audio = version.audio.iter().map(|track| (track.index, track.into()));
        let default = version.default_audio;
        if let Some(index) = self.audio.as_ref().and_then(|choice| choice.find(audio, default)) {
            version.default_audio = Some(index);
        }

        let subtitles = version.subtitles.iter().map(|track| (track.index, track.into()));
        match &self.subtitles {
            None => {}
            Some(SubtitleChoice::Off) => version.default_subtitles = None,
            Some(SubtitleChoice::Track(choice)) => {
                version.default_subtitles =
                    choice.find(subtitles, version.default_subtitles).or(version.default_subtitles);
            }
        }
    }
}

/// One thing that the user chose
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum TrackChoice {
    Audio(TrackDescription),
    Subtitles(SubtitleChoice),
}

impl TrackChoice {
    /// None when the file has no such track
    pub fn new(version: &Version, selection: Selection) -> Option<Self> {
        match selection {
            Selection::Audio(index) => {
                let track = version.audio.iter().find(|track| track.index == index)?;
                Some(Self::Audio(track.into()))
            }
            Selection::Subtitles(None) => Some(Self::Subtitles(SubtitleChoice::Off)),
            Selection::Subtitles(Some(index)) => {
                let track = version.subtitles.iter().find(|track| track.index == index)?;
                Some(Self::Subtitles(SubtitleChoice::Track(track.into())))
            }
        }
    }
}

/// Saved on the server, so another version of the app has to be able to read it
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum SubtitleChoice {
    Off,
    Track(TrackDescription),
}

#[cfg(test)]
mod tests {
    use super::{
        super::track_description::tests::{audio, subtitles},
        *,
    };
    use crate::library::{AudioTrack, SubtitleTrack};

    fn version(audio: Vec<AudioTrack>, subtitles: Vec<SubtitleTrack>) -> Version {
        Version {
            id: "v".into(),
            name: "v".into(),
            container: None,
            size: None,
            bitrate: None,
            video: None,
            audio,
            subtitles,
            default_audio: Some(1),
            default_subtitles: Some(9),
            previews: Vec::new(),
        }
    }

    #[test]
    fn where_nothing_fits_the_servers_defaults_stay() {
        let mut version = version(vec![audio(1, "eng", "aac", None)], vec![subtitles(9, "eng", "ass", None)]);
        let before = version.clone();
        let choices = TrackChoices {
            audio: Some((&audio(2, "nld", "aac", None)).into()),
            subtitles: Some(SubtitleChoice::Track((&subtitles(3, "nld", "ass", None)).into())),
        };

        choices.apply(&mut version);

        assert_eq!(version, before);
    }

    #[test]
    fn a_choice_that_fits_is_the_new_default() {
        let english_and_dutch = vec![subtitles(9, "eng", "ass", None), subtitles(10, "nld", "ass", None)];
        let mut version = version(vec![audio(1, "eng", "aac", None), audio(2, "nld", "aac", None)], english_and_dutch);
        let audio = Some((&audio(5, "nld", "aac", None)).into());

        TrackChoices { audio, subtitles: None }.apply(&mut version);
        assert_eq!((version.default_audio, version.default_subtitles), (Some(2), Some(9)));

        let subtitles = Some(SubtitleChoice::Track((&subtitles(5, "nld", "ass", None)).into()));
        TrackChoices { audio: None, subtitles }.apply(&mut version);
        assert_eq!((version.default_audio, version.default_subtitles), (Some(2), Some(10)));
    }

    #[test]
    fn of_equal_tracks_the_servers_default_stays() {
        let sounds = vec![audio(0, "eng", "aac", None), audio(1, "eng", "aac", None)];
        let texts = vec![subtitles(3, "eng", "ass", None), subtitles(9, "eng", "ass", None)];
        let choices = TrackChoices {
            audio: Some((&sounds[0]).into()),
            subtitles: Some(SubtitleChoice::Track((&texts[0]).into())),
        };
        let mut version = version(sounds, texts);

        choices.apply(&mut version);

        assert_eq!((version.default_audio, version.default_subtitles), (Some(1), Some(9)));
    }

    #[test]
    fn off_holds_for_every_episode() {
        let mut version = version(Vec::new(), vec![subtitles(9, "eng", "ass", None)]);

        TrackChoices { subtitles: Some(SubtitleChoice::Off), audio: None }.apply(&mut version);

        assert_eq!(version.default_subtitles, None);
    }

    #[test]
    fn without_a_choice_nothing_changes() {
        let tracks = || version(vec![audio(1, "eng", "aac", None)], vec![subtitles(9, "eng", "ass", None)]);
        let mut version = tracks();

        TrackChoices::default().apply(&mut version);

        assert_eq!(version, tracks());
    }

    /// What is on the servers of users has to stay readable
    #[test]
    fn the_saved_text_never_changes() {
        let track = SubtitleChoice::Track((&subtitles(3, "eng", "ass", None)).into());
        let saved = r#"{"Track":{"language":"eng","forced":false,"title":null,"codec":"ass","profile":null,"channels":null,"external":false}}"#;

        assert_eq!(serde_json::to_string(&track).unwrap(), saved);
        assert_eq!(serde_json::from_str::<SubtitleChoice>(saved).unwrap(), track);
        let older = r#"{"Track":{"language":"eng","forced":false,"title":null,"codec":"ass"}}"#;
        assert_eq!(serde_json::from_str::<SubtitleChoice>(older).unwrap(), track);
        assert_eq!(serde_json::to_string(&SubtitleChoice::Off).unwrap(), r#""Off""#);
    }
}
