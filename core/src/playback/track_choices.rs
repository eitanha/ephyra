use async_trait::async_trait;
use serde::{Deserialize, Serialize};

use crate::{
    Error,
    library::{AudioTrack, ItemId, SubtitleTrack, Version},
};

/// Words in the title of subtitles that leave out what is said
const SIGNS_WORDS: [&str; 4] = ["sign", "signs", "song", "songs"];

/// Words that say that everything is there, such as in "Full with signs"
const DIALOGUE_WORDS: [&str; 3] = ["full", "dialogue", "dialog"];

/// What the title of a commentary has in it, such as "Commentary", "Kommentar", "Comentario" or "Komentarz"
const COMMENTARY: [&str; 4] = ["comment", "komment", "coment", "koment"];

/// Keeps what the user chose for a whole series
#[async_trait]
pub trait TrackChoiceStore: Send + Sync {
    /// Without choices when the user's account does not remember them
    async fn get(&self, series_id: &ItemId) -> Result<TrackChoices, Error>;
    /// Does nothing when the user's account does not remember them. One at a time: two at once could lose one
    async fn save(&self, series_id: &ItemId, choice: TrackChoice) -> Result<(), Error>;
}

/// What every episode of a series starts with. None when the user never chose
#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct TrackChoices {
    pub audio: Option<TrackDescription>,
    pub subtitles: Option<SubtitleChoice>,
}

impl TrackChoices {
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

/// Saved on the server, so another version of the app has to be able to read it
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum SubtitleChoice {
    Off,
    Track(TrackDescription),
}

/// What finds a track again in another file, where it has another number. Saved on the server, like [`SubtitleChoice`]
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct TrackDescription {
    pub language: Option<String>,
    /// Also for subtitles of signs and songs only. Never for audio
    pub forced: bool,
    pub title: Option<String>,
    pub codec: String,
}

impl TrackDescription {
    /// The number of the track that fits best. Of those that fit equally well, the server's default, or else the first in
    /// the file
    fn find(&self, tracks: impl Iterator<Item = (u32, Self)>, default: Option<u32>) -> Option<u32> {
        tracks
            .filter(|(_, track)| self.is_same_kind(track))
            .min_by_key(|(index, track)| {
                let other_title = track.title != self.title;
                // A choice without a title says little about it, so there the format counts first
                (self.title.is_some() && other_title, track.codec != self.codec, other_title, Some(*index) != default)
            })
            .map(|(index, _)| index)
    }

    /// Otherwise it is never taken in place of this one, however well the rest fits
    fn is_same_kind(&self, other: &Self) -> bool {
        self.language == other.language && self.forced == other.forced && self.is_commentary() == other.is_commentary()
    }

    fn is_commentary(&self) -> bool {
        let title = self.title.as_deref().unwrap_or_default().to_lowercase();
        COMMENTARY.iter().any(|word| title.contains(word))
    }
}

impl From<&AudioTrack> for TrackDescription {
    fn from(track: &AudioTrack) -> Self {
        Self { language: track.language.clone(), forced: false, title: track.title.clone(), codec: track.codec.clone() }
    }
}

impl From<&SubtitleTrack> for TrackDescription {
    fn from(track: &SubtitleTrack) -> Self {
        Self {
            language: track.language.clone(),
            forced: track.forced || track.title.as_deref().is_some_and(is_signs_only),
            title: track.title.clone(),
            codec: track.codec.clone(),
        }
    }
}

/// Files often do not mark such a track as forced, and only its title says it
fn is_signs_only(title: &str) -> bool {
    let title = title.to_lowercase();
    let has_any = |wanted: &[&str]| title.split(|c: char| !c.is_alphanumeric()).any(|word| wanted.contains(&word));
    has_any(&SIGNS_WORDS) && !has_any(&DIALOGUE_WORDS)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn subtitles(index: u32, language: &str, codec: &str, title: Option<&str>) -> SubtitleTrack {
        SubtitleTrack {
            index,
            language: Some(language.into()),
            title: title.map(Into::into),
            codec: codec.into(),
            forced: false,
            external: false,
        }
    }

    fn audio(index: u32, language: &str, codec: &str, title: Option<&str>) -> AudioTrack {
        AudioTrack {
            index,
            language: Some(language.into()),
            title: title.map(Into::into),
            codec: codec.into(),
            profile: None,
            channels: None,
        }
    }

    /// The server's defaults are 1 and 9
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

    fn select_subtitles(choice: &SubtitleTrack, tracks: Vec<SubtitleTrack>) -> Option<u32> {
        let subtitles = Some(SubtitleChoice::Track(choice.into()));
        let mut version = version(Vec::new(), tracks);
        TrackChoices { subtitles, audio: None }.apply(&mut version);
        assert_eq!(version.default_audio, Some(1));
        version.default_subtitles
    }

    #[test]
    fn the_same_format_is_taken_when_an_episode_has_it() {
        let ass = subtitles(2, "eng", "ass", None);

        let both = vec![subtitles(3, "eng", "subrip", None), subtitles(4, "eng", "ass", None)];
        assert_eq!(select_subtitles(&ass, both), Some(4));
        assert_eq!(select_subtitles(&ass, vec![subtitles(3, "eng", "subrip", None)]), Some(3));
    }

    #[test]
    fn signs_never_take_the_place_of_the_dialogue() {
        let ass = subtitles(2, "eng", "ass", None);
        let signs = || subtitles(3, "eng", "ass", Some("Signs & Songs"));

        assert_eq!(select_subtitles(&ass, vec![signs(), subtitles(4, "eng", "subrip", None)]), Some(4));
        assert_eq!(select_subtitles(&ass, vec![signs()]), Some(9));
        assert_eq!(select_subtitles(&signs(), vec![subtitles(4, "eng", "ass", None), signs()]), Some(3));

        let marked = SubtitleTrack { forced: true, ..subtitles(5, "eng", "subrip", None) };
        assert_eq!(select_subtitles(&signs(), vec![marked]), Some(5), "one that the file marks is the same");
    }

    #[test]
    fn a_title_says_whether_only_signs_are_in_it() {
        for title in ["Signs & Songs", "SIGNS", "English (Songs/Signs)", "Sign"] {
            assert!(is_signs_only(title), "{title}");
        }
        for title in ["Full", "Dialogue + Signs", "Full Subtitles [Signs, Songs]", "Designs", "Songbird", ""] {
            assert!(!is_signs_only(title), "{title}");
        }
    }

    #[test]
    fn without_the_language_the_servers_default_stays() {
        let choice = subtitles(2, "eng", "ass", None);

        assert_eq!(select_subtitles(&choice, vec![subtitles(3, "nld", "ass", None)]), Some(9));
        assert_eq!(select_subtitles(&choice, vec![]), Some(9));
    }

    #[test]
    fn a_title_counts_before_the_format_but_rules_nothing_out() {
        let choice = subtitles(2, "eng", "ass", Some("SDH"));
        let plain = || subtitles(3, "eng", "ass", None);

        assert_eq!(select_subtitles(&choice, vec![plain(), subtitles(4, "eng", "subrip", Some("SDH"))]), Some(4));
        assert_eq!(select_subtitles(&choice, vec![plain()]), Some(3));
    }

    #[test]
    fn a_choice_without_a_title_skips_it() {
        let choice = subtitles(2, "eng", "ass", None);
        let tracks = vec![subtitles(3, "eng", "subrip", None), subtitles(4, "eng", "ass", Some("SDH"))];

        assert_eq!(select_subtitles(&choice, tracks), Some(4));
    }

    #[test]
    fn of_equal_tracks_the_first_is_taken() {
        let choice = subtitles(2, "eng", "ass", None);
        let tracks = vec![subtitles(5, "eng", "ass", Some("A")), subtitles(6, "eng", "ass", Some("B"))];

        assert_eq!(select_subtitles(&choice, tracks), Some(5));
    }

    #[test]
    fn a_choice_without_a_title_finds_itself_beside_one_with_a_title() {
        let choice = subtitles(4, "eng", "subrip", None);
        let tracks = vec![subtitles(3, "eng", "subrip", Some("SDH")), choice.clone()];

        assert_eq!(select_subtitles(&choice, tracks), Some(4));
    }

    #[test]
    fn of_equal_tracks_the_servers_default_comes_first() {
        let choice = subtitles(9, "eng", "subrip", None);
        let tracks = vec![subtitles(3, "eng", "subrip", None), choice.clone()];

        assert_eq!(select_subtitles(&choice, tracks), Some(9));
    }

    #[test]
    fn a_commentary_never_takes_the_place_of_the_film() {
        let select = |choice: &AudioTrack, tracks| {
            let mut version = version(tracks, Vec::new());
            TrackChoices { audio: Some(choice.into()), subtitles: None }.apply(&mut version);
            version.default_audio
        };
        let film = |index| audio(index, "eng", "dts", None);
        let commentary = |index| audio(index, "eng", "aac", Some("Director's Commentary"));

        assert_eq!(select(&audio(2, "eng", "aac", None), vec![film(5), commentary(6)]), Some(5));
        assert_eq!(select(&commentary(2), vec![film(5), commentary(6)]), Some(6));
        assert_eq!(select(&commentary(2), vec![film(5)]), Some(1), "the server's default");

        let german = audio(6, "eng", "aac", Some("Audiokommentar"));
        assert_eq!(select(&audio(2, "eng", "aac", None), vec![film(5), german]), Some(5));
    }

    #[test]
    fn off_holds_for_every_episode() {
        let mut version = version(Vec::new(), vec![subtitles(9, "eng", "ass", None)]);

        TrackChoices { subtitles: Some(SubtitleChoice::Off), audio: None }.apply(&mut version);

        assert_eq!(version.default_subtitles, None);
    }

    #[test]
    fn audio_follows_the_same_steps() {
        let choose = |choice: &AudioTrack, tracks| {
            let mut version = version(tracks, Vec::new());
            TrackChoices { audio: Some(choice.into()), subtitles: None }.apply(&mut version);
            assert_eq!(version.default_subtitles, Some(9));
            version.default_audio
        };
        let choice = audio(7, "jpn", "flac", Some("Songs of the sea"));
        let english = || audio(1, "eng", "flac", None);

        let tracks = vec![english(), audio(2, "jpn", "flac", None), audio(3, "jpn", "aac", Some("Songs of the sea"))];
        assert_eq!(choose(&choice, tracks), Some(3));
        assert_eq!(choose(&choice, vec![english(), audio(2, "jpn", "aac", None)]), Some(2));
        assert_eq!(choose(&choice, vec![english()]), Some(1));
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
        let saved = r#"{"Track":{"language":"eng","forced":false,"title":null,"codec":"ass"}}"#;

        assert_eq!(serde_json::to_string(&track).unwrap(), saved);
        assert_eq!(serde_json::from_str::<SubtitleChoice>(saved).unwrap(), track);
        assert_eq!(serde_json::to_string(&SubtitleChoice::Off).unwrap(), r#""Off""#);
    }
}
