# Rust core: caching

**Read when:** changing `cache`, or how a page gets stored data and later changes.
**Covers:** what is stored, when it is out of date, where it is kept, and how open pages learn about changes.
**The core as a whole:** [structure.md](structure.md).

The core stores every answer the server gives, so a page can show the stored one at once and the new one after it. Every rule about cached data lives in the core: what is stored, when it is out of date, and what a change affects.

```text
pages  →  WithSavedStops  →  WithCaching  →  Cache     stores, and never asks the server
                                          →  Source    asks the server, and never stores (jellyfin::Library)
```

[`WithSavedStops`](playback.md#where-the-user-left) shows where the user left a video that the server does not know about yet. It is in front, so the cache only ever holds what the server said.

A server cannot say what is stored, so [`Source`](server-data.md#library) stays as it is, and a second trait adds what needs a cache. Both are in `library/library.rs`. Pages use this one, which has the methods of both:

```rust
/// A source that also remembers its answers, and knows when they changed
#[async_trait]
pub trait Cached: Source {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>>;
    async fn cached_count(&self, filter: &Filter) -> Option<u32>;
    async fn cached_genres(&self, kind: Kind) -> Option<Vec<String>>;
    async fn cached_details(&self, item_id: &ItemId) -> Option<Details>;
    fn version(&self) -> u64;
    async fn wait_for_change(&self, since_version: u64);
}
```

`WithCaching`, in `library/cache.rs`, is a [decorator](../code-guide.md#decorators): it takes any `Source` and adds the cache, which makes it a `Cached`. Rust wants the methods of each trait in their own block, so it has two. The first asks the server when it has to:

```rust
pub struct WithCaching {
    source: Arc<dyn Source>,
    cache: Arc<Cache>,
}

impl WithCaching {
    /// The stored answer when it is new enough, or else what the server says to `fetch`
    async fn get_or_fetch<K: Key>(
        &self,
        key: &K,
        fetch: impl Future<Output = Result<K::Value, Error>> + Send,
    ) -> Result<K::Value, Error> {
        if let Some(answer) = self.cache.get_fresh(key).await {
            return Ok(answer);
        }

        let version = self.cache.version();
        let answer = fetch.await?;
        self.cache.put(key, &answer, version).await;
        Ok(answer)
    }
}

#[async_trait]
impl Source for WithCaching {
    async fn items(&self, query: &Query, limit: u32) -> Result<Vec<Item>, Error> {
        self.get_or_fetch(&List { query, limit }, self.source.items(query, limit)).await
    }

    async fn mark(&self, item_id: &ItemId, mark: Mark) -> Result<(), Error> {
        self.source.mark(item_id, mark).await?;
        self.cache.invalidate();
        Ok(())
    }

    // count, genres and details are written like items, each with its own key.
    // intro only asks the source: the player needs the server anyway
}
```

The second only passes on to the cache:

```rust
#[async_trait]
impl Cached for WithCaching {
    async fn cached_items(&self, query: &Query, limit: u32) -> Option<Vec<Item>> {
        self.cache.get(&List { query, limit }).await
    }

    // cached_count, cached_genres and cached_details are the same with their keys

    fn version(&self) -> u64 {
        self.cache.version()
    }

    async fn wait_for_change(&self, since_version: u64) {
        self.cache.wait_for_change(since_version).await
    }
}
```

What pages get from it:

| Call | Returns |
| --- | --- |
| `cached_items(query, limit)`, `cached_count(filter)`, `cached_genres(kind)`, `cached_details(item_id)` | The stored answer, or nothing. Never asks the server |
| `items(query, limit)`, `count(filter)`, `genres(kind)`, `details(item_id)` | The server's answer, which the core also stores. If the stored copy is less than 30 seconds old (provisional) and not out of date, that copy, without asking the server |

- **Plain calls, no observer.** Each platform combines them in its own idiom: a `Flow` in [Kotlin](../android-shared/structure.md#core-library), a `Feed` on the [desktop](../desktop-ui/structure.md#loading-data).
- **One cache for everything.** The module `cache` does not know what an item is. A small trait, `Key`, says what is stored under what: a `Vec<Item>` under a `List` (a query and its limit), `Details` under an `ItemId`, and so on.
- **Kept in a [`Store`](#storage),** which survives a restart, so the first page after a cold start has data to show.
- **Kept per user,** and deleted when that user [signs out](servers.md#signing-in).
- **Any change makes every stored answer out of date.** `invalidate()` does this, for the user's own [marks](server-data.md#user-changes), a [stop](playback.md#where-the-user-left) that is saved or has arrived, a change the server reports over the WebSocket (`UserDataChanged`, `LibraryChanged`), and each time the WebSocket connects again, since changes reported during the gap are lost. The core never works out which pages a change affects. Only the pages on screen are asked for again; the others wait until they are opened.
- **`invalidate()` is a method of `Cache`,** not of either library trait, so a page cannot call it. `WithCaching` calls it after a mark. The WebSocket and `SavedStops` do not know the cache: `client` gives them a function to call when something changed, and that function is `invalidate()`.
- **Out of date does not mean deleted.** A page still shows its stored copy first, then the server's answer.
- **After a restart everything stored is out of date,** so this is kept in memory only.

## Storage

Where stored answers are kept is an interface, so it can be swapped in the wiring. It holds text under a name, and knows nothing about items or about what is out of date; those rules are written once, on top of it, in `Cache`.

```rust
#[async_trait]
pub trait Store: Send + Sync {
    async fn get(&self, key: &str) -> Option<String>;
    async fn put(&self, key: &str, value: &str);
    async fn clear(&self);
}
```

| Implementation | Keeps data |
| --- | --- |
| `SqliteStore` | On disk, in `cache.db`. The default |
| `MemoryStore` | Until the app closes. Used in tests |
| `Stacked` | In a list of other stores. Reads ask each in order and fill the ones before the first that answers; writes go to all of them |

```rust
Stacked(vec![memory, sqlite])   // fastest first
```

- **One store per account.** It sees only that account's answers, so `clear()` deletes those and no others. `client` gives the function that creates one, a `StoreFactory`, to the session and to `account`, which can then clear the answers of a user whose session is not open.
- **Each store limits its own size** and removes its oldest answers. SQLite keeps 16 MB of text for each account (provisional).
- **A store that fails acts as if it were empty.** It logs the error, and the page comes from the server.
- **`Cache` turns values into text and back,** as JSON. A stored copy it cannot read acts as if it were missing.
- **SQLite alone comes first.** Memory goes in front of it only if a measurement on the TV shows SQLite is too slow.

## Live changes

The cache counts changes with one counter, tokio's `watch`; `invalidate()` adds one to it, which also wakes the open pages. `version()` returns the count, and `wait_for_change(since_version)` waits until it is higher. An open page then reads again, so a feed is one loop:

```text
repeat:  version() → cached_items(query, limit) → items(query, limit) → wait_for_change(that version)
```

The user's own changes and changes from other devices reach a page the same way.

- **Out of date means the count has moved on** since the server was asked. The cache remembers that count for each stored answer, so an answer needs no version of its own.
- **Waiting holds no thread.**
- **The count is read first,** by the loop and by the cache, so a change while a page is loading makes `wait_for_change` return at once and is never missed.
- **Storing an answer is not a change,** so two pages showing the same list cannot wake each other forever.
- **An error ends the feed.** The page keeps what it shows; retrying is a reload. The page still waits for the next change, and then reloads too. Without a server it could otherwise never show where the user [just left a film](playback.md#where-the-user-left).
- **Only the visible page listens.** Hiding a page stops its feeds; showing it loads again.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Cache in the core, read with a plain call, kept behind a `Store` interface | Cache rules written once, whatever keeps the data; a cold start shows data before the server answers; no observers cross into Kotlin | A cached page is still copied from Rust to Kotlin; a new cache format empties the cache once |
| Asking the server and storing are separate, joined by `WithCaching` | Each does one job and is tested alone; the cache can hold anything | `client::Library` repeats seven short methods for Kotlin |
| Any change makes every stored answer out of date | No rules for which answers a change affects, and none to get wrong | After a change, each list on screen is asked for again, and twice for the user's own marks, since Jellyfin reports those back too, and for a video that is left, when its stop is saved and when it has arrived |
| Pages wait for changes with a plain call and a version number | One mechanism for the user's changes and other devices; works for lists and items; no observer crosses into Kotlin | Each open list or item keeps one call waiting |
| Stored answers in their own database file | No migrations for the cache; a broken cache repairs itself | Two files; signing out deletes from both |
