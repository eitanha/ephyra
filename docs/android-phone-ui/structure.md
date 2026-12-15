# Android phone UI: structure

**Read when:** before changing `android/app-phone` or `android/benchmark-phone`.
**Covers:** the phone app's modules, screens, navigation, state collection, player screen, adaptive layouts and measurements.
**Not here:** rules, including Compose performance rules ([conventions.md](conventions.md)); ViewModels, player and images ([Android shared layer](../android-shared-layer/structure.md)); app-wide budgets ([docs/structure.md](../structure.md#performance-budgets)).

Jetpack Compose and Material 3 on top of the Android shared layer.

## Files

```text
android/
├─ app-phone/          the phone app; packages by feature
└─ benchmark-phone/    Macrobenchmark scenarios and the baseline profile generator
```

`PhoneGraph`, built once in `Application`, wraps the shared `AppGraph`.

## Screens

| Screen | Built from | Notes |
| --- | --- | --- |
| Home | `LazyColumn` of `LazyRow`s | Continue watching, next up, latest per library |
| Library | `LazyVerticalGrid` | Paged from the core, placeholders while a page loads |
| Details | Scrollable column with a backdrop and an episode list | Backdrop sized to the screen width |
| Search | Search bar and one result grid | Queries go to the core, debounced |
| Player | A separate Activity with a `SurfaceView` and Compose controls | Supports picture-in-picture |
| Settings | Simple list screens | Audio, subtitles, quality |
| Sign-in | Server address, Quick Connect, password | Password first, since typing is easy on a phone |

- Navigation Compose with one Activity for browsing and a separate Activity for the player.
- Each screen has a route composable that collects ViewModel state with `collectAsStateWithLifecycle`; screen composables below it are stateless.

## Images

Coil 3 through the shared loader, with hardware bitmaps by default so pixel memory stays out of the app heap, a memory cache sized from the memory class, and a disk cache.

## Player screen

- **Surface:** a `SurfaceView` with the shared ExoPlayer.
- **Controls:** Compose overlay: tap to show, double tap to seek, a track picker sheet.
- **Picture-in-picture:** entered on home press or when leaving the app while playing.
- **Background audio:** for audio-only items, playback moves into the shared `MediaSessionService`.
- **Orientation:** locked to landscape for video, following the video's aspect ratio.

## Adaptive layouts

Window size classes: two-pane details and wider library grids on expanded widths; the layouts above on compact widths.

## Measuring

| Scenario | What it proves | Tool |
| --- | --- | --- |
| Cold start to home rows painted | Start-up and the cache-first load | Macrobenchmark `StartupTimingMetric` |
| Fling the library grid | Image loading and recomposition | Macrobenchmark `FrameTimingMetric` |
| Open details, then start playback | Screen switch and time to first frame | Perfetto trace |

Measured on a mid-range phone against the app budgets that apply to phones. The baseline profile is generated from these scenarios and shipped with the app.
