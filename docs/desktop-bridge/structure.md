# Desktop bridge: structure

**Read when:** before changing `core/crates/jf-ffi-qt`.
**Covers:** the QML module the bridge registers, screen QObjects, list models, threads, how core state and errors reach QML, and how the bridge drives mpv.
**Not here:** rules ([conventions.md](conventions.md)); call shapes, errors and the `PlayerBackend` contract ([docs/structure.md](../structure.md)); windows, layers and the mpv handle's creation ([Desktop glue](../desktop-glue/structure.md)); QML screens ([Desktop UI](../desktop-ui/structure.md)).

The only place where the Rust core meets Qt. Desktop screen logic lives here, so QML stays free of logic and the C++ stays thin.

## What it owns

| Part | What it does |
| --- | --- |
| `Jf.Models` QML module | Registers every QObject type with QML |
| Screen QObjects | One per screen: session, home, library, details, search, settings |
| List models | `QAbstractListModel` subclasses over core lists, with fixed roles |
| `PlayerController` | The QML-facing player object, and the desktop `PlayerBackend` |
| mpv client | Commands, properties and events on the mpv handle the glue creates |

It does not own windows, rendering or the mpv handle's lifetime.

## Threads

- **Qt GUI thread:** every QObject lives here; every property change and model signal is emitted here.
- **Core runtime:** the core's Tokio workers do all network, parsing and storage work.
- **Crossing back:** results are queued to the GUI thread with CXX-Qt's `qt_thread().queue()`, never applied from a worker.
- **mpv events:** mpv's wakeup callback only wakes a reader task, which drains mpv events and forwards them to the core and to the GUI thread.

Nothing on the GUI thread waits on the network or on mpv.

## Screen QObjects

- **Thin:** each subscribes to core state and turns the latest value into properties, mapped to display-ready values in Rust before queuing. Sorting, formatting and paging stay in the core.
- **Coalesced updates:** a burst of core updates becomes at most one property change per Qt frame.
- **List diffs:** list models apply the core's change sets as row inserts, moves and removes, never a full reset, so QML views keep scroll position and reuse delegates.
- **Cancellation:** each QObject keeps an abort handle per running request. A new request of the same kind aborts the old one; dropping the QObject aborts everything it started.
- **Errors:** each QObject has a `status` property (Idle, Loading, Ready, Failed) and an `errorKind` property mapped from `CoreError`. Invokables never return `Result` to QML; QML turns `errorKind` into text with `qsTr()`.

## List models

| Model | Rows | Roles |
| --- | --- | --- |
| `HomeModel` | Home rows, each holding its own item list model | title, kind, items |
| `LibraryModel` | Library items, paged | id, title, year, imageUrl, progress |
| `EpisodesModel` | Episodes of one season | id, index, title, imageUrl, progress |
| `SearchModel` | Search results | id, title, kind, imageUrl |

Image roles carry URLs already sized for the delegate, built by the core.

## Player

- **Backend:** `PlayerController` implements `PlayerBackend`. Calls are queued to the GUI thread.
- **Driving mpv:** through the libmpv client API on the glue's handle: `loadfile`, `seek`, `set_property` for pause and tracks, observed properties for position, duration, buffering and track lists.
- **Renderer settings:** `vo=gpu-next`, `hwdec=auto-safe`, HDR passthrough where the display supports it; users can override these in settings.
- **Events:** mpv events become `PlayerEvent`s for the core. QML gets position a few times a second, enough for the seek bar.
- **No mpv input:** all input reaches mpv only through QML and `PlayerController`; the glue starts mpv with its own input off.
