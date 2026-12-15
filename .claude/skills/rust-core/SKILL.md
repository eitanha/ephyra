---
name: rust-core
description: Use for any work on the Rust core: writing, changing, reviewing, debugging or testing code in core/ (jf-core, jf-api-models, jf-cli, jf-test-support, benches), including the Jellyfin API client, the SQLite cache, playback decisions, progress reporting, image URLs and settings. Also use for the Rust code in jf-ffi-kotlin and jf-ffi-qt, together with that component's own skill. Load it before planning the change, not after.
---

# Rust core

The Rust core owns the Jellyfin API, the cache, playback decisions, progress reporting, image URLs and settings for all three apps. It has no UI and no FFI types; the FFI crates wrap it.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/rust-core.md`: the structure of the core. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/rust-core.md`: this component's rules (RC-n). They also cover the Rust in both FFI crates.
4. `docs/architecture.md`: how the core fits with the three apps, and the performance budgets.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes modules, public types, exported calls, threads or the test plan, update `docs/components/rust-core.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists, such as a new dependency or a change to the FFI surface.

## Crossing into another component

- A change to what the core exports to Android: also load `android-shared-layer`.
- A change to what the desktop calls, or to `PlayerBackend`: also load `desktop-bridge`.

## Checks before you finish

From `core/`:

- `cargo fmt --check`
- `cargo clippy --all-targets -- -D warnings`
- `cargo nextest run`
- `cargo deny check`

For a change on a hot path, run the criterion benches and post the numbers in the pull request. Then go through the done checklists at the end of both conventions files.
