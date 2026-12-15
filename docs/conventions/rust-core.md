# Coding conventions: Rust core

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the Rust core, and it assumes the shared rules (SH-n). The core follows the [Rust API Guidelines](https://rust-lang.github.io/api-guidelines/) and stable rustfmt and Clippy, with Clippy turned up a notch because a panic in the core ends the app.

- **Covers:** the `core/` workspace: `jf-core`, `jf-api-models`, `jf-cli`, `jf-test-support` and the benches. The Rust in the two FFI crates, `jf-ffi-kotlin` and `jf-ffi-qt`, follows this file too, plus the rules on the Android shared layer and Desktop bridge files.
- **Structure:** `docs/components/rust-core.md`; until the repo exists, the [Rust core architecture doc](../components/rust-core.md).
- **Not here:** UI, FFI types and platform services. The core never imports UniFFI, CXX-Qt, Android or Qt types.
- **Rule ids:** RC-n.

## Design

**RC-1 (MUST) Write plain structs and async functions, one per use case.** Don't add trait objects or generics "for flexibility" before a second implementation exists. *Why:* indirection costs reading time and compile time and buys nothing until there are two implementations.

**RC-2 (MUST) Give each kind of id its own newtype** (`ItemId`, `UserId`, `ServerId`). Never pass ids as bare `String`s that can be mixed up. *Check:* review of public signatures.

```rust
// Good
pub struct ItemId(String);
pub async fn item_details(&self, id: &ItemId) -> Result<ItemDetails, CoreError>

// Bad: which String is which?
pub async fn item_details(&self, user: String, item: String) -> Result<ItemDetails, CoreError>
```

**RC-3 (MUST) Return owned domain records by value, and hold long-lived objects in `Arc`** (`Client`, subscriptions, `PlaybackSession`). Nothing the FFI crates export may carry a lifetime or borrowed data. *Why:* UniFFI and CXX-Qt can't express borrows across the boundary.

**RC-4 (MUST) Use one `reqwest::Client` for the whole app.** Never build a client per request. *Why:* it holds the connection pool and TLS sessions.

**RC-5 (MUST) Share state with `tokio::sync::watch` and send commands with `mpsc`.** Never hold a `std::sync::Mutex` guard across `.await`. *Why:* a held guard blocks a runtime thread, and the TV has one worker (TV-10). *Check:* Clippy's `await_holding_lock`.

```rust
// Bad: the guard lives across the await
let guard = self.state.lock().unwrap();
let page = self.api.fetch(&guard.query).await?;

// Good: copy what you need, drop the guard, then await
let query = self.state.lock().expect("state lock poisoned").query.clone();
let page = self.api.fetch(&query).await?;
```

**RC-6 (MUST) Ask the server only for the `Fields` a screen shows, and page with `StartIndex` and `Limit`.** Don't fetch full item objects when a card needs a title and an image.

**RC-7 (MUST) Map `jf-api-models` types to `domain` records inside the feature modules.** `jf-api-models` types never appear in `jf-core`'s public API. *Why:* the generated models change with the server; the domain records the apps see stay stable.

**RC-8 (MUST) Keep no globals except the runtime handle.** No `lazy_static` or `OnceLock` singletons for anything else; pass what a function needs.

## Performance

**RC-9 (MUST) Shape the public API for one call per screen load and one per page** (SH-14 applies). A screen's data comes back as one record or one page of records.

```rust
// Good: one call returns a whole page
pub async fn library_page(&self, parent: &ItemId, start: u32, limit: u32) -> Result<Page<ItemSummary>, CoreError>

// Bad: the UI would call this once per card
pub async fn item_title(&self, id: &ItemId) -> Result<String, CoreError>
```

**RC-10 (MUST) Make every function that touches disk or network `async`.** Synchronous exports only read memory.

**RC-11 (MUST) Deserialize straight into `jf-api-models` structs with serde,** skip unknown fields, and don't keep raw JSON around.

**RC-12 (MUST) Keep SQLite small:** WAL mode, a modest page cache, and old library pages evicted by age.

**RC-13 (MUST) Keep the release profile as set:** `lto = "fat"`, `codegen-units = 1`, `panic = "abort"`, `strip = true`, `opt-level = 3`. Measure `opt-level = "s"` for the TV build, since a smaller `.so` loads faster on a slow chip, and keep whichever is faster there.

## Testing

**RC-14 (MUST) Test JSON models against responses recorded from real servers,** one folder per supported server version.

**RC-15 (MUST) Test `api` and the feature modules against a `wiremock` fake server and in-memory SQLite,** run with `cargo nextest`. Unit tests never touch the network.

**RC-16 (MUST) Run every migration from every older schema** in tests.

**RC-17 (MUST) Snapshot the device profile and the play decision with `insta`** for each capability set: low-end TV, phone and desktop.

**RC-18 (MUST) Keep `criterion` benches for parsing a home response and for one FFI round trip,** and post their numbers when a change touches either path.

**RC-19 (MUST) Run live tests against Jellyfin in Docker only in the nightly job,** never in the pull request path.

## Logging

**RC-20 (MUST) Log with `tracing`, with a span per use case** (`home.load`, `playback.start`) that carries ids and durations, so a slow screen can be followed from the call to the network. Levels follow SH-13, and secrets follow SH-9.

**RC-21 (MUST) Never install a tracing subscriber in the core.** Each FFI crate installs one for its platform: Logcat on Android, stderr plus a rotating file on desktop.

## Style (all MUST)

| Tool or rule | Setting |
| --- | --- |
| Edition and toolchain | Edition 2024; stable toolchain pinned in `rust-toolchain.toml` |
| rustfmt | Stable defaults (100 columns); no nightly-only options |
| Clippy | `-D warnings` in CI; `pedantic` as warnings with `module_name_repetitions` and `must_use_candidate` allowed; `unwrap_used`, `dbg_macro`, `todo`, `print_stdout`, `print_stderr` denied outside tests and `jf-cli` |
| Lints in `[workspace.lints]` | `unsafe_code = "forbid"` in `jf-core`, `jf-api-models` and `jf-cli`; `unreachable_pub` and `missing_debug_implementations` warn |
| Unsafe | Only in the FFI crates, mostly generated. A hand-written block needs a `// SAFETY:` comment, and `clippy::undocumented_unsafe_blocks` is denied |
| Errors | `thiserror` in libraries; `anyhow` only in `jf-cli` and tests; `expect("why it can't fail")` only for real invariants |
| Naming | RFC 430 casing; `as_`, `to_`, `into_` conversions; getters without `get_`; modules named for what they hold (`playback`, not `utils`) |
| Docs | `//!` on every module; `///` on every public item of `Client` and the domain records |
| Dependencies | `cargo-deny`: permissive licenses only (MIT, Apache-2.0, BSD, ISC, Zlib, MPL-2.0), advisories denied, duplicate versions warned |

```rust
// Bad: with panic = "abort", this ends the app
let id = item.id.unwrap();

// Good: hand the caller an error
let id = item.id.ok_or(CoreError::MissingField("Id"))?;
```

## Done checklist

- New public functions return owned records, take id newtypes and need one call per screen or page (RC-2, RC-3, RC-9).
- No `std::sync::Mutex` guard is held across `.await`, and no `unwrap` outside tests (RC-5).
- New endpoints have recorded-response and `wiremock` tests; new migrations run from every older schema (RC-14 to RC-16).
- `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo nextest run` and `cargo deny check` pass.
- Benchmark numbers are in the pull request if parsing or the FFI path changed (RC-18).
- The shared done checklist holds.
