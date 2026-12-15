---
name: android-phone-ui
description: Use for any work on the Android phone app in android/app-phone/ and its benchmarks in android/benchmark-phone/: Compose screens and components, navigation, the theme, PhoneGraph, the player screen and recomposition performance. Use it for any phone screen, even a small UI change. Load it before planning the change, not after.
---

# Android phone UI

The Android phone app draws screens with Kotlin and Jetpack Compose, and plays video with Media3. List items should skip recomposition whenever their data hasn't changed. Screen logic lives in the Android shared layer, not here.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/android-phone-ui.md`: the structure of the phone app. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/android-phone-ui.md`: this component's rules (PH-n).
4. `docs/conventions/android-shared-layer.md`: the Kotlin style, which this app follows.
5. `docs/architecture.md`: how the phone app fits with the shared layer.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes screens, routes, shared components, the theme or the test plan, update `docs/components/android-phone-ui.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists, such as adding a library.

## Crossing into another component

- A change to a ViewModel, UI state or the player wrapper: also load `android-shared-layer`.

## Checks before you finish

From `android/`: `./gradlew :app-phone:spotlessCheck :app-phone:detekt :app-phone:lint :app-phone:testDebugUnitTest`, then check the Compose compiler reports: every list item composable must be skippable.

For a change to a list screen or start-up, run the Macrobenchmarks in `benchmark-phone` and post the numbers in the pull request. Then go through the done checklists at the end of both conventions files.
