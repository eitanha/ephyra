//! A user's library, against a stand-in for Jellyfin.

mod common;

use std::time::{Duration, SystemTime};

use common::{Jellyfin, TOKEN, Tv, json, stop_everywhere};
use ephyra_core::{
    Error,
    image::Image,
    library::{Filter, Item, ItemId, Kind, Mark, Query, Sort},
    playback::Intro,
};
use futures_util::{FutureExt, future::join};
use wiremock::{Mock, ResponseTemplate, matchers::any};

const SERVER: &str = "f0b3381645f04afb9a0e392e74b6a1b0";

/// As Jellyfin sends them, with what the app does not read left out
const EPISODE: &str = r#"{"Items":[{"Name":"Gliding Over All","Id":"e8","CanDelete":false,"Overview":"Walt covers his tracks.","OfficialRating":"TV-MA","Genres":[],"ProductionYear":2012,"RunTimeTicks":28800000000,"IndexNumber":8,"ParentIndexNumber":5,"Type":"Episode","UserData":{"LastPlayedDate":"2026-12-29T21:30:00.5000000Z","PlaybackPositionTicks":10200000000,"PlayCount":1,"IsFavorite":false,"Played":false,"Key":"1"},"SeriesName":"Breaking Bad","SeriesId":"s1","SeasonId":"n5","SeriesPrimaryImageTag":"a1","ParentLogoItemId":"s1","ParentLogoImageTag":"b2","ParentBackdropItemId":"s1","ParentBackdropImageTags":["c3"],"ImageTags":{"Primary":"d4"},"BackdropImageTags":[]}],"TotalRecordCount":0,"StartIndex":0}"#;

const SERIES: &str = r#"{"Items":[
    {"Name":"Breaking Bad","Id":"s1","Type":"Series","ProductionYear":2008,"EndDate":"2013-09-29T00:00:00.0000000Z","Status":"Ended","ChildCount":6,"Genres":["Crime","Drama"],"ImageTags":{"Primary":"a1","Logo":"b2","Thumb":"z"},"BackdropImageTags":["c3"],"UserData":{"UnplayedItemCount":14,"PlaybackPositionTicks":0,"IsFavorite":true,"Played":false}},
    {"Name":"Still going","Id":"s2","Type":"Series","ProductionYear":2019,"EndDate":"2026-01-01T00:00:00.0000000Z","Status":"Continuing","ImageTags":{},"BackdropImageTags":[]}
]}"#;

const EMPTY: &str = r#"{"Items":[]}"#;

fn image(id: &str) -> Option<Image> {
    Some(Image { server_id: SERVER.into(), id: id.into() })
}

async fn find(jellyfin: &Jellyfin, query: Query) -> Vec<Item> {
    let session = jellyfin.open(&Tv::new().start()).await;
    session.library().items(query, 20).await.unwrap()
}

#[tokio::test]
async fn an_episode_shows_the_poster_and_logo_of_its_series() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/UserItems/Resume", json(EPISODE)).await;

    let items = find(&jellyfin, Query::ContinueWatching).await;

    let expected = Item {
        id: ItemId("e8".into()),
        kind: Kind::Episode,
        name: "Gliding Over All".into(),
        overview: Some("Walt covers his tracks.".into()),
        year: Some(2012),
        last_year: None,
        rating: Some("TV-MA".into()),
        genres: vec![],
        season_count: None,
        duration: Some(Duration::from_mins(48)),
        poster: image("Items/s1/Images/Primary?tag=a1"),
        backdrop: image("Items/e8/Images/Primary?tag=d4"),
        logo: image("Items/s1/Images/Logo?tag=b2"),
        series_name: Some("Breaking Bad".into()),
        series_id: Some(ItemId("s1".into())),
        season_id: Some(ItemId("n5".into())),
        season_number: Some(5),
        episode_number: Some(8),
        watched: false,
        unwatched_count: None,
        favorite: false,
        position: Duration::from_mins(17),
        last_played: Some(SystemTime::UNIX_EPOCH + Duration::from_millis(1_798_579_800_500)),
    };
    assert_eq!(items, [expected]);
}

#[tokio::test]
async fn an_episode_without_a_picture_shows_the_backdrop_of_its_series() {
    let jellyfin = Jellyfin::start().await;
    let answer = EPISODE.replace(r#"{"Primary":"d4"}"#, "{}");
    jellyfin.answer("GET", "/UserItems/Resume", json(&answer)).await;

    let items = find(&jellyfin, Query::ContinueWatching).await;

    assert_eq!(items[0].backdrop, image("Items/s1/Images/Backdrop?tag=c3"));
}

#[tokio::test]
async fn only_a_series_that_ended_has_a_last_year() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(SERIES)).await;

    let items = find(&jellyfin, Query::Items(Filter::default())).await;

    let facts = |item: &Item| (item.year, item.last_year, item.season_count, item.genres.clone(), item.unwatched_count);
    assert_eq!(facts(&items[0]), (Some(2008), Some(2013), Some(6), vec!["Crime".into(), "Drama".into()], Some(14)));
    assert_eq!(facts(&items[1]), (Some(2019), None, None, vec![], None));
    assert_eq!((&items[1].poster, &items[1].backdrop, &items[1].logo), (&None, &None, &None));
}

#[tokio::test]
async fn a_filter_becomes_jellyfins_own_words() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(EMPTY)).await;

    let filter = Filter {
        ids: vec![ItemId("s1".into()), ItemId("s2".into())],
        kinds: vec![Kind::Series],
        genre: Some("Sci-Fi & Fantasy".into()),
        watched: Some(false),
        sort: Sort::Added,
        ..Filter::default()
    };
    find(&jellyfin, Query::Items(filter)).await;

    let request = &jellyfin.requests("/Items").await[0];
    let params: Vec<_> = request.url.query_pairs().map(|(name, value)| format!("{name}={value}")).collect();
    let expected = [
        "recursive=true",
        "includeItemTypes=Series",
        "sortBy=DateLastContentAdded,DateCreated",
        "sortOrder=Descending",
        "collapseBoxSetItems=false",
        "ids=s1,s2",
        "genres=Sci-Fi & Fantasy",
        "isPlayed=false",
        "limit=20",
        "fields=Overview,Genres,ChildCount",
        "enableImageTypes=Primary,Backdrop,Logo",
        "imageTypeLimit=1",
        "enableTotalRecordCount=false",
    ];
    assert_eq!(params, expected);
    assert!(request.headers["authorization"].to_str().unwrap().contains(TOKEN));
}

#[tokio::test]
async fn a_list_leaves_out_what_the_app_does_not_know() {
    let jellyfin = Jellyfin::start().await;
    let strange = r#"{"Items":[{"Id":"b1","Type":"BoxSet"},{"Id":"l1","Type":"LiveTvProgram"},{"Id":"t1","Type":"Trailer"},
        {"Id":"m1","Type":"Movie","RunTimeTicks":-1,"UserData":{"PlaybackPositionTicks":-10000}}]}"#;
    jellyfin.answer("GET", "/Items/m2/Similar", json(strange)).await;

    let items = find(&jellyfin, Query::Similar { item_id: ItemId("m2".into()) }).await;

    let facts: Vec<_> = items.iter().map(|item| (item.id.0.as_str(), item.duration, item.position)).collect();
    assert_eq!(facts, [("m1", None, Duration::ZERO)]);
}

#[tokio::test]
async fn only_episodes_with_a_file_are_asked_for() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(EMPTY)).await;

    for kind in [Kind::Episode, Kind::Season] {
        find(&jellyfin, Query::Items(Filter { kinds: vec![kind], ..Filter::default() })).await;
    }

    let asked = jellyfin.requests("/Items").await;
    let only_files = |url: &str| url.contains("excludeLocationTypes=Virtual");
    assert!(only_files(asked[0].url.as_str()));
    assert!(!only_files(asked[1].url.as_str()), "a season without a folder of its own still has files");
}

#[tokio::test]
async fn the_history_starts_with_the_last_one() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(EMPTY)).await;

    find(&jellyfin, Query::History).await;

    let request = &jellyfin.requests("/Items").await[0];
    let asked = "recursive=true&includeItemTypes=Movie%2CEpisode&sortBy=DatePlayed&sortOrder=Descending&collapseBoxSetItems=false&limit=20";
    assert!(request.url.query().unwrap().starts_with(asked), "{}", request.url);
}

#[tokio::test]
async fn lists_about_one_item_name_it() {
    let jellyfin = Jellyfin::start().await;
    let session = jellyfin.open(&Tv::new().start()).await;
    let (series, episode) = (ItemId("s1".into()), ItemId("e8".into()));
    let lists = [
        ("/Shows/NextUp", "seriesId=s1", Query::NextUp { series_id: Some(series.clone()) }),
        ("/Shows/s1/Episodes", "adjacentTo=e8", Query::EpisodesAround { series_id: series, episode_id: episode }),
        ("/Items/m1/Similar", "limit=2", Query::Similar { item_id: ItemId("m1".into()) }),
    ];

    for (path, param, query) in lists {
        jellyfin.answer("GET", path, json(EPISODE)).await;
        assert_eq!(session.library().items(query, 2).await.unwrap().len(), 1);
        assert!(jellyfin.requests(path).await[0].url.query().unwrap().starts_with(param), "{path}");
    }
}

#[tokio::test]
async fn a_new_answer_is_not_asked_for_again() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/UserItems/Resume", json(EPISODE)).await;
    let tv = Tv::new();
    let library = jellyfin.open(&tv.start()).await.library();
    assert_eq!(library.cached_items(Query::ContinueWatching, 20).await, None);

    let first = library.items(Query::ContinueWatching, 20).await.unwrap();
    let second = library.items(Query::ContinueWatching, 20).await.unwrap();

    assert_eq!(first, second);
    assert_eq!(library.cached_items(Query::ContinueWatching, 20).await, Some(first));
    assert_eq!(library.cached_items(Query::ContinueWatching, 10).await, None);
    assert_eq!(jellyfin.requests("/UserItems/Resume").await.len(), 1);
}

#[tokio::test]
async fn a_mark_wakes_the_open_pages() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/UserItems/Resume", json(EPISODE)).await;
    jellyfin.answer("POST", "/UserPlayedItems/e8", json("{}")).await;
    let session = jellyfin.open(&Tv::new().start()).await;
    let library = session.library();
    library.items(Query::ContinueWatching, 20).await.unwrap();

    let version = library.version();
    let (_, marked) =
        join(library.wait_for_change(version), session.marks().set(ItemId("e8".into()), Mark::Watched(true))).await;

    marked.unwrap();
    library.items(Query::ContinueWatching, 20).await.unwrap();
    assert_eq!(jellyfin.requests("/UserItems/Resume").await.len(), 2);
}

/// Another device, where a position waits for the server, sees by the date that the mark is newer
#[tokio::test]
async fn a_mark_as_watched_says_when_by_the_clock_of_the_server() {
    let jellyfin = Jellyfin::start().await;
    let answer = json(EPISODE).insert_header("Date", "Mon, 12 Jan 2070 13:46:40 GMT");
    jellyfin.answer("GET", "/UserItems/Resume", answer).await;
    jellyfin.answer("POST", "/UserPlayedItems/e8", json("{}")).await;
    jellyfin.answer("DELETE", "/UserPlayedItems/e8", json("{}")).await;
    let session = jellyfin.open(&Tv::new().start()).await;
    session.library().items(Query::ContinueWatching, 20).await.unwrap();

    session.marks().set(ItemId("e8".into()), Mark::Watched(true)).await.unwrap();
    session.marks().set(ItemId("e8".into()), Mark::Watched(false)).await.unwrap();

    let marks = jellyfin.requests("/UserPlayedItems/e8").await;
    let dates: Vec<_> =
        marks.iter().map(|mark| mark.url.query_pairs().next().map(|(_, date)| date.to_string())).collect();
    assert!(dates[0].as_ref().unwrap().starts_with("2070-01-12T13:46:4"), "{dates:?}");
    assert_eq!(dates[1], None);
}

#[tokio::test]
async fn a_mark_that_was_refused_changes_nothing() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("DELETE", "/UserFavoriteItems/e8", ResponseTemplate::new(500)).await;
    let session = jellyfin.open(&Tv::new().start()).await;
    let library = session.library();

    let refused = session.marks().set(ItemId("e8".into()), Mark::Favorite(false)).await;

    assert!(matches!(refused, Err(Error::Server { .. })));
    assert_eq!(library.wait_for_change(library.version()).now_or_never(), None);
}

#[tokio::test]
async fn a_mark_finishes_when_the_page_closes() {
    stop_everywhere(
        async || {
            let jellyfin = Jellyfin::start().await;
            jellyfin.answer("POST", "/UserPlayedItems/e8", json("{}")).await;
            let session = jellyfin.open(&Tv::new().start()).await;
            (jellyfin, session)
        },
        |(_, session)| {
            let marks = session.marks();
            async move { marks.set(ItemId("e8".into()), Mark::Watched(true)).await }
        },
        async |(jellyfin, session)| {
            session.library().wait_for_change(0).await;
            assert_eq!(jellyfin.requests("/UserPlayedItems/e8").await.len(), 1);
        },
    )
    .await;
}

#[tokio::test]
async fn details_have_the_people_too() {
    let jellyfin = Jellyfin::start().await;
    let answer = r#"{"Name":"Harbor","Id":"m1","Type":"Movie","People":[{"Name":"Ana","Id":"p1","Role":"","Type":"Director","PrimaryImageTag":"9a"},{"Name":"Ben","Id":"p2","Role":"The captain","Type":"Actor"}]}"#;
    jellyfin.answer("GET", "/Items/m1", json(answer)).await;
    let library = jellyfin.open(&Tv::new().start()).await.library();

    let details = library.details(ItemId("m1".into())).await.unwrap();

    assert_eq!(details.item.name, "Harbor");
    assert_eq!(details.people[0].image, image("Items/p1/Images/Primary?tag=9a"));
    assert_eq!((&details.people[0].role, details.people[1].role.as_deref()), (&None, Some("The captain")));
}

#[tokio::test]
async fn a_user_who_is_signed_out_has_to_sign_in() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/UserItems/Resume", ResponseTemplate::new(401)).await;
    let session = jellyfin.open(&Tv::new().start()).await;

    let answer = session.library().items(Query::ContinueWatching, 20).await;

    assert!(matches!(answer, Err(Error::Unauthorized { .. })));
}

#[tokio::test]
async fn a_picture_comes_from_the_address_that_works() {
    let jellyfin = Jellyfin::start().await;
    let tv = Tv::new();
    let client = tv.start();
    let server = jellyfin.add_to(&client).await;

    let url = client.images().url(image("Items/s1/Images/Logo?tag=b2").unwrap(), 241).await.unwrap();

    let address = &server.addresses[0];
    assert_eq!(url, format!("{address}/Items/s1/Images/Logo?tag=b2&format=webp&maxWidth=241"));
}

const MOVIES: &str = r#"{"Items":[{"Name":"Up","Id":"m1","Type":"Movie"}],"TotalRecordCount":0}"#;

fn movies() -> Filter {
    Filter { kinds: vec![Kind::Movie], ..Filter::default() }
}

/// Such as a proxy, whose way to the server is down
#[tokio::test]
async fn an_address_without_the_server_behind_it_is_given_up() {
    let (public, home) = (Jellyfin::start().await, Jellyfin::start().await);
    home.answer("GET", "/Items", json(EMPTY)).await;
    let tv = Tv::new();
    let client = tv.start();
    let session = public.open(&client).await;
    home.add_to(&client).await;

    let down = Mock::given(any()).respond_with(ResponseTemplate::new(502));
    down.with_priority(1).mount(&public.0).await;
    let list = async || session.library().items(Query::Items(Filter::default()), 20).await;

    assert!(matches!(list().await, Err(Error::Server { .. })), "it is not repeated: the server may have seen it");
    assert_eq!(list().await, Ok(vec![]), "the next one finds the other address");
}

#[tokio::test]
async fn a_filter_can_be_counted() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(r#"{"Items":[],"TotalRecordCount":1234}"#)).await;
    let session = jellyfin.open(&Tv::new().start()).await;

    assert_eq!(session.library().count(movies()).await.unwrap(), 1234);

    let request = &jellyfin.requests("/Items").await[0];
    let params: Vec<_> = request.url.query_pairs().map(|(name, value)| format!("{name}={value}")).collect();
    assert!(params.contains(&"limit=0".into()) && params.contains(&"enableTotalRecordCount=true".into()));
}

#[tokio::test]
async fn genres_are_those_of_one_kind() {
    let jellyfin = Jellyfin::start().await;
    jellyfin
        .answer("GET", "/Genres", json(r#"{"Items":[{"Name":"Crime","Id":"g1"},{"Name":"Drama","Id":"g2"}]}"#))
        .await;
    let session = jellyfin.open(&Tv::new().start()).await;

    assert_eq!(session.library().genres(Kind::Series).await.unwrap(), ["Crime", "Drama"]);

    let request = &jellyfin.requests("/Genres").await[0];
    assert!(request.url.query_pairs().any(|(name, value)| name == "includeItemTypes" && value == "Series"));
}

#[tokio::test]
async fn the_intro_is_what_the_server_marked() {
    let jellyfin = Jellyfin::start().await;
    let marked = r#"{"Items":[{"Id":"m1","ItemId":"e8","Type":"Intro","StartTicks":601230000,"EndTicks":905000000}],"TotalRecordCount":1,"StartIndex":0}"#;
    jellyfin.answer("GET", "/MediaSegments/e8", json(marked)).await;
    jellyfin.answer("GET", "/MediaSegments/e9", json(EMPTY)).await;
    let session = jellyfin.open(&Tv::new().start()).await;

    assert_eq!(
        session.intro("e8".into()).await.unwrap(),
        Some(Intro { start: Duration::from_millis(60_123), end: Duration::from_millis(90_500) })
    );
    assert_eq!(session.intro("e9".into()).await.unwrap(), None);

    let request = &jellyfin.requests("/MediaSegments/e8").await[0];
    assert!(request.url.query_pairs().any(|(name, value)| name == "includeSegmentTypes" && value == "Intro"));
}

#[tokio::test]
async fn answers_are_still_there_after_a_restart_but_out_of_date() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(MOVIES)).await;
    let tv = Tv::new();
    let found = jellyfin.open(&tv.start()).await.library().items(Query::Items(movies()), 20).await.unwrap();

    let client = tv.start();
    let account = client.accounts().saved().await.unwrap().remove(0);
    let library = client.open_session(account.id).library();

    assert_eq!(library.cached_items(Query::Items(movies()), 20).await, Some(found));
    library.items(Query::Items(movies()), 20).await.unwrap();
    assert_eq!(jellyfin.requests("/Items").await.len(), 2);
}

#[tokio::test]
async fn signing_out_deletes_the_answers() {
    let jellyfin = Jellyfin::start().await;
    jellyfin.answer("GET", "/Items", json(MOVIES)).await;
    let tv = Tv::new();
    let client = tv.start();
    jellyfin.open(&client).await.library().items(Query::Items(movies()), 20).await.unwrap();

    let account = client.accounts().saved().await.unwrap().remove(0);
    client.accounts().sign_out(account.id).await.unwrap();

    let library = jellyfin.open(&tv.start()).await.library();
    assert_eq!(library.cached_items(Query::Items(movies()), 20).await, None);
}
