use serde::{Deserialize, Serialize};

use crate::library::{AudioTrack, SubtitleTrack};

/// Words in the title of subtitles that leave out most of what is said
const PARTIAL_WORDS: [&str; 5] = ["sign", "signs", "song", "songs", "forced"];

/// Words that say that everything is there, such as in "Full with signs" or "Non-forced"
const DIALOGUE_WORDS: [&str; 4] = ["full", "dialogue", "dialog", "non"];

/// What the title of a commentary has in it, such as "Commentary", "Kommentar", "Comentario" or "Komentarz"
const COMMENTARY: [&str; 4] = ["comment", "komment", "coment", "koment"];

/// What finds a track again in another file, where it has another number. Saved on the server, so another version of the
/// app has to be able to read it
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct TrackDescription {
    pub language: Option<String>,
    /// Also when only the title says so, or that it is for signs and songs. Never for audio
    pub forced: bool,
    pub title: Option<String>,
    pub codec: String,
    /// Only for audio, like the channels. It tells DTS-HD from DTS, which have the same codec
    pub profile: Option<String>,
    pub channels: Option<u32>,
    /// Only for subtitles
    #[serde(default)]
    pub external: bool,
}

impl TrackDescription {
    /// The number of the track that fits best. Of those that fit equally well, the server's default, or else the first in
    /// the file
    pub(super) fn find(&self, tracks: impl Iterator<Item = (u32, Self)>, default: Option<u32>) -> Option<u32> {
        tracks
            .filter(|(_, track)| self.is_same_kind(track))
            .min_by_key(|(index, track)| {
                let other_title = track.title != self.title;
                // A choice without a title says little about it, so there the format counts first
                (
                    self.title.is_some() && other_title,
                    track.codec != self.codec,
                    other_title,
                    track.profile != self.profile,
                    track.channels != self.channels,
                    track.external != self.external,
                    Some(*index) != default,
                )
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
        Self {
            language: track.language.clone(),
            forced: false,
            title: track.title.clone(),
            codec: track.codec.clone(),
            profile: track.profile.clone(),
            channels: track.channels,
            external: false,
        }
    }
}

impl From<&SubtitleTrack> for TrackDescription {
    fn from(track: &SubtitleTrack) -> Self {
        Self {
            language: track.language.clone(),
            forced: track.forced || track.title.as_deref().is_some_and(is_partial),
            title: track.title.clone(),
            codec: track.codec.clone(),
            profile: None,
            channels: None,
            external: track.external,
        }
    }
}

/// Files often do not mark such a track as forced, and only its title says it
fn is_partial(title: &str) -> bool {
    let title = title.to_lowercase();
    let has_any = |wanted: &[&str]| title.split(|c: char| !c.is_alphanumeric()).any(|word| wanted.contains(&word));
    has_any(&PARTIAL_WORDS) && !has_any(&DIALOGUE_WORDS)
}

#[cfg(test)]
pub(super) mod tests {
    use super::*;

    pub fn subtitles(index: u32, language: &str, codec: &str, title: Option<&str>) -> SubtitleTrack {
        SubtitleTrack {
            index,
            language: Some(language.into()),
            title: title.map(Into::into),
            codec: codec.into(),
            forced: false,
            external: false,
        }
    }

    pub fn audio(index: u32, language: &str, codec: &str, title: Option<&str>) -> AudioTrack {
        AudioTrack {
            index,
            language: Some(language.into()),
            title: title.map(Into::into),
            codec: codec.into(),
            profile: None,
            channels: None,
        }
    }

    /// The server's default is 9
    fn select_subtitles(choice: &SubtitleTrack, tracks: Vec<SubtitleTrack>) -> Option<u32> {
        let tracks = tracks.iter().map(|track| (track.index, track.into()));
        TrackDescription::from(choice).find(tracks, Some(9))
    }

    /// The server's default is 1
    fn select_audio(choice: &AudioTrack, tracks: Vec<AudioTrack>) -> Option<u32> {
        let tracks = tracks.iter().map(|track| (track.index, track.into()));
        TrackDescription::from(choice).find(tracks, Some(1))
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
        assert_eq!(select_subtitles(&ass, vec![signs()]), None);
        assert_eq!(select_subtitles(&signs(), vec![subtitles(4, "eng", "ass", None), signs()]), Some(3));

        let marked = SubtitleTrack { forced: true, ..subtitles(5, "eng", "subrip", None) };
        assert_eq!(select_subtitles(&signs(), vec![marked]), Some(5), "one that the file marks is the same");
    }

    #[test]
    fn a_title_says_whether_the_dialogue_is_missing() {
        for title in ["Signs & Songs", "SIGNS", "English (Songs/Signs)", "Sign", "Forced", "English [Forced]"] {
            assert!(is_partial(title), "{title}");
        }
        for title in
            ["Full", "Dialogue + Signs", "Full Subtitles [Signs, Songs]", "Designs", "Songbird", "Non-forced", ""]
        {
            assert!(!is_partial(title), "{title}");
        }
    }

    #[test]
    fn in_another_language_nothing_fits() {
        let choice = subtitles(2, "eng", "ass", None);

        assert_eq!(select_subtitles(&choice, vec![subtitles(3, "nld", "ass", None)]), None);
        assert_eq!(select_subtitles(&choice, vec![]), None);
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
    fn what_the_menu_shows_tells_equal_tracks_apart() {
        let find = |choice: TrackDescription, tracks: Vec<TrackDescription>| choice.find((1..).zip(tracks), Some(1));
        let sound = |profile: Option<&str>, channels| {
            let track = AudioTrack { channels: Some(channels), ..audio(1, "eng", "dts", None) };
            TrackDescription::from(&AudioTrack { profile: profile.map(Into::into), ..track })
        };
        let text =
            |external| TrackDescription::from(&SubtitleTrack { external, ..subtitles(1, "eng", "subrip", None) });

        assert_eq!(find(sound(None, 2), vec![sound(None, 6), sound(None, 2)]), Some(2));
        assert_eq!(find(sound(None, 2), vec![sound(None, 6)]), Some(1), "it rules nothing out");
        let hd = || sound(Some("DTS-HD MA"), 6);
        assert_eq!(find(hd(), vec![sound(Some("DTS"), 6), hd()]), Some(2));
        assert_eq!(find(text(true), vec![text(false), text(true)]), Some(2));
    }

    #[test]
    fn a_commentary_never_takes_the_place_of_the_film() {
        let film = |index| audio(index, "eng", "dts", None);
        let commentary = |index| audio(index, "eng", "aac", Some("Director's Commentary"));

        assert_eq!(select_audio(&audio(2, "eng", "aac", None), vec![film(5), commentary(6)]), Some(5));
        assert_eq!(select_audio(&commentary(2), vec![film(5), commentary(6)]), Some(6));
        assert_eq!(select_audio(&commentary(2), vec![film(5)]), None);

        let german = audio(6, "eng", "aac", Some("Audiokommentar"));
        assert_eq!(select_audio(&audio(2, "eng", "aac", None), vec![film(5), german]), Some(5));
    }

    #[test]
    fn audio_follows_the_same_steps() {
        let choice = audio(7, "jpn", "flac", Some("Songs of the sea"));
        let english = || audio(1, "eng", "flac", None);

        let tracks = vec![english(), audio(2, "jpn", "flac", None), audio(3, "jpn", "aac", Some("Songs of the sea"))];
        assert_eq!(select_audio(&choice, tracks), Some(3));
        assert_eq!(select_audio(&choice, vec![english(), audio(2, "jpn", "aac", None)]), Some(2));
        assert_eq!(select_audio(&choice, vec![english()]), None);
    }
}
