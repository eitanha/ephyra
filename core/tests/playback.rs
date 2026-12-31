//! Playing an item, against a stand-in for Jellyfin and a player that only writes down what it is told.

mod common;

use std::{
    sync::{
        Arc, Mutex,
        atomic::{AtomicU8, Ordering},
    },
    time::{Duration, SystemTime},
};

use common::{Jellyfin, TOKEN, Tv, eventually, json};
use ephyra_core::{
    Error,
    client::Session,
    library::{Details, ExtraKind, ItemId, Job, Mark, Range},
    playback::{
        self, AudioCodec, AudioSupport, Capabilities, Config, Container, Event, EventSender, PlayerBackend, Selection,
        Start, Stream, SubtitleFormat, Tracks, VideoCodec, VideoSupport,
    },
};
use serde_json::Value;
use time::{
    OffsetDateTime,
    format_description::well_known::{Rfc2822, Rfc3339},
};
use wiremock::{Mock, ResponseTemplate};

/// As Jellyfin sends it, with what the app does not read left out
const MOVIE: &str = r#"{"Name":"El Camino","Id":"m1","Type":"Movie","ProductionYear":2019,"PremiereDate":"2019-10-11T00:00:00.0000000Z","CommunityRating":7.3,"CriticRating":92,"DateCreated":"2026-03-12T10:11:12.0000000Z","Studios":[{"Name":"High Bridge Productions","Id":"b1"}],"Tags":["sequel"],"LocalTrailerCount":1,"SpecialFeatureCount":0,"RunTimeTicks":73200000000,"UserData":{"PlaybackPositionTicks":28800000000,"IsFavorite":false,"Played":false},
    "People":[{"Name":"Aaron Paul","Id":"p1","Role":"Jesse Pinkman","Type":"Actor","PrimaryImageTag":"e5"},{"Name":"Vince Gilligan","Id":"p2","Role":"Director","Type":"Director"},{"Name":"Vince Gilligan","Id":"p2","Role":"Written by","Type":"Writer"}],
    "Chapters":[{"StartPositionTicks":0,"Name":"Chapter 1","ImageTag":"c0"},{"StartPositionTicks":8720000000,"Name":"Chapter 2"}],
    "MediaSources":[{"Id":"v1","Name":"El Camino - 4K","Container":"mkv","Size":14200000000,"Bitrate":16400000,"DefaultAudioStreamIndex":1,"DefaultSubtitleStreamIndex":3,"MediaStreams":[
        {"Type":"Video","Index":0,"Codec":"hevc","Profile":"Main 10","Width":3840,"Height":2160,"VideoRangeType":"HDR10","RealFrameRate":23.976025,"BitRate":16400000,"AspectRatio":"2.39:1"},
        {"Type":"Audio","Index":1,"Codec":"eac3","Language":"eng","Channels":6,"IsDefault":true},
        {"Type":"Audio","Index":2,"Codec":"truehd","Language":"spa","Channels":8,"Title":"Original"},
        {"Type":"Subtitle","Index":3,"Codec":"subrip","Language":"eng"},
        {"Type":"Subtitle","Index":4,"Codec":"subrip","Language":"spa","IsExternal":true},
        {"Type":"Subtitle","Index":5,"Codec":"DVDSUB","Language":"eng","IsForced":true}
    ]}],
    "Trickplay":{"v1":{"640":{"Width":640,"Height":268,"TileWidth":10,"TileHeight":10,"ThumbnailCount":732,"Interval":10000,"Bandwidth":1},"320":{"Width":320,"Height":134,"TileWidth":10,"TileHeight":10,"ThumbnailCount":732,"Interval":10000,"Bandwidth":1},"0":{"Width":0,"Height":0,"TileWidth":10,"TileHeight":10,"ThumbnailCount":0,"Interval":0,"Bandwidth":0}}}}"#;

const TRAILERS: &str = r#"[{"Name":"Official trailer","Id":"t1","Type":"Trailer","ExtraType":"Trailer","RunTimeTicks":1200000000,"ImageTags":{"Primary":"d4"}},{"Name":"Odd","Id":"t2","Type":"Video","ExtraType":"ThemeVideo"}]"#;

const DIRECT: &str = r#"{"PlaySessionId":"play-1","MediaSources":[{"Id":"v1","SupportsDirectPlay":true,"SupportsTranscoding":true,"MediaStreams":[
    {"Type":"Video","Index":0},{"Type":"Audio","Index":1},{"Type":"Audio","Index":2},
    {"Type":"Subtitle","Index":3,"DeliveryMethod":"Embed"},
    {"Type":"Subtitle","Index":4,"IsExternal":true,"DeliveryMethod":"External","DeliveryUrl":"/Videos/m1/v1/Subtitles/4/0/Stream.subrip?api_key=5f1c1f1c4c0b4c5e8a3f"},
    {"Type":"Subtitle","Index":5,"DeliveryMethod":"Encode"}
],"MediaAttachments":[
    {"Index":6,"Codec":"ttf","FileName":"Cinzel.ttf","MimeType":"application/x-truetype-font","DeliveryUrl":"/Videos/m1/v1/Attachments/6"}
]}]}"#;

const TRANSCODED: &str = r#"{"PlaySessionId":"play-2","MediaSources":[{"Id":"v1","SupportsDirectPlay":false,"SupportsTranscoding":true,"TranscodingUrl":"/videos/m1/master.m3u8?MediaSourceId=v1&PlaySessionId=play-2&api_key=5f1c1f1c4c0b4c5e8a3f&VideoCodec=h264","MediaStreams":[
    {"Type":"Audio","Index":1},{"Type":"Audio","Index":2},
    {"Type":"Subtitle","Index":3,"DeliveryMethod":"External","DeliveryUrl":"/Videos/m1/v1/Subtitles/3/0/Stream.vtt?api_key=5f1c1f1c4c0b4c5e8a3f"}
],"MediaAttachments":[
    {"Index":6,"Codec":"ttf","FileName":"Cinzel.ttf","MimeType":"application/x-truetype-font","DeliveryUrl":"/Videos/m1/v1/Attachments/6"},
    {"Index":7,"FileName":"Signs.OTF","MimeType":"application/octet-stream","DeliveryUrl":"/Videos/m1/v1/Attachments/7?api_key=5f1c1f1c4c0b4c5e8a3f"},
    {"Index":8,"Codec":"mjpeg","FileName":"cover.jpg","MimeType":"image/jpeg","DeliveryUrl":"/Videos/m1/v1/Attachments/8"}
]}]}"#;

#[derive(Default)]
struct Player {
    loaded: Mutex<Vec<(Stream, Start, Arc<EventSender>)>>,
    selected: Mutex<Vec<Tracks>>,
    stopped: Mutex<usize>,
}

impl PlayerBackend for Player {
    fn capabilities(&self) -> Capabilities {
        Capabilities {
            containers: vec![Container::Matroska],
            video: vec![VideoSupport {
                codec: VideoCodec::Hevc,
                level: Some(51),
                width: 3840,
                height: 2160,
                ten_bit: true,
            }],
            audio: vec![AudioSupport { codec: AudioCodec::Eac3, channels: 6 }],
            ranges: vec![Range::Sdr, Range::Hdr10],
            subtitles: vec![SubtitleFormat::SubRip],
        }
    }

    fn load(&self, stream: Stream, start: Start, events: Arc<EventSender>) {
        self.loaded.lock().unwrap().push((stream, start, events));
    }

    fn select(&self, tracks: Tracks) {
        self.selected.lock().unwrap().push(tracks);
    }

    fn stop(&self) {
        *self.stopped.lock().unwrap() += 1;
    }
}

impl Player {
    fn send(&self, event: Event) {
        self.loaded.lock().unwrap().last().unwrap().2.send(event);
    }

    fn loads(&self) -> usize {
        self.loaded.lock().unwrap().len()
    }

    fn last(&self) -> (Stream, Start) {
        let loaded = self.loaded.lock().unwrap();
        let (stream, start, _) = loaded.last().unwrap();
        (stream.clone(), *start)
    }
}

/// A server with one movie, a session on it, and a player
struct Evening {
    jellyfin: Jellyfin,
    session: Arc<Session>,
    player: Arc<Player>,
    tv: Tv,
    /// Counts down with each new answer: the lowest one is what the server says
    changes: AtomicU8,
}

impl Evening {
    async fn new(answer: &str) -> Self {
        let (jellyfin, tv) = (Jellyfin::start().await, Tv::new());
        let session = jellyfin.open(&tv.start()).await;
        let evening = Self { jellyfin, session, player: Arc::default(), tv, changes: AtomicU8::new(u8::MAX) };

        evening.answers("GET", "/Items/m1", json(MOVIE)).await;
        evening.answers("GET", "/Items/m1/LocalTrailers", json(TRAILERS)).await;
        evening.answers("POST", "/Items/m1/PlaybackInfo", json(answer)).await;
        for report in [START, PROGRESS, STOP] {
            evening.answers("POST", report, ResponseTemplate::new(204)).await;
        }
        evening.answers("DELETE", "/Videos/ActiveEncodings", ResponseTemplate::new(204)).await;
        evening
    }

    /// Returns once the player has its stream
    async fn play(&self, config: Config) -> Arc<playback::Session> {
        let before = self.player.loads();
        let playback = self.start(config);
        eventually("a stream", async || self.player.loads() > before).await;
        playback
    }

    fn start(&self, config: Config) -> Arc<playback::Session> {
        self.session.play(ItemId("m1".into()), self.player.clone(), config)
    }

    /// What the server was sent to this path
    async fn sent(&self, path: &str) -> Vec<Value> {
        let requests = self.jellyfin.requests(path).await;
        requests.iter().map(|request| serde_json::from_slice(&request.body).unwrap()).collect()
    }

    /// What it answers from now on
    async fn change(&self, answer: ResponseTemplate) {
        self.answers("POST", "/Items/m1/PlaybackInfo", answer).await;
    }
}

fn tracks(audio: u32, subtitles: Option<u32>) -> Tracks {
    Tracks { audio: Some(audio), subtitles }
}

#[tokio::test]
async fn a_movie_has_its_files_and_their_tracks() {
    let evening = Evening::new(DIRECT).await;

    let details: Details = evening.session.library().details(ItemId("m1".into())).await.unwrap();

    assert_eq!((details.score, details.release_date.as_deref()), (Some(7.3), Some("2019-10-11")));
    assert_eq!((details.critic_score, details.added_date.as_deref()), (Some(92.0), Some("2026-03-12")));
    assert_eq!((details.studios, details.tags), (vec!["High Bridge Productions".into()], vec!["sequel".into()]));
    let version = &details.versions[0];
    assert_eq!((version.container.as_deref(), version.size), (Some("mkv"), Some(14_200_000_000)));
    assert_eq!((version.default_audio, version.default_subtitles), (Some(1), Some(3)));
    let video = version.video.as_ref().unwrap();
    assert_eq!((video.codec.as_str(), video.height, video.range), ("hevc", 2160, Range::Hdr10));
    let audio: Vec<_> = version.audio.iter().map(|track| (track.index, track.channels)).collect();
    assert_eq!(audio, [(1, Some(6)), (2, Some(8))]);
    let subtitles: Vec<_> = version.subtitles.iter().map(|one| (one.index, one.external, one.forced)).collect();
    assert_eq!(subtitles, [(3, false, false), (4, true, false), (5, false, true)]);
}

#[tokio::test]
async fn a_file_has_previews_which_need_the_users_token() {
    let evening = Evening::new(DIRECT).await;

    let details = evening.session.library().details(ItemId("m1".into())).await.unwrap();
    let previews = &details.versions[0].previews;
    let sheet = evening.session.preview_sheet(previews[0].clone(), 2).await.unwrap();

    let widths: Vec<_> = previews.iter().map(|one| one.width).collect();
    assert_eq!(widths, [320, 640], "the narrowest first, and without the empty one");
    assert_eq!((previews[0].columns, previews[0].count, previews[0].interval), (10, 732, Duration::from_secs(10)));
    assert_eq!(sheet.url, format!("{}/Videos/v1/Trickplay/320/2.jpg", evening.jellyfin.0.uri()));
    assert!(sheet.headers["authorization"].contains(TOKEN) && !format!("{sheet:?}").contains(TOKEN));
}

#[tokio::test]
async fn a_movie_has_its_people_its_chapters_and_its_extras() {
    let evening = Evening::new(DIRECT).await;

    let details = evening.session.library().details(ItemId("m1".into())).await.unwrap();

    let people: Vec<_> =
        details.people.iter().map(|one| (one.name.as_str(), one.role.as_deref(), &*one.jobs)).collect();
    let vince = ("Vince Gilligan", None, [Job::Director, Job::Writer].as_slice());
    assert_eq!(people, [("Aaron Paul", Some("Jesse Pinkman"), [].as_slice()), vince]);
    let chapters: Vec<_> = details.chapters.iter().map(|one| (one.start, one.image.is_some())).collect();
    assert_eq!(chapters, [(Duration::ZERO, true), (Duration::from_secs(872), false)]);
    let extras: Vec<_> = details.extras.iter().map(|one| (one.id.0.as_str(), one.kind, one.duration)).collect();
    assert_eq!(extras, [("t1", ExtraKind::Trailer, Some(Duration::from_mins(2))), ("t2", ExtraKind::Other, None)]);
    assert!(evening.jellyfin.requests("/Items/m1/SpecialFeatures").await.is_empty(), "it has none");
}

#[tokio::test]
async fn it_goes_on_where_the_user_stopped_with_the_tracks_of_their_account() {
    let evening = Evening::new(DIRECT).await;

    let _playback = evening.play(Config::default()).await;

    let (stream, start) = evening.player.last();
    let home = evening.jellyfin.0.uri();
    assert_eq!(start, Start { position: Duration::from_mins(48), paused: false });
    assert_eq!(stream.url, format!("{home}/Videos/m1/stream?static=true&mediaSourceId=v1&playSessionId=play-1"));
    assert!(stream.headers["authorization"].contains(TOKEN));
    assert_eq!((stream.audio.as_slice(), stream.tracks), ([1, 2].as_slice(), tracks(1, Some(3))));

    let subtitles: Vec<_> =
        stream.subtitles.iter().map(|one| (one.index, one.file.as_ref().map(|file| file.url.clone()))).collect();
    let file = format!("{home}/Videos/m1/v1/Subtitles/4/0/Stream.subrip");
    assert_eq!(subtitles, [(3, None), (4, Some(file))], "without the token, and without those the player cannot show");

    let asked = &evening.sent("/Items/m1/PlaybackInfo").await[0];
    assert_eq!(asked["MediaSourceId"], "v1");
    assert_eq!((&asked["AudioStreamIndex"], &asked["SubtitleStreamIndex"]), (&1.into(), &3.into()));
}

#[tokio::test]
async fn what_the_user_did_not_choose_follows_from_their_account() {
    let evening = Evening::new(DIRECT).await;

    for (selection, expected) in
        [(Selection::Audio(2), tracks(2, Some(3))), (Selection::Subtitles(None), tracks(1, None))]
    {
        let _playback = evening.play(Config { selections: vec![selection], ..Config::default() }).await;

        assert_eq!(evening.player.last().0.tracks, expected);
    }
}

#[tokio::test]
async fn the_server_hears_of_the_start_the_pause_and_the_stop() {
    let evening = Evening::new(DIRECT).await;
    let library = evening.session.library();
    let playback = evening.play(Config { start: Some(Duration::ZERO), ..Config::default() }).await;
    let version = library.version();
    eventually("a report of the start", async || !evening.sent("/Sessions/Playing").await.is_empty()).await;

    evening.player.send(Event::Position { position: Duration::from_secs(5) });
    evening.player.send(Event::Paused);
    eventually("a report of the pause", async || !evening.sent("/Sessions/Playing/Progress").await.is_empty()).await;
    evening.player.send(Event::Position { position: Duration::from_secs(9) });
    // Events and the stop come from different threads
    tokio::time::sleep(Duration::from_millis(50)).await;
    playback.stop().await.unwrap();

    assert_eq!(evening.sent("/Sessions/Playing").await[0]["PositionTicks"], 0);
    let paused = &evening.sent("/Sessions/Playing/Progress").await[0];
    assert_eq!((&paused["PositionTicks"], &paused["IsPaused"]), (&50_000_000.into(), &true.into()));
    let stop = &evening.sent("/Sessions/Playing/Stopped").await[0];
    assert_eq!((&stop["PositionTicks"], &stop["PlaySessionId"]), (&90_000_000.into(), &"play-1".into()));
    assert_eq!(playback.wait_until_finished().await, Ok(()));
    assert_eq!(*evening.player.stopped.lock().unwrap(), 1);
    assert!(library.version() > version, "open pages ask for the new position");
}

#[tokio::test]
async fn a_page_that_only_closes_stops_it_too() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;

    drop(playback);

    eventually("a stop", async || evening.sent("/Sessions/Playing/Stopped").await.len() == 1).await;
    assert_eq!(*evening.player.stopped.lock().unwrap(), 1);
}

#[tokio::test]
async fn other_tracks_of_the_file_need_no_new_stream() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;
    let asked = async || evening.sent("/Items/m1/PlaybackInfo").await.len();

    playback.select(Selection::Subtitles(None));
    playback.select(Selection::Subtitles(Some(4)));
    eventually("two selections", async || evening.player.selected.lock().unwrap().len() == 2).await;
    assert_eq!(asked().await, 1, "it knows its subtitles");

    playback.select(Selection::Audio(2));
    eventually("a third", async || evening.player.selected.lock().unwrap().len() == 3).await;
    assert_eq!(asked().await, 2, "only the server knows if the player can play this sound");
    assert_eq!(evening.player.loads(), 1);
}

#[tokio::test]
async fn sound_that_the_player_cannot_play_is_converted_from_the_same_position() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;
    let old = evening.player.loaded.lock().unwrap()[0].2.clone();
    evening.player.send(Event::Position { position: Duration::from_mins(1) });
    tokio::time::sleep(Duration::from_millis(50)).await;

    evening.change(json(TRANSCODED)).await;
    playback.select(Selection::Audio(2));
    eventually("a new stream", async || evening.player.loads() == 2).await;

    let (stream, start) = evening.player.last();
    let home = evening.jellyfin.0.uri();
    let url = format!("{home}/videos/m1/master.m3u8?MediaSourceId=v1&PlaySessionId=play-2&VideoCodec=h264");
    assert_eq!((stream.url, start), (url, Start { position: Duration::from_mins(1), paused: false }));
    assert!(stream.audio.is_empty());

    old.send(Event::Failed { detail: "too late".into() });
    evening.player.send(Event::Ended);
    assert_eq!(playback.wait_until_finished().await, Ok(()));
    playback.stop().await.unwrap();
    let stop = &evening.sent("/Sessions/Playing/Stopped").await[0];
    assert_eq!((&stop["PlayMethod"], &stop["PlaySessionId"]), (&"Transcode".into(), &"play-2".into()));
}

#[tokio::test]
async fn only_a_converted_stream_says_where_its_fonts_are() {
    let evening = Evening::new(DIRECT).await;
    let _direct = evening.play(Config::default()).await;
    assert!(evening.player.last().0.fonts.is_empty(), "the player finds them in the file");

    evening.change(json(TRANSCODED)).await;
    let _converted = evening.play(Config::default()).await;

    let font = |number| format!("{}/Videos/m1/v1/Attachments/{number}", evening.jellyfin.0.uri());
    assert_eq!(evening.player.last().0.fonts, [font(6), font(7)], "without the token, and without the cover");
}

#[tokio::test]
async fn leaving_a_converted_stream_ends_the_converting() {
    let evening = Evening::new(TRANSCODED).await;
    let playback = evening.play(Config::default()).await;

    evening.change(json(DIRECT)).await;
    playback.select(Selection::Subtitles(Some(5)));
    eventually("a new stream", async || evening.player.loads() == 2).await;

    let released = async || evening.jellyfin.requests("/Videos/ActiveEncodings").await;
    eventually("a release", async || released().await.len() == 1).await;
    assert_eq!(released().await[0].url.query(), Some("deviceId=tv-1&playSessionId=play-2"));
}

#[tokio::test]
async fn a_selection_that_fails_changes_nothing() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;

    evening.change(ResponseTemplate::new(500)).await;
    playback.select(Selection::Audio(2));
    eventually("an attempt", async || evening.sent("/Items/m1/PlaybackInfo").await.len() == 2).await;
    playback.stop().await.unwrap();

    assert_eq!(evening.player.loads(), 1);
    assert_eq!(evening.sent("/Sessions/Playing/Stopped").await[0]["AudioStreamIndex"], 1);
}

#[tokio::test]
async fn a_failure_says_whether_it_was_the_video_or_the_server() {
    let evening = Evening::new(DIRECT).await;
    let failed = Event::Failed { detail: "decoder".into() };

    let playback = evening.play(Config::default()).await;
    evening.player.send(failed.clone());
    assert_eq!(playback.wait_until_finished().await, Err(Error::Unplayable { detail: "decoder".into() }));

    let playback = evening.play(Config::default()).await;
    evening.change(ResponseTemplate::new(503)).await;
    evening.player.send(failed);
    assert!(matches!(playback.wait_until_finished().await, Err(Error::Server { .. } | Error::Unreachable { .. })));
}

#[tokio::test]
async fn an_item_that_the_server_cannot_offer_is_unplayable() {
    let evening = Evening::new(r#"{"MediaSources":[],"PlaySessionId":"x","ErrorCode":"NoCompatibleStream"}"#).await;

    let playback = evening.start(Config::default());

    assert_eq!(playback.wait_until_finished().await, Err(Error::Unplayable { detail: "NoCompatibleStream".into() }));
    assert_eq!(playback.stop().await, Ok(()));
    assert!(evening.sent("/Sessions/Playing/Stopped").await.is_empty(), "nothing played");
    assert_eq!(evening.player.loads(), 0);
}

/// It answers after a second, in which the film goes on
fn slow(answer: &str) -> ResponseTemplate {
    json(answer).set_delay(Duration::from_secs(1))
}

#[tokio::test]
async fn another_stream_goes_on_with_what_happened_while_the_server_was_asked() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;

    evening.change(slow(TRANSCODED)).await;
    playback.select(Selection::Audio(2));
    eventually("a question", async || evening.sent("/Items/m1/PlaybackInfo").await.len() == 2).await;
    evening.player.send(Event::Position { position: Duration::from_secs(64) });
    evening.player.send(Event::Paused);
    eventually("a new stream", async || evening.player.loads() == 2).await;

    assert_eq!(evening.player.last().1, Start { position: Duration::from_secs(64), paused: true });
}

#[tokio::test]
async fn a_selection_builds_on_the_one_that_still_waits() {
    let evening = Evening::new(DIRECT).await;
    let playback = evening.play(Config::default()).await;

    evening.change(slow(DIRECT)).await;
    playback.select(Selection::Audio(2));
    playback.select(Selection::Subtitles(None));
    eventually("both", async || !evening.player.selected.lock().unwrap().is_empty()).await;

    assert_eq!(*evening.player.selected.lock().unwrap(), [tracks(2, None)]);
}

#[tokio::test]
async fn a_paused_film_opens_paused() {
    let evening = Evening::new(DIRECT).await;

    let _playback =
        evening.play(Config { start: Some(Duration::from_secs(5)), paused: true, ..Config::default() }).await;

    assert_eq!(evening.player.last().1, Start { position: Duration::from_secs(5), paused: true });
    eventually("a report", async || !evening.sent("/Sessions/Playing").await.is_empty()).await;
    assert_eq!(evening.sent("/Sessions/Playing").await[0]["IsPaused"], true);
}

#[tokio::test]
async fn leaving_while_it_still_starts_plays_nothing() {
    let evening = Evening::new(DIRECT).await;
    evening.change(slow(DIRECT)).await;

    let playback = evening.start(Config::default());
    eventually("a question", async || evening.sent("/Items/m1/PlaybackInfo").await.len() == 1).await;

    assert_eq!(playback.stop().await, Ok(()));
    assert_eq!(playback.wait_until_finished().await, Ok(()));
    tokio::time::sleep(Duration::from_millis(1200)).await;
    assert_eq!(evening.player.loads(), 0);
}

const START: &str = "/Sessions/Playing";
const PROGRESS: &str = "/Sessions/Playing/Progress";
const STOP: &str = "/Sessions/Playing/Stopped";

/// Where the film was before, and where the user leaves it
const BEFORE: Duration = Duration::from_mins(48);
const LEFT: Duration = Duration::from_secs(15 * 60 + 6);

/// A film that the server says was last played at this moment
fn movie(position: Duration, last_played: SystemTime) -> String {
    let data = format!(
        r#""UserData":{{"LastPlayedDate":"{}","PlaybackPositionTicks":{},"#,
        OffsetDateTime::from(last_played).format(&Rfc3339).unwrap(),
        position.as_nanos() / 100
    );
    MOVIE.replace(r#""UserData":{"PlaybackPositionTicks":28800000000,"#, &data)
}

/// The same film, as a list shows it
fn list(movie: &str) -> String {
    format!(r#"{{"Items":[{movie}]}}"#)
}

impl Evening {
    /// What the server answers to a request from now on
    async fn answers(&self, verb: &str, at: &str, answer: ResponseTemplate) {
        use wiremock::matchers::{method, path};
        // Without a priority, the first one that was mounted answers
        let priority = self.changes.fetch_sub(1, Ordering::Relaxed);
        let answer = Mock::given(method(verb)).and(path(at)).respond_with(answer);
        answer.with_priority(priority).mount(&self.jellyfin.0).await;
    }

    /// The server gets none of these reports
    async fn loses(&self, reports: &[&str]) {
        for report in reports {
            self.answers("POST", report, ResponseTemplate::new(503)).await;
        }
    }

    async fn has(&self, movie: &str) {
        self.answers("GET", "/Items/m1", json(movie)).await;
        self.answers("GET", "/Items", json(&list(movie))).await;
    }

    /// Watches from where the film is until here, and goes back
    async fn watch_until(&self, position: Duration) {
        let playback = self.play(Config::default()).await;
        self.player.send(Event::Position { position });
        // Events and the stop come from different threads
        tokio::time::sleep(Duration::from_millis(50)).await;
        drop(playback);
        eventually("the player stops", async || *self.player.stopped.lock().unwrap() > 0).await;
        tokio::time::sleep(Duration::from_millis(50)).await;
    }

    /// Where Play goes on now
    async fn play_starts_at(&self) -> Duration {
        let _playback = self.play(Config::default()).await;
        self.player.last().1.position
    }

    async fn stops(&self) -> Vec<Value> {
        self.sent(STOP).await.iter().map(|stop| stop["PositionTicks"].clone()).collect()
    }

    /// After the app was closed
    async fn restart(&self) -> Arc<Session> {
        let client = self.tv.start();
        let account = client.accounts().saved().await.unwrap().remove(0);
        client.open_session(account.id)
    }
}

async fn position(session: &Session) -> Duration {
    session.library().details(ItemId("m1".into())).await.unwrap().item.position
}

#[tokio::test]
async fn play_goes_on_where_the_user_just_left() {
    let slow = ResponseTemplate::new(204).set_delay(Duration::from_millis(1500));
    for lost in [&[][..], &[STOP], &[START, PROGRESS, STOP]] {
        let evening = Evening::new(DIRECT).await;
        evening.answers("POST", STOP, slow.clone()).await;
        evening.loses(lost).await;

        evening.watch_until(LEFT).await;

        let stored = evening.session.library().cached_details(ItemId("m1".into())).await.unwrap();
        assert_eq!(stored.item.position, LEFT, "the page shows it at once: {lost:?}");
        assert_eq!(evening.play_starts_at().await, LEFT, "{lost:?}");
    }
}

#[tokio::test]
async fn play_can_be_pressed_before_the_last_playback_has_closed() {
    let evening = Evening::new(DIRECT).await;
    let closing = evening.play(Config::default()).await;
    evening.player.send(Event::Position { position: LEFT });
    tokio::time::sleep(Duration::from_millis(50)).await;

    let starting = evening.start(Config::default());
    tokio::time::sleep(Duration::from_millis(300)).await; // The page of the player goes away slowly
    drop(closing);

    eventually("the film again", async || evening.player.loads() == 2).await;
    assert_eq!(evening.player.last().1.position, LEFT);
    drop(starting);
}

#[tokio::test]
async fn it_is_sent_after_a_restart() {
    let evening = Evening::new(DIRECT).await;
    evening.has(MOVIE).await;
    evening.loses(&[START, PROGRESS, STOP]).await;
    evening.watch_until(LEFT).await;
    let session = evening.restart().await;
    let lost = evening.stops().await.len();
    evening.answers("POST", STOP, ResponseTemplate::new(204)).await;

    let stored = session.library().cached_details(ItemId("m1".into())).await.unwrap();
    assert_eq!(stored.item.position, LEFT);
    assert_eq!(evening.stops().await.len(), lost, "what is stored does not say that the server is there");

    let before = session.library().version();
    assert_eq!(position(&session).await, LEFT);
    session.library().wait_for_change(before).await;
    assert_eq!(evening.stops().await.last(), Some(&9_060_000_000_u64.into()));
    assert_eq!(position(&session).await, BEFORE, "the server decides again");
}

#[tokio::test]
async fn what_was_watched_elsewhere_since_stays() {
    let evening = Evening::new(DIRECT).await;
    evening.loses(&[START, PROGRESS, STOP]).await;
    evening.watch_until(LEFT).await;
    let further = Duration::from_mins(60);
    evening.has(&movie(further, SystemTime::now() + Duration::from_secs(60))).await;
    let session = evening.restart().await;
    evening.answers("POST", STOP, ResponseTemplate::new(204)).await;
    let lost = evening.stops().await.len();

    let before = session.library().version();
    assert_eq!(position(&session).await, further);
    session.library().wait_for_change(before).await;
    assert_eq!(position(&session).await, further);
    assert_eq!(evening.stops().await.len(), lost);
}

/// The start of a playback has a date too, which is no reason to give up where it ended
#[tokio::test]
async fn a_server_with_another_time_changes_nothing() {
    for (ahead, behind) in [(0, 0), (3600, 0), (0, 3600), (25, 0)] {
        let evening = Evening::new(DIRECT).await;
        let server_time = || SystemTime::now() + Duration::from_secs(ahead) - Duration::from_secs(behind);
        let dated = |answer: ResponseTemplate| {
            let date = OffsetDateTime::from(server_time()).format(&Rfc2822).unwrap().replace("+0000", "GMT");
            answer.insert_header("Date", date)
        };
        evening.loses(&[PROGRESS]).await;
        evening.answers("POST", START, dated(ResponseTemplate::new(204))).await;
        let slow = ResponseTemplate::new(204).set_delay(Duration::from_millis(1500));
        evening.answers("POST", STOP, slow).await;

        let chapter = Config { start: Some(Duration::from_mins(60)), ..Config::default() };
        let playback = evening.play(chapter).await;
        eventually("a report of the start", async || !evening.sent(START).await.is_empty()).await;
        let started = movie(Duration::ZERO, server_time());
        evening.answers("GET", "/Items/m1", dated(json(&started))).await;
        evening.player.send(Event::Position { position: Duration::from_mins(61) });
        tokio::time::sleep(Duration::from_millis(50)).await;
        drop(playback);
        tokio::time::sleep(Duration::from_millis(50)).await;

        assert_eq!(evening.play_starts_at().await, Duration::from_mins(61), "{ahead} ahead, {behind} behind");
    }
}

#[tokio::test]
async fn a_mark_forgets_where_the_user_was_unless_it_is_refused() {
    let evening = Evening::new(DIRECT).await;
    evening.loses(&[START, PROGRESS, STOP]).await;
    evening.watch_until(LEFT).await;
    let marks = evening.session.marks();

    evening.answers("POST", "/UserPlayedItems/m1", ResponseTemplate::new(500)).await;
    assert!(marks.set(ItemId("m1".into()), Mark::Watched(true)).await.is_err());
    assert_eq!(position(&evening.session).await, LEFT);

    evening.answers("POST", "/UserPlayedItems/m1", json("{}")).await;
    marks.set(ItemId("m1".into()), Mark::Watched(true)).await.unwrap();
    assert_eq!(position(&evening.session).await, BEFORE);
    assert_eq!(position(&*evening.restart().await).await, BEFORE);
}

#[tokio::test]
async fn signing_out_forgets_where_the_user_was() {
    let evening = Evening::new(DIRECT).await;
    evening.loses(&[START, PROGRESS, STOP]).await;
    evening.watch_until(LEFT).await;

    let client = evening.tv.start();
    let account = client.accounts().saved().await.unwrap().remove(0);
    client.accounts().sign_out(account.id).await.unwrap();

    assert_eq!(position(&*evening.jellyfin.open(&client).await).await, BEFORE);
}

#[tokio::test]
async fn a_video_opened_at_another_place_starts_there() {
    let evening = Evening::new(DIRECT).await;
    evening.loses(&[START, PROGRESS, STOP]).await;
    evening.watch_until(LEFT).await;

    let _playback = evening.play(Config { start: Some(Duration::ZERO), ..Config::default() }).await;

    assert_eq!(evening.player.last().1.position, Duration::ZERO);
}
