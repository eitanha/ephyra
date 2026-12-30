# Rust core: server data

**Read when:** changing `library` or its Jellyfin part, or showing items on a page.
**Covers:** where the library comes from, the `Source` trait and how it is implemented for Jellyfin, how a page asks for items, what an item holds, big lists, and marking items as watched or favorite.
**The core as a whole:** [structure.md](structure.md).

The server is the source of truth.

## Library

Everything the app reads or marks goes through one trait, `Source`. It is defined in `library`, and knows nothing about HTTP:

```rust
/// Where the library comes from: finds items and marks them
#[async_trait]
pub trait Source: Send + Sync {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
    async fn count(&self, filter: &Filter) -> Result<u32, Error>;
    async fn genres(&self, kind: Kind) -> Result<Vec<String>, Error>;
    async fn details(&self, item_id: &ItemId) -> Result<Details, Error>;
    async fn intro(&self, version_id: &str) -> Result<Option<Intro>, Error>;
    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error>;
}
```

| Implementation | What it does |
| --- | --- |
| [`jellyfin::Library`](#asking-jellyfin), in `integrations/jellyfin/library/` | Asks the server, and stores nothing |
| [`WithCaching`](caching.md) | Takes any `Source` and remembers its answers |
| [`playback::WithSavedStops`](playback.md#where-the-user-left) | Takes what remembers its answers, and shows where the user left each video that the server does not know about yet. This is what pages use |

## Asking for items

A page says what it wants with a `Query`, which knows nothing about HTTP, and how many items it wants with a `limit`:

```rust
let movies = session.library().items(Query::Items(filter), 100).await?;    // Vec<Item>
```

```rust
pub enum Query {
    Items(Filter),
    ContinueWatching,                                         // movies and episodes that were started, the last one first
    History,                                                  // those that were watched or started, the last one first
    NextUp { series_id: Option<ItemId> },                     // every series that was started, or only this one
    EpisodesAround { series_id: ItemId, episode_id: ItemId }, // the one before it, itself and the one after it, also of other seasons
    Similar { item_id: ItemId },                              // "More like this"
}

pub struct Filter {
    pub ids: Vec<ItemId>,           // only these. Empty means any
    pub kinds: Vec<Kind>,           // Movie, Series, Season, Episode. Empty means any
    pub parent_id: Option<ItemId>,  // only what is inside this series, season or library
    pub genre: Option<String>,
    pub favorite: Option<bool>,
    pub watched: Option<bool>,
    pub search: Option<String>,
    pub sort: Sort,
}
```

Seasons and episodes are asked for with their parent. Sorted by name, they come in the right order, with the specials first:

```rust
Filter { kinds: vec![Kind::Season], parent_id: Some(series.id), ..Filter::default() }
Filter { kinds: vec![Kind::Episode], parent_id: Some(season.id), ..Filter::default() }
```

| `Sort` | Order |
| --- | --- |
| `Name` | As Jellyfin sorts names. The default |
| `Year` | The newest year first, and by name within a year |
| `Added` | The newest first. A series is as new as its newest episode |

### Items and details

An `Item` is what a list shows. `Details` is what an item's own page shows, and contains the `Item`:

```rust
pub struct Item {
    pub id: ItemId,
    pub kind: Kind,
    pub name: String,
    pub overview: Option<String>,
    pub year: Option<u32>,
    pub last_year: Option<u32>,        // of a series that has ended
    pub rating: Option<String>,        // for whom it is, such as "TV-MA"
    pub genres: Vec<String>,           // an episode often has none of its own
    pub season_count: Option<u32>,     // in a series, with its specials
    pub duration: Option<Duration>,

    pub poster: Option<Image>,         // tall. An episode shows its series'
    pub backdrop: Option<Image>,       // wide. An episode shows its own picture, or its series' backdrop
    pub logo: Option<Image>,           // the name as a picture. An episode shows its series'

    pub series_name: Option<String>,   // for "Harbor Street, S2 E4"
    pub series_id: Option<ItemId>,
    pub season_id: Option<ItemId>,
    pub season_number: Option<u32>,
    pub episode_number: Option<u32>,

    pub watched: bool,
    pub unwatched_count: Option<u32>,  // episodes left in a series or season
    pub favorite: bool,
    pub position: Duration,            // where the user stopped
    pub last_played: Option<SystemTime>,  // on any device, by the clock of the server
}

pub struct Details {
    pub item: Item,
    pub score: Option<f32>,            // what viewers think of it, out of 10
    pub critic_score: Option<f32>,     // what critics think of it, in percent
    pub release_date: Option<String>,  // the day, such as "2013-08-11"
    pub added_date: Option<String>,    // the day it came to the server
    pub airing: Option<Airing>,        // of a series: whether more is coming, or the day it ended
    pub episode_count: Option<u32>,    // in a series
    pub studios: Vec<String>,          // for a series, its network
    pub tags: Vec<String>,
    pub people: Vec<Person>,           // each once, with everything they did
    pub chapters: Vec<Chapter>,        // a name, where it starts, and a picture
    pub extras: Vec<Extra>,            // trailers, interviews and the like, which play like any item
    pub versions: Vec<Version>,        // none for a series or a season
}

/// One file of an item. Most have one. Another can be a different cut or quality
pub struct Version {
    pub id: String,
    pub name: String,
    pub container: Option<String>,          // the kind of file, such as "mkv"
    pub size: Option<u64>,                  // in bytes
    pub bitrate: Option<u32>,
    pub video: Option<VideoTrack>,          // its size, codec, range, frame rate and bitrate
    pub audio: Vec<AudioTrack>,             // each with its number, language, codec and channels
    pub subtitles: Vec<SubtitleTrack>,      // each with its number, language, codec, and whether it is forced or external
    pub default_audio: Option<u32>,         // what plays when the user chooses nothing, from their account's preferences
    pub default_subtitles: Option<u32>,
}
```

- **Two types, because Jellyfin leaves things out of lists,** such as the cast. With one type, a page could not tell "none" from "not asked for".
- **A track has the number the server gives it,** which [playback](playback.md#the-player) uses too. Codecs have the names ffmpeg gives them, such as `eac3`. Each platform turns those and the languages into text.
- **An extra is an item too,** of the kind `Extra`. Lists never have one, and it has no page. Its own `Details` are what the player asks for.
- **Where the intro is** is a question of its own, `intro(version_id)`, because it takes a request of its own and only the player needs it. The answer is where it starts and ends, or nothing when the server has not marked it. Each file has its own, since another cut can have another intro.
- **A field is added when a page needs it,** to `Item` only if lists show it. `last_played` is the exception: the core itself needs it, to know [whether a saved position still counts](playback.md#sending-it-later).

### Big lists

A big list grows from its start: the first 100 items, then the first 200, then 400, as the user scrolls. The UIs do this with `limit`: Android in [`PaginatedItems`](../android-shared/structure.md#big-lists), the desktop in [`MediaList`](../desktop-ui/structure.md#big-lists).

- **Not in separate parts.** If something is marked between loading items 1 to 100 and 101 to 200, everything after it moves by one place, so an item goes missing or shows twice.
- **A list as long as its `limit` may have more.** A shorter one is complete.
- **How long the whole list is** is a question of its own, `count(filter)`, so a list never waits until the server has counted.

## Asking Jellyfin

`jellyfin::Library` picks the [request](structure.md#requests-to-a-server) for each call, and turns Jellyfin's answer into the core's own types:

```rust
/// One user's library, as the server has it
pub struct Library {
    pub requests: Arc<Requests>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl Source for Library {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let (server_id, list) = self.send_with_server_id(items_request(query, limit)).await?;    // api::Items
        Ok(item::items(list, &server_id))
    }

    async fn details(&self, item_id: &ItemId) -> Result<Details, Error> {
        let (server_id, details) = self.send_with_server_id(api::items::details(&item_id.0)).await?;
        let extras = self.extras(item_id, &details).await?;
        let unknown = || Error::Server { detail: format!("{item_id} is of a kind we do not know") };
        details::details(details, extras, &server_id).ok_or_else(unknown)
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        let request = match mark {
            Mark::Watched(on) => api::items::set_played(&item_id.0, on),
            Mark::Favorite(on) => api::items::set_favorite(&item_id.0, on),
        };
        self.send(request).await
    }
}
```

| Call | Request |
| --- | --- |
| `items(Query::Items(filter), limit)` | `GET /Items`, with the filter after the `?` |
| `items(Query::ContinueWatching, limit)` | `GET /UserItems/Resume` |
| `items(Query::History, limit)` | `GET /Items`, movies and episodes, sorted by `DatePlayed` |
| `items(Query::NextUp { series_id }, limit)` | `GET /Shows/NextUp`, for one series with `seriesId` |
| `items(Query::EpisodesAround { series_id, episode_id }, limit)` | `GET /Shows/{series_id}/Episodes`, with `adjacentTo`, and `isMissing=false` |
| `items(Query::Similar { item_id }, limit)` | `GET /Items/{item_id}/Similar` |
| `count(filter)` | `GET /Items` with the same filter, `limit=0` and `enableTotalRecordCount=true` |
| `genres(kind)` | `GET /Genres`, only those that items of this kind have, by name |
| `details(item_id)` | `GET /Items/{item_id}`. Then `/Items/{item_id}/LocalTrailers` and `/Items/{item_id}/SpecialFeatures`, at the same time, but only when the first answer says there are any |
| `intro(version_id)` | `GET /MediaSegments/{version_id}`, with `includeSegmentTypes=Intro` |
| `mark(item_id, Mark::Watched(on))` | `POST /UserPlayedItems/{item_id}` with `datePlayed`, or `DELETE` |
| `mark(item_id, Mark::Favorite(on))` | `POST` or `DELETE /UserFavoriteItems/{item_id}` |

`items_request` says where each list comes from:

```rust
fn items_request(query: &Query, limit: u32) -> Request<api::Items> {
    // Every list also gets the limit, the fields and the kinds of picture
    let with = |params: Params| params.into_iter().chain(common).collect();

    match query {
        Query::Items(filter) => api::items::items(with(filter_params(filter))),
        Query::ContinueWatching => api::items::resume(with(vec![("includeItemTypes", "Movie,Episode".into())])),
        Query::Similar { item_id } => api::items::similar(&item_id.0, with(Vec::new())),
        // and the others
    }
}
```

- **`Requests` sends the requests of everything in `integrations/jellyfin/`.** It adds the server's address and the token, turns what went wrong into an [`Error`](errors.md), and logs it. A request that could not connect is [sent once more](errors.md#retries).
- **`Credentials` say whose library it is:** the server and the token of one account, [read once](structure.md#client-and-session).
- **`api::Items` and `api::ItemDetails` are Jellyfin's shapes.** `item.rs`, `details.rs` and `version.rs`, beside `Library`, turn them into ours, each into the types of the file with that name in `library/`. Pictures need to know their server.
- **Kinds the app has no page for are not asked for,** such as home videos and collections. So a filter without kinds means the four in `Kind`. When a server sends another kind anyway, such as a Live TV programme among similar movies, the list leaves it out.
- **Movies in a collection are listed one by one.** An administrator can choose to group them, and then Jellyfin answers with the collection in their place, unless the request says no.
- **Episodes without a file are left out.** A server can know about episodes that nobody has downloaded yet. A list of seasons does not leave them out, since Jellyfin counts a season without a folder of its own as one of those, although its episodes have files.
- **A new page is usually a new `Filter`.** A list that Jellyfin serves from another address is a new `Query` variant, one line in `items_request`, and one function in `api/items.rs`.
- **The order is always sent.** Without one, Jellyfin 10.10 returns items in no clear order.
- **Continue watching asks for movies and episodes only.** Otherwise Jellyfin 12.4 also returns whole series and seasons.
- **Next up for every series** has only those that the user has started, and does not say when. `History` gives the order.
- **Next up for one series** is the episode to go on with: the one that was started, or the first one that is not watched. A series that is watched to the end has none.
- **Jellyfin marks no intros by itself.** A plugin does, such as Chapter Segments Provider or Intro Skipper. Servers older than 10.10 do not know the address, and answer with `NotFound`.
- **A list does not ask for the total,** which saves the server from counting.

## User changes

```rust
session.library().mark(item.id, Mark::Watched(true)).await?;    // or Mark::Favorite(true)
```

- **A [command](calls.md#calls-that-stop):** it finishes even if the page closes, because `client::Library` spawns it:

```rust
pub async fn mark(&self, item_id: ItemId, mark: Mark) -> Result<(), Error> {
    let library = self.inner.clone();
    self.runtime.run_command(async move { library.mark(&item_id, mark).await }).await
}
```

- **A mark as watched or unwatched** first waits for a [stop](playback.md#where-the-user-left) that is still to be saved or on its way, and then deletes the position that is saved for the item.
- **A mark as watched says when,** with `datePlayed` by the clock of the server, as Jellyfin's own web app does. Otherwise something that was played before keeps its old date, and another device cannot tell that the mark is newer than a [position that waits there](playback.md#sending-it-later). So the item moves to the front of `History`, and Jellyfin counts it as played once more. For a series or season that goes for each episode.
- **Accepted:** every stored answer is out of date, so the open pages ask again and show the mark. Lists the server works out from it, such as Continue watching and Next up, follow in the same way.
- **Rejected or unreachable:** nothing changes, and the call returns the `Error`. No offline queue for marks.
- **Showing a mark before the server answers** can be added later as a decorator around `Cached`, without changing the pages or the platforms.
- **Playback position:** a failed progress report is replaced by the next one; the final stop report is [saved on the device](playback.md#where-the-user-left) until the server has it, so the resume point is not lost.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| A big list grows from its start instead of loading in parts | No missing or repeated items, no parts to join, and one kind of call | Scrolling to the end of 2,000 films loads about 2.5 times as much data; a change after scrolling far asks for the whole loaded list again |
| Marks show once the server accepts them | Pages only ever show what the server said; nothing to undo | A short delay after a press, until a decorator is added |
| No offline queue for marks. Only [where the user left a video](playback.md#where-the-user-left) is kept until the server has it | No sync conflicts between marks | Marks made without a connection fail |
