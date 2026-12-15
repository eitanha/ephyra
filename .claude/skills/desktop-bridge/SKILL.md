---
name: desktop-bridge
description: Use for any work on the desktop bridge, the jf-ffi-qt crate: the CXX-Qt screen QObjects and list models that QML binds to, PlayerController, and the code that drives mpv through libmpv's client API and implements PlayerBackend. Use it when adding a desktop screen's logic, changing what QML sees, or changing playback control on desktop. Load it before planning the change, not after.
---

# Desktop bridge

The desktop bridge is the Rust crate `jf-ffi-qt`. It holds the desktop screen logic as CXX-Qt QObjects, and it drives mpv through libmpv's client API using the handle the desktop glue creates. It doesn't create windows, layers or the mpv handle.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/desktop-bridge.md`: the structure of the bridge. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/desktop-bridge.md`: this component's rules (DB-n).
4. `docs/conventions/rust-core.md`: the Rust rules, which this crate also follows.
5. `docs/architecture.md`: how the bridge fits with the core, the glue and the QML UI.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes QObjects, properties, invokables, list roles, mpv control, threads or the test plan, update `docs/components/desktop-bridge.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists.

## Crossing into another component

- A change that needs new behaviour in the core: also load `rust-core`.
- A change to how the mpv handle is created or handed over: also load `desktop-glue`.
- A change to properties, roles or invokables that QML uses: also load `desktop-ui`.

## Checks before you finish

- From `core/`: `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo nextest run`.
- From `desktop/`: configure, build and test with a preset from `CMakePresets.json` (`cmake --preset`, `cmake --build --preset`, `ctest --preset`).

Then go through the done checklists at the end of both conventions files.
