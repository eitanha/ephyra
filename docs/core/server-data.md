# Rust core: server data

**Read when:** changing `media` or `jellyfin`, or showing items on a page.
**Covers:** the `Library` trait and how it is implemented for Jellyfin, how a page asks for items, what an item holds, big lists, and marking items as watched or favorite.
**The core as a whole:** [structure.md](structure.md).

The server is the source of truth.

## Library

Everything the app reads or marks goes through one trait, `Library`. It is defined in `media`, and knows nothing about HTTP:

```rust
/// Finds and marks items
#[async_trait]
pub trait Library: Send + Sync {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error>;
    async fn details(&self, id: ItemId) -> Result<Details, Error>;
    async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error>;
}
```

| Implementation | What it does |
| --- | --- |
| [`ServerLibrary`](#asking-jellyfin), in `jellyfin` | Asks the server, and stores nothing |
| [`Cached`](caching.md) | Takes any `Library` and remembers its answers. This is what pages use |

## Asking for items

A page says what it wants with a `Query`, which knows nothing about HTTP, and how many items it wants with a `limit`:

```rust
let movies = session.library().find(Query::Items(filter), 100).await?;    // Vec<Item>
```

```rust
pub enum Query {
    Items(Filter),
    ContinueWatching,
    NextUp,
}

pub struct Filter {
    pub ids: Vec<ItemId>,         // only these. Empty means any
    pub kinds: Vec<Kind>,         // Movie, Series, Season, Episode. Empty means any
    pub parent: Option<ItemId>,   // only what is inside this series, season or library
    pub genre: Option<String>,
    pub favorite: Option<bool>,
    pub watched: Option<bool>,
    pub search: Option<String>,
    pub sort: Sort,
}
```

Seasons and episodes are asked for with their parent. Sorted by name, they come in the right order, with the specials first:

```rust
Filter { kinds: vec![Kind::Season], parent: Some(series.id), ..Filter::default() }
Filter { kinds: vec![Kind::Episode], parent: Some(season.id), ..Filter::default() }
```

| `Sort` | Order |
| --- | --- |
| `Name` | As Jellyfin sorts names. The default |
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
    pub last_year: Option<u32>,     // of a series that has ended
    pub rating: Option<String>,     // for whom it is, such as "TV-MA"
    pub genres: Vec<String>,        // an episode often has none of its own
    pub seasons: Option<u32>,       // in a series, with its specials
    pub length_ms: Option<u64>,

    pub poster: Option<Image>,      // tall. An episode shows its series'
    pub backdrop: Option<Image>,    // wide. An episode shows its own picture, or its series' backdrop
    pub logo: Option<Image>,        // the name as a picture. An episode shows its series'

    pub series: Option<String>,     // for "Harbor Street, S2 E4"
    pub series_id: Option<ItemId>,
    pub season: Option<u32>,
    pub episode: Option<u32>,

    pub watched: bool,
    pub unwatched: Option<u32>,     // episodes left in a series or season
    pub favorite: bool,
    pub position_ms: u64,
}

pub struct Details {
    pub item: Item,
    pub people: Vec<Person>,
}
```

- **Two types, because Jellyfin leaves things out of lists,** such as the cast. With one type, a page could not tell "none" from "not asked for".
- **A field is added when a page needs it,** to `Item` only if lists show it.

### Big lists

A big list grows from its start: the first 100 items, then the first 200, then 400, as the user scrolls. The UIs do this with `limit`: Android in [`GrowingList`](../android-shared/structure.md#big-lists), the desktop in [`MediaList`](../desktop-ui/structure.md#big-lists).

- **Not in separate parts.** If something is marked between loading items 1 to 100 and 101 to 200, everything after it moves by one place, so an item goes missing or shows twice.
- **A list as long as its `limit` may have more.** A shorter one is complete.

## Asking Jellyfin

`ServerLibrary` turns each call into one request, and the JSON it gets back into the core's own types:

```rust
/// One user's library, as the server has it
pub struct ServerLibrary {
    pub exchange: Arc<dyn Exchange>,
    pub credentials: Arc<dyn Credentials>,
}

#[async_trait]
impl Library for ServerLibrary {
    async fn find(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        let (path, params) = request(query, limit);
        let (server, answer) = self.send(Method::GET, path, params).await?;

        let list: ListJson = read(&answer)?;
        Ok(list.items.into_iter().map(|item| item.on(&server)).collect())
    }

    async fn details(&self, id: ItemId) -> Result<Details, Error> {
        let (server, answer) = self.send(Method::GET, &format!("/Items/{id}"), Vec::new()).await?;
        let details: DetailsJson = read(&answer)?;
        Ok(details.on(&server))
    }

    async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
        let (path, on) = match mark {
            Mark::Watched(on) => ("/UserPlayedItems", on),
            Mark::Favorite(on) => ("/UserFavoriteItems", on),
        };
        let method = if on { Method::POST } else { Method::DELETE };

        self.send(method, &format!("{path}/{id}"), Vec::new()).await?;
        Ok(())
    }
}
```

| Call | Request |
| --- | --- |
| `find(Query::Items(filter), limit)` | `GET /Items`, with the filter after the `?` |
| `find(Query::ContinueWatching, limit)` | `GET /UserItems/Resume` |
| `find(Query::NextUp, limit)` | `GET /Shows/NextUp` |
| `details(id)` | `GET /Items/{id}` |
| `mark(id, Mark::Watched(on))` | `POST` or `DELETE /UserPlayedItems/{id}` |
| `mark(id, Mark::Favorite(on))` | `POST` or `DELETE /UserFavoriteItems/{id}` |

`request` says where each list comes from:

```rust
fn request(query: &Query, limit: u32) -> (&'static str, Params) {
    let (path, own) = match query {
        Query::Items(filter) => ("/Items", items(filter)),
        Query::ContinueWatching => ("/UserItems/Resume", vec![("includeItemTypes", "Movie,Episode".into())]),
        Query::NextUp => ("/Shows/NextUp", Vec::new()),
    };
    // Every list also gets the limit, the fields and the kinds of picture
}
```

- **`Exchange` sends the requests of everything in `jellyfin`.** `Http` adds the server's address and the token, turns a failed answer into an [`Error`](errors.md), and [repeats a request](errors.md#retries) that could not connect. `Logged` around it logs what failed.
- **`Credentials` say whose library it is:** the server and the token of one account, [read once](structure.md#client-and-session).
- **`ListJson` and `DetailsJson` are Jellyfin's shapes,** private to `jellyfin`. `on(server)` turns them into ours; pictures need to know their server.
- **Kinds the app has no page for are not asked for,** such as home videos and collections. So a filter without kinds means the four in `Kind`.
- **A new page is usually a new `Filter`.** A list that Jellyfin serves from another address is a new `Query` variant and one line in `request`.
- **The order is always sent.** Without one, Jellyfin 10.10 returns items in no clear order.
- **Continue watching asks for movies and episodes only.** Otherwise Jellyfin 12.4 also returns whole series and seasons.
- **The total is not asked for,** which saves the server from counting.

## User changes

```rust
session.library().mark(item.id, Mark::Watched(true)).await?;    // or Mark::Favorite(true)
```

- **A [command](calls.md#calls-that-stop):** it finishes even if the page closes, because `client::Library` spawns it:

```rust
pub async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
    let library = self.inner.clone();
    self.runtime.spawn(async move { library.mark(id, mark).await }).await?
}
```

- **Accepted:** every stored answer is out of date, so the open pages ask again and show the mark. Lists the server works out from it, such as Continue watching and Next up, follow in the same way.
- **Rejected or unreachable:** nothing changes, and the call returns the `Error`. No offline queue.
- **Showing a mark before the server answers** can be added later as a decorator around `CachedLibrary`, without changing the pages or the platforms.
- **Playback position:** a failed progress report is replaced by the next one; the final stop report is retried, so the resume point is not lost.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| A big list grows from its start instead of loading in parts | No missing or repeated items, no parts to join, and one kind of call | Scrolling to the end of 2,000 films loads about 2.5 times as much data; a change after scrolling far asks for the whole loaded list again |
| Marks show once the server accepts them | Pages only ever show what the server said; nothing to undo | A short delay after a press, until a decorator is added |
| No offline queue | No sync conflicts | Changes made without a connection fail |
