//! Tracks that the user chose for a whole series, against a stand-in for Jellyfin that keeps them.

mod common;

use std::{
    sync::{
        Arc, Mutex,
        atomic::{AtomicBool, Ordering},
    },
    time::{Duration, Instant},
};

use common::{Jellyfin, Tv, json, stop_everywhere};
use ephyra_core::{
    Error,
    client::Session,
    library::{ItemId, Version},
    playback::Selection,
};
use futures_util::{
    FutureExt,
    future::{join, join3},
};
use serde_json::{Value, json};
use tokio::time::sleep;
use wiremock::{
    Mock, Request, ResponseTemplate,
    matchers::{method, path, query_param},
};

const PREFERENCES: &str = "/DisplayPreferences/s1";

/// Each has English sound (1), Spanish sound (2), and these subtitles from 3 on. The server's default is 3
const EPISODES: [(&str, &str); 4] = [
    ("both", r#"{"Codec":"subrip","Language":"eng"},{"Codec":"ass","Language":"eng"}"#),
    ("srt", r#"{"Codec":"subrip","Language":"eng"}"#),
    (
        "signs",
        r#"{"Codec":"subrip","Language":"nld"},{"Codec":"ass","Language":"eng","Title":"Signs & Songs"},{"Codec":"subrip","Language":"eng"}"#,
    ),
    ("dutch", r#"{"Codec":"subrip","Language":"nld"}"#),
];

/// What alice has saved for the series, as Jellyfin 12.4 sends it before she saved anything
type Preferences = Arc<Mutex<Value>>;

struct Show {
    jellyfin: Jellyfin,
    preferences: Preferences,
    session: Arc<Session>,
    _tv: Tv,
}

impl Show {
    async fn new() -> Self {
        Self::with_configuration(json!({})).await
    }

    async fn with_configuration(configuration: Value) -> Self {
        let jellyfin = Jellyfin::start().await;
        let user = json!({ "Id": "a1", "Name": "alice", "Configuration": configuration });
        let me = Mock::given(method("GET")).and(path("/Users/Me")).respond_with(json(&user.to_string()));
        me.with_priority(1).mount(&jellyfin.0).await;

        for (id, subtitles) in EPISODES {
            jellyfin.answer("GET", &format!("/Items/{id}"), json(&item(id, "Episode", subtitles))).await;
        }
        jellyfin.answer("GET", "/Items/m1", json(&item("m1", "Movie", EPISODES[0].1))).await;

        let preferences = Arc::new(Mutex::new(json!({
            "Id": "59b327c8-07a7-8fb6-f3b0-e638cf596a34", "SortBy": "SortName", "PrimaryImageHeight": 250, "Client": "Ephyra",
            "CustomPrefs": { "chromecastVersion": "stable", "tvhome": null }
        })));
        keep(&jellyfin, preferences.clone()).await;

        let tv = Tv::new();
        let session = jellyfin.open(&tv.start()).await;
        Self { jellyfin, preferences, session, _tv: tv }
    }

    async fn choose(&self, episode: &str, selection: Selection) -> Result<(), Error> {
        choose(&self.session, episode, selection).await
    }

    /// The audio and the subtitles it starts with
    async fn defaults(&self, id: &str) -> (Option<u32>, Option<u32>) {
        defaults(&self.session, id).await
    }

    fn saved(&self, name: &str) -> Option<Value> {
        let preferences = self.preferences.lock().unwrap();
        Some(serde_json::from_str(preferences["CustomPrefs"][name].as_str()?).unwrap())
    }

    /// About what is saved, as it is now
    async fn slow_down_next_answer(&self, delay: Duration) {
        let answer = json(&self.preferences.lock().unwrap().to_string()).set_delay(delay);
        let slow = Mock::given(method("GET")).and(path(PREFERENCES)).respond_with(answer);
        slow.with_priority(1).up_to_n_times(1).mount(&self.jellyfin.0).await;
    }

    async fn saves(&self) -> usize {
        let requests = self.jellyfin.requests(PREFERENCES).await;
        requests.iter().filter(|request| request.method.as_str() == "POST").count()
    }
}

/// The menu has the tracks of an episode that is open
async fn choose(session: &Session, id: &str, selection: Selection) -> Result<(), Error> {
    let mut details = session.library().details(ItemId(id.into())).await?;
    session.saved_tracks().choose(details.item, details.versions.remove(0), selection).await
}

async fn defaults(session: &Session, id: &str) -> (Option<u32>, Option<u32>) {
    let Version { default_audio, default_subtitles, .. } =
        session.library().details(ItemId(id.into())).await.unwrap().versions.remove(0);
    (default_audio, default_subtitles)
}

fn item(id: &str, kind: &str, subtitles: &str) -> String {
    let mut streams = vec![
        json!({ "Type": "Audio", "Index": 1, "Codec": "aac", "Language": "eng" }),
        json!({ "Type": "Audio", "Index": 2, "Codec": "aac", "Language": "spa" }),
    ];
    let subtitles: Vec<Value> = serde_json::from_str(&format!("[{subtitles}]")).unwrap();
    for (index, mut track) in (3..).zip(subtitles) {
        track["Type"] = "Subtitle".into();
        track["Index"] = index.into();
        streams.push(track);
    }

    let source = json!({
        "Id": "v1", "DefaultAudioStreamIndex": 1, "DefaultSubtitleStreamIndex": 3, "MediaStreams": streams
    });
    let mut item = json!({ "Id": id, "Name": id, "Type": kind, "MediaSources": [source] });
    if kind == "Episode" {
        item["SeriesId"] = "s1".into();
    }
    item.to_string()
}

/// A save replaces everything, as on a real server
async fn keep(jellyfin: &Jellyfin, preferences: Preferences) {
    let of_this_app = |verb| Mock::given(method(verb)).and(path(PREFERENCES)).and(query_param("client", "Ephyra"));

    let kept = preferences.clone();
    let answer = move |_: &Request| json(&kept.lock().unwrap().to_string());
    of_this_app("GET").respond_with(answer).mount(&jellyfin.0).await;

    let save = move |request: &Request| {
        *preferences.lock().unwrap() = request.body_json().unwrap();
        ResponseTemplate::new(204)
    };
    of_this_app("POST").respond_with(save).mount(&jellyfin.0).await;
}

#[tokio::test]
async fn the_other_episodes_start_with_what_was_chosen_in_one() {
    let show = Show::new().await;
    assert_eq!(show.defaults("both").await, (Some(1), Some(3)));

    show.choose("both", Selection::Subtitles(Some(4))).await.unwrap();

    assert_eq!(show.defaults("both").await, (Some(1), Some(4)));
    assert_eq!(show.defaults("srt").await, (Some(1), Some(3)));
    assert_eq!(show.defaults("signs").await, (Some(1), Some(5)));
    assert_eq!(show.defaults("dutch").await, (Some(1), Some(3)));
    assert_eq!(show.saves().await, 1, "what an episode falls back to is not a choice");
    assert_eq!(show.saved("subtitles").unwrap()["Track"]["codec"], "ass");
}

#[tokio::test]
async fn off_is_a_choice_and_audio_is_another() {
    let show = Show::new().await;

    show.choose("srt", Selection::Subtitles(None)).await.unwrap();
    show.choose("dutch", Selection::Audio(2)).await.unwrap();

    assert_eq!(show.defaults("both").await, (Some(2), None));
}

#[tokio::test]
async fn another_device_knows_the_choice_too() {
    let show = Show::new().await;
    show.choose("both", Selection::Subtitles(Some(4))).await.unwrap();

    let phone = Tv::new();
    let phone = show.jellyfin.open(&phone.start()).await;

    assert_eq!(defaults(&phone, "both").await, (Some(1), Some(4)));
}

#[tokio::test]
async fn a_save_leaves_everything_else_as_it_was() {
    let show = Show::new().await;
    let mut expected = show.preferences.lock().unwrap().clone();

    show.choose("both", Selection::Subtitles(None)).await.unwrap();

    expected["CustomPrefs"]["subtitles"] = r#""Off""#.into();
    assert_eq!(*show.preferences.lock().unwrap(), expected);
}

#[tokio::test]
async fn two_choices_at_once_are_both_saved() {
    let show = Show::new().await;

    let (audio, subtitles) =
        join(show.choose("both", Selection::Audio(2)), show.choose("both", Selection::Subtitles(None))).await;

    audio.unwrap();
    subtitles.unwrap();
    assert_eq!(show.defaults("both").await, (Some(2), None));
}

#[tokio::test]
async fn of_two_quick_choices_the_last_one_stays() {
    let show = Show::new().await;
    show.defaults("both").await;
    show.slow_down_next_answer(Duration::from_millis(300)).await;

    let then_off = async {
        sleep(Duration::from_millis(100)).await;
        show.choose("both", Selection::Subtitles(None)).await
    };
    let (ass, off) = join(show.choose("both", Selection::Subtitles(Some(4))), then_off).await;

    ass.unwrap();
    off.unwrap();
    assert_eq!(show.saved("subtitles"), Some("Off".into()));
}

/// As if every request about the choices takes this long, so a save takes twice as long
async fn slow_down(show: &Show, delay: Duration) {
    let kept = show.preferences.clone();
    let answer = move |_: &Request| json(&kept.lock().unwrap().to_string()).set_delay(delay);
    let get = Mock::given(method("GET")).and(path(PREFERENCES)).respond_with(answer);
    get.with_priority(1).mount(&show.jellyfin.0).await;

    let kept = show.preferences.clone();
    let save = move |request: &Request| {
        *kept.lock().unwrap() = request.body_json().unwrap();
        ResponseTemplate::new(204).set_delay(delay)
    };
    let save = Mock::given(method("POST")).and(path(PREFERENCES)).respond_with(save);
    save.with_priority(1).mount(&show.jellyfin.0).await;
}

/// What the next episode starts with, when it is asked for right after a choice. And whether it came before the save
async fn next_after(show: &Show, selection: Selection) -> ((Option<u32>, Option<u32>), bool, Result<(), Error>) {
    let saved = AtomicBool::new(false);
    let choose = async {
        let result = show.choose("both", selection).await;
        saved.store(true, Ordering::Relaxed);
        result
    };
    let next = async {
        sleep(Duration::from_millis(100)).await;
        (show.defaults("srt").await, !saved.load(Ordering::Relaxed))
    };
    let (result, (defaults, came_first)) = join(choose, next).await;
    (defaults, came_first, result)
}

#[tokio::test]
async fn the_next_episode_has_a_choice_before_a_slow_server_saved_it() {
    let show = Show::new().await;
    // The first is what the menu has, and the second is stored too, as after its page was open
    show.defaults("both").await;
    show.defaults("srt").await;
    slow_down(&show, Duration::from_millis(1500)).await;

    let (next, came_first, saved) = next_after(&show, Selection::Subtitles(None)).await;

    saved.unwrap();
    assert_eq!((next, came_first), ((Some(1), None), true));
    assert_eq!(show.saved("subtitles"), Some("Off".into()));
}

#[tokio::test]
async fn of_two_choices_that_are_not_saved_yet_the_last_one_counts() {
    let show = Show::new().await;
    show.defaults("both").await;
    slow_down(&show, Duration::from_millis(500)).await;
    let both = show.session.library().details(ItemId("both".into())).await.unwrap();
    let tracks = show.session.saved_tracks();
    let choose = |selection| tracks.clone().choose(both.item.clone(), both.versions[0].clone(), selection);

    let off = async {
        sleep(Duration::from_millis(50)).await;
        choose(Selection::Subtitles(None)).await
    };
    let next = async {
        sleep(Duration::from_millis(100)).await;
        show.defaults("srt").await
    };
    let (_, _, next) = join3(choose(Selection::Subtitles(Some(4))), off, next).await;

    assert_eq!(next, (Some(1), None));
}

#[tokio::test]
async fn an_episode_that_got_no_answer_in_time_asks_again_after_the_save() {
    let show = Show::new().await;
    show.defaults("both").await;
    slow_down(&show, Duration::from_millis(3200)).await;

    let (next, ..) = next_after(&show, Selection::Subtitles(None)).await;
    show.jellyfin.0.reset().await;
    let episode = item("srt", "Episode", EPISODES[1].1);
    show.jellyfin.answer("GET", "/Items/srt", json(&episode)).await;
    show.jellyfin.answer("GET", "/Users/Me", json(r#"{ "Id": "a1", "Name": "alice" }"#)).await;
    keep(&show.jellyfin, show.preferences.clone()).await;

    assert_eq!(next, (Some(1), Some(3)));
    assert_eq!(show.defaults("srt").await, (Some(1), None));
}

#[tokio::test]
async fn a_setting_that_is_off_also_holds_while_a_choice_is_being_saved() {
    let show = Show::with_configuration(json!({ "RememberSubtitleSelections": false })).await;
    show.defaults("both").await;
    slow_down(&show, Duration::from_millis(300)).await;

    let (next, ..) = next_after(&show, Selection::Subtitles(None)).await;

    assert_eq!(next, (Some(1), Some(3)));
}

#[tokio::test]
async fn a_choice_that_is_being_saved_counts_before_an_older_saved_one() {
    let show = Show::new().await;
    show.choose("both", Selection::Audio(1)).await.unwrap();
    show.defaults("both").await;
    slow_down(&show, Duration::from_millis(300)).await;

    let (next, came_first, saved) = next_after(&show, Selection::Audio(2)).await;

    saved.unwrap();
    assert_eq!((next, came_first), ((Some(2), Some(3)), true));
}

#[tokio::test]
async fn a_choice_that_is_being_saved_leaves_the_other_one_as_it_was() {
    let show = Show::new().await;
    show.choose("both", Selection::Audio(2)).await.unwrap();
    show.defaults("both").await;
    slow_down(&show, Duration::from_millis(300)).await;

    let (next, came_first, saved) = next_after(&show, Selection::Subtitles(None)).await;

    saved.unwrap();
    assert_eq!((next, came_first), ((Some(2), None), true));
    assert_eq!(show.saved("audio").unwrap()["language"], "spa");
}

#[tokio::test]
async fn a_choice_that_could_not_be_saved_is_forgotten() {
    let show = Show::new().await;
    show.defaults("both").await;
    let refused = ResponseTemplate::new(500).set_delay(Duration::from_millis(500));
    let refused = Mock::given(method("POST")).and(path(PREFERENCES)).respond_with(refused);
    refused.with_priority(1).mount(&show.jellyfin.0).await;

    let (next, _, saved) = next_after(&show, Selection::Subtitles(None)).await;

    assert!(saved.is_err());
    assert_eq!(next, (Some(1), None), "it was still being saved");
    assert_eq!(show.defaults("srt").await, (Some(1), Some(3)));
}

#[tokio::test]
async fn a_later_choice_on_another_device_counts() {
    let show = Show::new().await;
    show.choose("both", Selection::Subtitles(None)).await.unwrap();

    let phone = Tv::new();
    let phone = show.jellyfin.open(&phone.start()).await;
    choose(&phone, "both", Selection::Subtitles(Some(4))).await.unwrap();

    assert_eq!(show.defaults("both").await, (Some(1), Some(4)));
}

#[tokio::test]
async fn a_slow_answer_about_the_choices_does_not_hold_an_episode_up() {
    let show = Show::new().await;
    let slow =
        Mock::given(path(PREFERENCES)).respond_with(ResponseTemplate::new(200).set_delay(Duration::from_secs(30)));
    slow.with_priority(1).mount(&show.jellyfin.0).await;
    let start = Instant::now();

    assert_eq!(show.defaults("both").await, (Some(1), Some(3)));

    assert!(start.elapsed() < Duration::from_secs(5), "it took {:?}", start.elapsed());
}

#[tokio::test]
async fn a_setting_that_is_off_neither_saves_nor_uses_its_choice() {
    for (setting, expected) in
        [("RememberSubtitleSelections", (Some(2), Some(3))), ("RememberAudioSelections", (Some(1), None))]
    {
        let show = Show::with_configuration(json!({ setting: false })).await;

        show.choose("both", Selection::Audio(2)).await.unwrap();
        show.choose("both", Selection::Subtitles(None)).await.unwrap();
        assert_eq!(show.saves().await, 1, "{setting}");

        // As if it was chosen before the user turned the setting off
        let track = r#"{"language":"spa","forced":false,"title":null,"codec":"aac"}"#;
        show.preferences.lock().unwrap()["CustomPrefs"] = json!({ "audio": track, "subtitles": r#""Off""# });
        assert_eq!(show.defaults("srt").await, expected, "{setting}");
    }
}

#[tokio::test]
async fn an_episode_opens_without_an_answer_about_the_choices() {
    let show = Show::new().await;
    let broken = Mock::given(path(PREFERENCES)).respond_with(ResponseTemplate::new(500));
    broken.with_priority(1).mount(&show.jellyfin.0).await;

    assert_eq!(show.defaults("both").await, (Some(1), Some(3)));

    let refused = show.choose("both", Selection::Subtitles(None)).await;
    assert!(matches!(refused, Err(Error::Server { .. })));
}

#[tokio::test]
async fn a_saved_choice_that_cannot_be_read_counts_as_none() {
    let show = Show::new().await;
    show.preferences.lock().unwrap()["CustomPrefs"] = json!({ "audio": "{", "subtitles": r#""Off""# });

    assert_eq!(show.defaults("both").await, (Some(1), None));
}

#[tokio::test]
async fn a_movie_asks_for_nothing_more() {
    let show = Show::new().await;

    show.choose("m1", Selection::Subtitles(None)).await.unwrap();

    assert_eq!(show.defaults("m1").await, (Some(1), Some(3)));
    assert_eq!(show.jellyfin.requests(PREFERENCES).await.len(), 0);
    assert_eq!(show.jellyfin.requests("/Users/Me").await.len(), 0);
}

#[tokio::test]
async fn a_track_that_the_file_does_not_have_is_not_saved() {
    let show = Show::new().await;

    let missing = show.choose("srt", Selection::Subtitles(Some(4))).await;

    assert!(matches!(missing, Err(Error::NotFound { .. })));
    assert_eq!(show.saves().await, 0);
    assert_eq!(show.session.library().wait_for_change(show.session.library().version()).now_or_never(), None);
}

#[tokio::test]
async fn a_choice_is_saved_when_the_page_closes() {
    let prepare = async || {
        let show = Show::new().await;
        let details = show.session.library().details(ItemId("both".into())).await.unwrap();
        (show, details)
    };
    stop_everywhere(
        prepare,
        |(show, details)| {
            let (tracks, item, version) =
                (show.session.saved_tracks(), details.item.clone(), details.versions[0].clone());
            async move { tracks.choose(item, version, Selection::Subtitles(None)).await }
        },
        async |(show, _)| {
            show.session.library().wait_for_change(0).await;
            assert_eq!(show.defaults("srt").await, (Some(1), None));
            while show.saves().await == 0 {
                sleep(Duration::from_millis(1)).await;
            }
            assert_eq!(show.saved("subtitles"), Some("Off".into()));
        },
    )
    .await;
}
