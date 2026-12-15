---
name: android-tv-ui
description: Use for any work on the Android TV app in android/app-tv/ and its benchmarks in android/benchmark-tv/: Fragments, layouts, RecyclerView rows and grids, D-pad focus, the player screen, TvGraph, image loading and memory on the TV. Use it for any TV screen, even a small layout change. Load it before planning the change, not after.
---

# Android TV UI

The Android TV app draws screens with Kotlin and Android Views, and plays video with Media3. It runs on a very low-end box, so every frame and every megabyte counts. Screen logic lives in the Android shared layer, not here.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/android-tv-ui.md`: the structure of the TV app. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/android-tv-ui.md`: this component's rules (TV-n). Read the performance rules closely.
4. `docs/conventions/android-shared-layer.md`: the Kotlin style, which this app follows.
5. `docs/architecture.md`: how the TV app fits with the shared layer, and the TV budgets.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes screens, layouts, focus rules, caches or the test plan, update `docs/components/android-tv-ui.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists, such as adding a library.

## Crossing into another component

- A change to a ViewModel, UI state or the player wrapper: also load `android-shared-layer`.

## Checks before you finish

From `android/`: `./gradlew :app-tv:spotlessCheck :app-tv:detekt :app-tv:lint :app-tv:testDebugUnitTest`.

For a change to a list screen, start-up or memory use, run the Macrobenchmarks in `benchmark-tv` on a release build and post the numbers in the pull request. Then go through the done checklists at the end of both conventions files.
