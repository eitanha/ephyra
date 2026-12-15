---
name: android-shared-layer
description: Use for any work on the Android shared layer: the jf-ffi-kotlin UniFFI facade crate, the generated Kotlin bindings, and android/shared/ (ViewModels and UI state, the ExoPlayer wrapper that implements PlayerBackend, capability probing, the Keystore token store, AppGraph). Also use when writing Kotlin anywhere in android/, since its Kotlin style covers both apps. Load it before planning the change, not after.
---

# Android shared layer

The Android shared layer is the bridge between the Rust core and the two Android apps. `jf-ffi-kotlin` converts and forwards between Rust and Kotlin, and `android/shared/` holds the screen logic (ViewModels), the player and the other Android services both apps use.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/android-shared-layer.md`: the structure of this layer. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/android-shared-layer.md`: this component's rules (AS-n), including the Kotlin style for all Android code.
4. `docs/conventions/rust-core.md`: the Rust rules, which `jf-ffi-kotlin` also follows.
5. `docs/architecture.md`: how this layer fits with the core and the apps.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes facade calls, ViewModels, UI state types, threads or the test plan, update `docs/components/android-shared-layer.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists, such as a change to the FFI surface.

## Crossing into another component

- A change that needs new behaviour in the core: also load `rust-core`.
- A change to a ViewModel or UI state that an app draws: also load `android-tv-ui` or `android-phone-ui`.

## Checks before you finish

- From `core/`: `cargo fmt --check`, `cargo clippy --all-targets -- -D warnings`, `cargo nextest run`.
- From `android/`: `./gradlew :shared:spotlessCheck :shared:detekt :shared:lint :shared:testDebugUnitTest`.

Then go through the done checklists at the end of both conventions files.
