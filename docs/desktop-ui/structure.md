# Desktop UI: structure

**Read when:** changing anything in `desktop/ui/`, or how the window and the player fit together.
**Covers:** the window and entry point, how pages load data, the player page, and images, logging and storage on desktop.
**Project overview:** [structure.md](../structure.md). **Contracts it uses:** [Rust core](../core/structure.md), [Desktop player](../desktop-player/structure.md).

| Part | Language | Does |
| --- | --- | --- |
| `qml/` | QML | The screens, including `PlayerPage.qml` |
| `ephyra-desktop` | Rust (CXX-Qt) | The desktop's [view models](../structure.md#screen-logic): `QObject`s that [load data](#loading-data) from the core and expose it to QML. Also converts core types to Qt types |
| `main.cpp` | C++ | The entry point; creates the Qt window |

QML and the entry point reach the core only through `ephyra-desktop`.

## Loading data

QML pages declare the data they show. Loading, cancelling and reaching the GUI thread are written once, in Rust.

| Part | Does |
| --- | --- |
| [`Library`](#library) | Wraps the core's library, as [Kotlin's does](../android-shared/structure.md#core-library): `find`, `details` and `mark`. The first two return a `Feed` |
| `Feed` | Values that arrive over time, until an error ends it. `receive` awaits them on the core's [async workers](../core/structure.md#runtime-and-threads), through `client.runtime()`, and calls a function with each one that differs from the one before. Knows nothing about Qt, so it is tested without it |
| `Load` | A running load, returned by `receive`. Dropping it stops the load |
| `on_ui` | One shared function. Turns a `QObject`'s method into one any thread can call: it runs on the GUI thread, through CXX-Qt's `queue`, and does nothing if the object is gone |
| `Reload` | A trait with one method, `reload()`. [Automatic](#reloading) for types with a feed and a loader |
| `Rows<T>` | The rows of a list: the steps from the old ones to the new, and the fields QML reads |

The types QML uses, each named for what it holds:

| Type | Holds |
| --- | --- |
| `MediaList` | Movies, series, seasons, episodes. Its properties mirror the core's [`Query`](../core/structure.md#asking-for-items) |
| `MediaDetails` | One item's [`Details`](../core/structure.md#items-and-details) |
| `UserList` | The users to pick from at sign-in |
| `ServerList` | Known and discovered servers |

Each exposes `loading` and `error`, and has an `active` property that QML ties to whether the page is visible. While it is false, `feed()` returns nothing, so the load stops; setting it to true reloads.

```qml
MediaList { id: movies; library: app.library; kind: "Movie"; sort: "DateAdded" }

GridView { model: movies }
BusyIndicator { running: movies.loading }
```

- **One type per kind of data, not per page.** A new type is needed only when the fields differ. A page is QML that declares the types it needs. Only a page with logic of its own, such as the player or sign-in, gets its own `QObject`.
- **Fields QML can see are changed through their generated setter,** which notifies QML. `rust_mut()` does not, so it is only for private fields.

### Library

```rust
pub struct Library {
    core: Arc<client::Library>,
    runtime: Handle,
}

impl Library {
    pub fn find(&self, query: Query, limit: u32) -> Feed<Vec<Item>> {
        let core = self.core.clone();

        Feed::new(self.runtime.clone(), try_stream! {
            loop {
                let version = core.version();

                if let Some(items) = core.cached(query.clone(), limit).await {
                    yield items;
                }
                yield core.find(query.clone(), limit).await?;

                core.wait_for_change(version).await;
            }
        })
    }

    // details is the same loop, with cached_details and details
    pub fn details(&self, id: ItemId) -> Feed<Details> { ... }

    pub async fn mark(&self, id: ItemId, mark: Mark) -> Result<(), Error> {
        self.core.mark(id, mark).await
    }
}
```

QML does not call `find` or `details`; it declares a `MediaList` or `MediaDetails`. It marks items on the `QObject` around this library:

```qml
onClicked: app.library.markWatched(movie.id, true)
```

The call returns at once. When the server has answered, the signal `marked(id, error)` says how it went, so a button can show that it is busy. `error` is empty if it worked.

### Reloading

Any type can implement `Reload`. A type that has both a feed and a loader gets it automatically:

| Trait | Implemented on | Says |
| --- | --- | --- |
| `Reload` | Any `QObject` | How to load again: `reload()` |
| `HasFeed` | The `QObject` | Where the data comes from, `feed()`, and how to put it on the page, `show(result)` |
| `HasLoader` | The plain Rust struct inside it | Where it keeps its running load: `loader()` |

```rust
impl<T> Reload for T
where
    T: HasFeed + Threading + CxxQtType<Rust: HasLoader + Unpin> + 'static,
{
    fn reload(self: Pin<&mut Self>) {
        // once QML has set every property:
        // self.feed()?.receive(on_ui(self.qt_thread(), Self::show)), kept in the loader
    }
}
```

`show` gets the value or the error:

```rust
fn show(mut self: Pin<&mut Self>, result: Result<Vec<Item>, Error>) {
    self.as_mut().set_loading(false);
    self.as_mut().set_error(kind(&result));

    if let Ok(items) = result {
        self.set_rows(items);
    }
}
```

`kind` gives the name of the [error's kind](../core/structure.md#errors), or nothing if there is no error. QML turns it into text.

A type without a loader implements `Reload` by hand.

- **After an error the page keeps what it shows.** The error goes away with the next answer.
- **One load at a time per object.** A new load replaces the previous one, so an old answer never overwrites a newer one. Destroying the object stops its load.
- **Property changes made together start one load.** The object queues the load, so it starts after QML has set every property.
- **Only changed rows are updated,** so an answer that changes one item redraws one row and keeps the scroll position. The `similar` crate compares the old and new rows by item id.

### Big lists

Qt's list and grid views ask their model for more by themselves near the end, through `canFetchMore` and `fetchMore`. `MediaList` answers by [asking for a longer list](../core/structure.md#big-lists):

```rust
fn can_fetch_more(&self, _: &QModelIndex) -> bool {
    self.rows.count() == self.limit
}

fn fetch_more(mut self: Pin<&mut Self>, _: &QModelIndex) {
    self.as_mut().rust_mut().limit *= 2;
    self.reload();
}
```

- **QML writes nothing for this.**
- **Changing what the list shows,** such as its kind, starts again at 100.

## Window and player

The UI owns the window; the [player](../desktop-player/structure.md) owns the [video output](../desktop-player/structure.md#video-output). The UI never calls libmpv.

- **The UI draws** everything the user clicks: menus, seek bar, buttons, track picker. The player draws video and subtitles.
- **One player page.** `PlayerPage.qml` always holds a video item under the controls: empty and transparent when the player uses a native surface, drawing frames when it uses a render context.
- **Choosing the output.** Fixed at build time on macOS and Windows. On Linux, chosen at start-up from the windowing system Qt reports (Wayland or X11), before the window opens, since a render context needs Qt set to OpenGL first.

1. **Start-up:** the UI picks the output, creates the Qt window, and creates the player with that output (a native surface gets the window's native handle).
2. **Opening the player page:** the UI shows `PlayerPage.qml`, tells the player to show its output, and calls [`session.play(item, player, ...)`](../core/structure.md#playback). The core calls `load` and mpv starts drawing.
3. **While playing:** pause, play and seek go from QML through `ephyra-desktop` straight to the player; mpv's events go to the core, and `ephyra-desktop` passes position and state to QML.
4. **Leaving the page:** the UI calls `playback.stop()`; the player hides its output; the opaque QML screens are back on top.
5. **Resize and fullscreen:** a native surface follows its parent window, or the UI tells it the new size; a render context draws at the video item's size.

## Images

- **Cached by `Image` and width,** not by address, so the cache survives [moving to another address](../core/structure.md#image-urls). Qt's disk cache uses the URL as its key, so the UI must leave the address out of that key.
- QML `Image` with `sourceSize` set to the drawn size, so it decodes small. Compressed files go in Qt's network disk cache, with a size limit set after measuring.
- Qt's network access manager is set up with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any.
- Provisional limit, to adjust after measuring: at most two full-screen backdrops in memory.

## Platform duties

- **Logging:** Qt's message handler (`qInstallMessageHandler`) forwards Qt and QML messages (`qWarning`, `console.log`) to [the core's log](../core/structure.md#logging).
- **Access token:** the OS keychain, behind the core's `SecretStore` trait.
- **App settings:** `QSettings`. It also keeps the [device id](../core/structure.md#device-id), a random one made on first start.
- **Network changes:** the UI calls the core's [`reconnect()`](../core/structure.md#client-and-session).
- Recent macOS versions ask the user for permission to reach the local network; server discovery and home addresses need it.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Qt 6 + QML | Native speed, no web engine | CXX-Qt is pre-1.0 |
| Reusable types that load themselves, one per kind of data | A new page needs no Rust; loading and cancelling written once | Each `Query` field QML uses is repeated as a property; QML hands each type the library as a raw pointer, which takes one `unsafe` |
| Qt linked dynamically under LGPLv3 | No commercial Qt license | GPL-only Qt modules excluded |

## Not decided yet

- The list of screens and how they connect.
