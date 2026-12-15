# Jellyfin client architecture: Android phone UI

*Dec 15, 2026*

The phone app is a Jetpack Compose and Material 3 app on top of the Android shared layer. Phones have far more headroom than the TV, so Compose is affordable here, but the same rules hold: no network or parsing on the main thread, small images and a measured start-up. It is one component of the [high-level structure](../structure.md), and its coding rules are in its [conventions.md](conventions.md), on top of the [common conventions](../common/conventions.md).

## Screens

| Screen | Built from | Notes |
| --- | --- | --- |
| Home | `LazyColumn` of `LazyRow`s | Continue watching, next up, latest per library |
| Library | `LazyVerticalGrid` | Paged from the core, placeholders while a page loads |
| Details | Scrollable column with a backdrop and an episode list | Backdrop sized to the screen width |
| Search | Search bar and one result grid | Debounced queries to the core |
| Player | A separate Activity with a `SurfaceView` and Compose controls | Supports picture-in-picture |
| Downloads | List of offline items | Later phase, see open questions |
| Settings | Simple list screens | Audio, subtitles, quality, downloads |
| Sign-in | Server address, Quick Connect, password | Password first here, since typing is easy on a phone |

Navigation uses Navigation Compose with one Activity for browsing and a separate Activity for the player.

## State and data flow

- **View models:** one per screen, each holding a `StateFlow` of an immutable UI state built from the Android shared layer's flows.
- **Collecting:** screens collect with `collectAsStateWithLifecycle`, so nothing runs while the app is in the background.
- **Stable types:** UI state classes are immutable and marked stable, so Compose can skip unchanged rows.
- **Keys:** every lazy list item has a key from the item id, so scrolling and updates keep their position.

## Compose performance rules

- **Baseline profile:** generated from the benchmark scenarios and shipped with the app, so Compose code is precompiled.
- **Deferred reads:** scroll and animation values are read in lambdas (`Modifier.offset { }`, `graphicsLayer { }`), so they redraw without recomposing.
- **No work in composition:** formatting and sorting happen in the view model, never inside a composable.
- **Recomposition checks:** the Compose compiler reports run in CI, and any unstable class in a list item fails the build.

## Images

- Coil 3, through the image URL helper in the Android shared layer, always asking the server for the displayed size.
- Hardware bitmaps by default, which keeps pixel memory out of the app's heap.
- A memory cache sized as a share of the app's memory class, plus a disk cache.

## Player screen

- **Surface:** a `SurfaceView` with ExoPlayer from the Android shared layer.
- **Controls:** Compose overlay with tap to show, double tap to seek and a track picker sheet.
- **Picture-in-picture:** entered on home or when leaving the app while playing.
- **Background audio:** for music and audio-only items, playback moves into the shared `MediaSessionService`.
- **Orientation:** the player locks to landscape for video and follows the video's aspect ratio.

## Adaptive layouts

Tablets and foldables use window size classes: two-pane details on expanded widths and wider library grids. Phones use the compact layouts above.

## Measuring

| Scenario | What it proves | Tool |
| --- | --- | --- |
| Cold start to home rows painted | Start-up and the cache-first load | Macrobenchmark startup metric |
| Fling the library grid | Image loading and recomposition | Macrobenchmark frame timing |
| Open details, then start playback | Screen switch and time to first frame | Perfetto trace |

The phone app has the same budgets as the TV where they apply, measured on a mid-range phone.

## Open questions

- Whether offline downloads are in scope for the first release.
- Whether Chromecast sending is wanted, which would add the Cast framework to this app only.
