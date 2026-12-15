# Jellyfin client architecture: Desktop bridge

*Dec 15, 2026*

The desktop bridge is the `jf-ffi-qt` crate: Rust view models exposed to QML through CXX-Qt, plus the desktop player backend that drives mpv. It is the only place where the Rust core meets Qt, so the QML stays free of logic and the C++ stays thin. It is one component of the [high-level structure](../structure.md), and its coding rules are in its [conventions.md](conventions.md), on top of the [common conventions](../common/conventions.md).

## What it owns

| Part | What it does |
| --- | --- |
| `Jf.Models` QML module | Registers every view model type with QML |
| Screen view models | One QObject per screen: session, home, library, details, search, settings |
| List models | `QAbstractListModel` subclasses over core lists, with fixed roles |
| `PlayerController` | The QML-facing player object, and the core's `PlayerBackend` for desktop |
| mpv client | Commands, properties and events on the mpv handle that the desktop glue creates |

It does not own windows, rendering or the mpv handle's lifetime. Those belong to the desktop glue, which owns the native video window.

## Threads

- **Qt thread:** every QObject lives here, and every property change and model signal is emitted here.
- **Core runtime:** the core's Tokio workers do all network, parsing and storage work.
- **Crossing back:** results come back through CXX-Qt's queued Qt-thread handle, never by touching a QObject from a worker.
- **mpv events:** mpv's wakeup callback only wakes a small reader task, which drains mpv events and forwards them to the core and to the Qt thread.

Nothing on the Qt thread waits on the network or on mpv.

## View models

- **Thin:** each view model subscribes to a core `watch` channel and turns the latest state into properties. Sorting, formatting and paging stay in the core.
- **Coalesced updates:** a burst of core updates becomes one property change per Qt frame at most.
- **List diffs:** list models apply the core's change sets as row inserts, moves and removes, never a full reset, so QML views keep scroll position and reuse delegates.
- **Cancellation:** leaving a screen drops its subscriptions, which cancels the core work behind them.

## List models

| Model | Rows | Roles |
| --- | --- | --- |
| `HomeModel` | Home rows, each holding its own item list model | title, kind, items |
| `LibraryModel` | Library items, paged | id, title, year, imageUrl, progress |
| `EpisodesModel` | Episodes of one season | id, index, title, imageUrl, progress |
| `SearchModel` | Search results | id, title, kind, imageUrl |

Image roles carry URLs already sized for the delegate, built by the core's image helper.

## Player

The desktop player is mpv running in its own native window, with the Qt UI composited on top of it (see the desktop glue doc). The bridge's part is the logic, not the pixels.

- **PlayerBackend:** `PlayerController` implements the core's `PlayerBackend` trait. The core's `PlaybackSession` decides what to play and how, and tells the backend to load, seek, pause and pick tracks.
- **Driving mpv:** through the libmpv client API on the handle the glue creates: `loadfile`, `seek`, `set_property` for pause, audio and subtitle tracks, and observed properties for position, duration, buffering and track lists.
- **No mpv input:** the glue starts mpv with its own key bindings, on-screen controller and on-screen display off, so all input arrives through QML and this controller.
- **Events to the core:** mpv events become `PlayerEvent`s, so progress reports and resume points work the same as on Android.
- **Events to QML:** position is exposed at a few updates a second, enough for the seek bar without waking QML every frame.
- **Renderer settings:** the bridge sets `vo=gpu-next` and hardware decoding (`hwdec=auto-safe`), with HDR passthrough where the display supports it. Users can override these in settings.

## Errors

Core errors arrive as `CoreError` values and become one `error` property per view model, holding a short message and whether retry makes sense. QML shows them; it never interprets error codes.

## Testing

- **Without Qt:** view model logic is plain Rust and is tested with the core's fake server from `jf-test-support`.
- **With Qt:** a small Qt test app loads each model in a headless `QQmlEngine` and checks the role values and change signals.
- **Player:** a fake `PlayerBackend` tests the controller's state machine; a real mpv test plays a short sample file in CI on Linux.

## Open questions

- Whether CXX-Qt's pre-1.0 changes need a pinned version per release.
- Which mpv settings to expose to users beyond quality, audio and subtitles.
