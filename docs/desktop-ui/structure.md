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
| `Library` | Combines the core's [`cached` and `find`](../core/structure.md#caching) into a `Feed`: the stored page, then the server's answer if it differs |
| `Feed` | Values that arrive over time. `receive` awaits them on the core's async workers and calls a function with each one. Knows nothing about Qt, so it is tested without it |
| `Load` | A running load, returned by `receive`. Dropping it stops the load |
| `on_ui` | One shared function. Turns a `QObject`'s method into one any thread can call: it runs on the GUI thread, through CXX-Qt's `queue`, and does nothing if the object is gone |
| `Items` | A `QAbstractListModel` that loads itself from its properties, which mirror the core's `Query`, and exposes `loading` and `error` |

```qml
Items { id: movies; library: app.library; kind: "Movie"; sort: "DateAdded" }

GridView { model: movies }
BusyIndicator { running: movies.loading }
```

```rust
let load = self.library.find(query).receive(on_ui(self.qt_thread(), Self::show));
self.rust_mut().load = Some(load);   // replaces, and so stops, the previous load
```

- **One type per kind of data, not per page.** A page is QML that declares the types it needs. Only a page with logic of its own, such as the player or sign-in, gets its own `QObject`.
- **One load at a time per object.** A new load replaces the previous one, so an old answer never overwrites a newer one. Destroying the object stops its load.
- **Property changes made together start one load.** The object queues the load, so it starts after QML has set every property.
- **Only changed rows are updated,** so an answer that changes one item redraws one row and keeps the scroll position.
- **Fields QML can see are changed through their generated setter,** which notifies QML. `rust_mut()` does not, so it is only for private fields.

## Window and player

The UI owns the window; the [player](../desktop-player/structure.md) owns the [video output](../desktop-player/structure.md#video-output). The UI never calls libmpv.

- **The UI draws** everything the user clicks: menus, seek bar, buttons, track picker. The player draws video and subtitles.
- **One player page.** `PlayerPage.qml` always holds a video item under the controls: empty and transparent when the player uses a native surface, drawing frames when it uses a render context.
- **Choosing the output.** Fixed at build time on macOS and Windows. On Linux, chosen at start-up from the windowing system Qt reports (Wayland or X11), before the window opens, since a render context needs Qt set to OpenGL first.

1. **Start-up:** the UI picks the output, creates the Qt window, creates the player with that output (a native surface gets the window's native handle), and hands the player to the core as its `PlayerBackend`.
2. **Opening the player page:** the UI shows `PlayerPage.qml` and tells the player to show its output; the core calls `load(plan)` and mpv starts drawing.
3. **While playing:** pause, play and seek go from QML through `ephyra-desktop` straight to the player; mpv's events go to the core, and `ephyra-desktop` passes position and state to QML.
4. **Leaving the page:** the player hides its output; the opaque QML screens are back on top.
5. **Resize and fullscreen:** a native surface follows its parent window, or the UI tells it the new size; a render context draws at the video item's size.

## Images

- QML `Image` with `sourceSize` set to the drawn size, so it decodes small. Compressed files go in Qt's network disk cache, with a size limit set after measuring.
- Qt's network access manager is set up with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any.
- Provisional limit, to adjust after measuring: at most two full-screen backdrops in memory.

## Platform duties

- **Logging:** Qt's message handler (`qInstallMessageHandler`) forwards Qt and QML messages (`qWarning`, `console.log`) to [the core's log](../core/structure.md#logging).
- **Access token:** the OS keychain, behind the core's `SecretStore` trait.
- **Device-only settings:** `QSettings`.
- **Network changes:** the UI tells the core.
- Recent macOS versions ask the user for permission to reach the local network; server discovery and home addresses need it.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Qt 6 + QML | Native speed, no web engine | CXX-Qt is pre-1.0 |
| Reusable types that load themselves, one per kind of data | A new page needs no Rust; loading and cancelling written once | Each `Query` field QML uses is repeated as a property; QML hands `Items` the library as a raw pointer, which takes one `unsafe` |
| Qt linked dynamically under LGPLv3 | No commercial Qt license | GPL-only Qt modules excluded |

## Not decided yet

- The list of screens and how they connect.
