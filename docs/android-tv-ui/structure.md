# Android TV UI: structure

**Read when:** before changing `android/app-tv` or `android/benchmark-tv`.
**Covers:** the TV app's modules, screens, navigation, focus model, list layout, player screen and measurements.
**Not here:** rules, including all performance rules ([conventions.md](conventions.md)); ViewModels, player and images ([Android shared layer](../android-shared-layer/structure.md)); app-wide budgets ([docs/structure.md](../structure.md#performance-budgets)).

Classic Android Views on a very low-end TV. No Compose, no Leanback. All data and playback come from the Android shared layer.

## Files

```text
android/
├─ app-tv/          the TV app; packages by feature, focus helper in <root>.tv.focus
└─ benchmark-tv/    Macrobenchmark scenarios and the baseline profile generator
```

`TvGraph`, built once in `Application`, wraps the shared `AppGraph` and hands out the core, player and image loader.

## Screens

| Screen | Built from | Notes |
| --- | --- | --- |
| Home | A vertical `RecyclerView` of horizontal rows | Continue watching, next up, latest per library |
| Library | `RecyclerView` with a grid layout | Paged from the core, placeholder cells while a page loads |
| Details | Plain layout with a backdrop, text and an episode row | |
| Search | `EditText` with the system keyboard and one result grid | Queries go to the core, debounced |
| Player | A separate Activity with a `SurfaceView` and a controls overlay | Separate so browse screens can be freed during playback |
| Settings | Simple list screens | Audio, subtitles, quality |
| Sign-in | Server address, Quick Connect code, password | Quick Connect first, since typing on a remote is slow |

- Browse screens are Fragments in one Activity with a manual back stack.
- Fragments collect ViewModel state with `repeatOnLifecycle(STARTED)` and hand lists to `ListAdapter.submitList`.

## Focus and the D-pad

The focus helper in `<root>.tv.focus` owns focus behaviour:

- Remembers the focused position per row and restores it when the row regains focus.
- Keeps the focused card at a fixed horizontal position, so rows don't jump.
- Keeps up and down in the same column where possible.
- Back closes one level; on home it first moves focus to the first row, then leaves the app.

## Lists

Home is one vertical `RecyclerView` of horizontal rows. All rows share one `RecycledViewPool`, so cards from rows that leave the screen are reused. Cards are a `FrameLayout` with an `ImageView` and at most two `TextView`s.

## Player screen

- **Surface:** a `SurfaceView` from the shared player, tunneled where the TV supports it.
- **Controls:** a thin overlay hidden until a key press. Center toggles play and pause, left and right seek, up and down open tracks and info.
- **Frame-rate matching:** where the Android version allows, the app asks the display to switch to the video's frame rate; a device-only setting.
- **Leaving:** closing the player releases ExoPlayer and its decoder at once.

## Measuring

| Scenario | What it proves | Tool |
| --- | --- | --- |
| Cold start to home rows painted | Start-up and the cache-first load | Macrobenchmark `StartupTimingMetric` |
| Scroll one home row end to end | Card drawing and image loading | Macrobenchmark `FrameTimingMetric` |
| Move down through all home rows | Focus changes and row prefetch | Macrobenchmark `FrameTimingMetric` |
| Open details, then start playback | Screen switch and time to first frame | Perfetto trace |
| Ten minutes of 4K playback | Dropped frames and CPU | Media3 decoder counters, `top` |
| Browsing memory | Memory budget | `dumpsys meminfo` |

The baseline profile is generated from these scenarios. Results per release go in `docs/benchmarks/`.
