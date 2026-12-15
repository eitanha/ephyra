# Coding conventions: Desktop bridge (Rust and CXX-Qt)

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the desktop bridge, and it assumes the shared rules (SH-n). The bridge is Rust, so it also follows the [Rust core](rust-core.md) file for everything not covered here.

- **Covers:** the `jf-ffi-qt` crate: the Rust QObjects that hold desktop screen logic and that QML binds to, the list models, and the Rust code that drives mpv through libmpv.
- **Structure:** `docs/components/desktop-bridge.md`; until the repo exists, the [Desktop bridge architecture doc](../components/desktop-bridge.md).
- **Not here:** windows, layers and creating the mpv handle (the [Desktop glue](desktop-glue.md) file), drawing (the [Desktop UI](desktop-ui.md) file), and decisions about Jellyfin data (the core, SH-1).
- **Rule ids:** DB-n.

mpv draws video in its own native layer under the QML window. The glue creates the windows, the layers and the mpv handle and hands that handle to the bridge; the bridge only drives playback.

## Screen logic

**DB-1 (MUST) Give each screen one QObject** (`HomeModel`, `LibraryModel`, `DetailsModel`) **and give playback one `PlayerController`.** No single `AppState` object that every screen binds to. *Why:* a shared object makes every screen re-evaluate bindings when any screen changes.

**DB-2 (MUST) Expose every list as a `QAbstractListModel` subclass with named roles** (`title`, `imageUrl`, `progress`). Never hand QML a `QVariantList` or a JSON array. *Why:* QML rebuilds every delegate when a plain list changes. *Check:* no `QVariantList` in a `#[qproperty]`.

**DB-3 (MUST) Keep state and logic in a plain Rust struct inside each QObject;** the `#[cxx_qt::bridge]` part only converts types and emits signals. *Why:* the plain struct can be tested with `cargo test` and no Qt (DB-16).

```rust
// Good: logic lives in a plain struct
pub struct HomeState { rows: Vec<HomeRow>, status: Status }

impl HomeState {
    pub fn apply_page(&mut self, page: HomePage) -> RowChange { /* ... */ }
}

// The bridge only forwards and emits
fn on_page(mut self: Pin<&mut Self>, page: HomePage) {
    let change = self.as_mut().rust_mut().state.apply_page(page);
    self.as_mut().emit_rows_changed(change);
}
```

**DB-4 (MUST) Use `Q_PROPERTY`s with change signals for single values and `Q_INVOKABLE` methods for actions.** An invokable never returns data that QML then has to store.

**DB-5 (MUST) Run work on the core's runtime and apply results on the GUI thread through `qt_thread().queue()`.** Never call `block_on` on the GUI thread, and never touch a QObject from a runtime thread. *Why:* a blocked GUI thread drops frames; a QObject touched off its thread crashes or corrupts state.

**DB-6 (MUST) Update models row by row** (`beginInsertRows`, `dataChanged`) when a page arrives. Use `beginResetModel` only when the whole list is replaced, such as a new library filter. *Why:* a reset throws away delegate state and the scroll position.

```rust
// Bad: every new page resets the view
self.as_mut().begin_reset_model();
self.as_mut().rust_mut().state.rows.extend(page.items);
self.as_mut().end_reset_model();

// Good: insert only the new rows
let first = self.rows.len() as i32;
let last = first + page.items.len() as i32 - 1;
self.as_mut().begin_insert_rows(&QModelIndex::default(), first, last);
self.as_mut().rust_mut().state.rows.extend(page.items);
self.as_mut().end_insert_rows();
```

**DB-7 (MUST) Report failures through `status` and `errorKind` properties** that QML turns into text (SH-12). No exceptions, and no error strings built in QML.

**DB-8 (MUST) Pin the CXX-Qt version exactly** (`=0.10.x`) in `Cargo.toml`. *Why:* CXX-Qt is before 1.0 and minor releases change generated code.

## Driving mpv

**DB-9 (MUST) Drive the one mpv handle the glue hands over,** through libmpv's client API (commands, properties, events), and implement the core's `PlayerBackend` with it. Never create a second mpv instance. All mpv commands come from the bridge, never from the glue or QML. Video always stays in mpv's own native layer.

**DB-10 (MUST) Set playback options** (audio and subtitle tracks, resume position, hardware decoding) **from what the core decides.** Never change the glue's video output or input options from the bridge. *Why:* the glue owns how video is drawn and that the UI layer gets all input.

**DB-11 (MUST) Read mpv events on one dedicated thread and forward them as typed `PlayerEvent`s.** Nothing waits on mpv from the GUI thread.

**DB-12 (MUST) Keep the mpv wrapper free of Jellyfin decisions** (SH-1). If a change would add an `if` about Jellyfin data to the wrapper, it belongs in the core.

## Performance

**DB-13 (MUST) Convert strings and URLs to `QString` once, when a page arrives,** and store them in the model; `data()` returns stored values and allocates nothing. Image URLs come from the core sized for the slot the delegate draws (SH-10).

**DB-14 (MUST) Hold only loaded pages in a model** and ask the core for the next page through `canFetchMore` and `fetchMore` as QML nears the end.

**DB-15 (MUST) Send player position to QML through one property, a few times a second at most,** never as a signal per mpv event.

## Testing

**DB-16 (MUST) Test screen logic with plain `cargo test` on the inner Rust structs,** with a fake `Client`.

**DB-17 (MUST) Keep a few Qt wiring tests** that build each QObject in a `QCoreApplication` and check its signals and roles, run in CI on Windows, macOS and Linux.

**DB-18 (MUST) Test mpv control by loading a short sample clip with a null video output** and checking commands, properties and the playback-restart event.

## Logging

**DB-19 (MUST) Install the desktop tracing subscriber in `jf-ffi-qt` at start-up,** writing to stderr and a rotating file in the app's data folder. Forward mpv's log messages into it, so there is one log (the glue forwards Qt's warnings there too). Levels follow SH-13.

## Style (all MUST)

| Rule | Setting |
| --- | --- |
| Base | Rust naming and tooling as on the Rust core file |
| What QML sees | Qt naming: types `UpperCamel` (`HomeModel`); properties, roles and methods `lowerCamel` (`isLoading`, `loadNextPage`), set with `#[qproperty]` and `cxx_name` |
| QML registration | `QML_ELEMENT` into the `Jf.Models` module; no context properties |
| Unsafe | Only in the libmpv binding; every block has a `// SAFETY:` comment, and the binding wraps its unsafe calls in a small safe API |

```cpp
// Bad: a context property, invisible to qmllint and the compiler
engine.rootContext()->setContextProperty("home", home);
```

```qml
// Good: a registered type QML imports
import Jf.Models
HomeModel { id: home }
```

## Done checklist

- Logic sits in plain Rust structs with `cargo test` coverage (DB-3, DB-16).
- No QObject is touched off the GUI thread and nothing blocks it (DB-5, DB-11).
- New pages insert rows; nothing resets a model needlessly (DB-6).
- mpv commands come only from the bridge, and no second instance exists (DB-9).
- Clippy, rustfmt and the Qt wiring tests pass.
- The shared done checklist holds.
