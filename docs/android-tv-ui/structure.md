# Jellyfin client architecture: Android TV UI

*Dec 15, 2026*

The Android TV app is the main performance target: classic Android Views on a very low-end TV, with every screen built to draw a frame in well under 16 ms and to stay small in memory. It has no Compose and no Leanback, and gets all data and playback from the Android shared layer. It is one component of the [high-level structure](../structure.md), and its coding rules are in its [conventions.md](conventions.md), on top of the [common conventions](../common/conventions.md).

## Screens

| Screen | Built from | Notes |
| --- | --- | --- |
| Home | A vertical `RecyclerView` of horizontal rows | Continue watching, next up, latest per library |
| Library | `RecyclerView` with a grid layout | Paged from the core, placeholder cells while a page loads |
| Details | Plain layout with a backdrop, text and an episode row | Backdrop at screen size, never larger |
| Search | `EditText` with the system keyboard and one result grid | Debounced queries to the core |
| Player | A separate Activity with a `SurfaceView` and a controls overlay | Separate so browse screens can be freed during playback |
| Settings | Simple list screens | Audio, subtitles, quality |
| Sign-in | Server address, Quick Connect code, password | Quick Connect first, since typing on a remote is slow |

Browse screens are Fragments in one Activity with a manual back stack; the player runs in its own Activity.

## Focus and the D-pad

Focus is the TV's whole interaction model, so it is designed rather than left to the defaults.

- **Focus helper:** a small class in `<root>.tv.focus` remembers the focused position per row, restores it when a row regains focus, and keeps the focused card at a fixed horizontal position so rows don't jump.
- **Focus zoom:** a `ViewPropertyAnimator` scale on a hardware layer, which never triggers a relayout. No elevation shadows, because they cost extra drawing on weak GPUs.
- **Moving between rows:** a focus-search override keeps up and down in the same column where possible.
- **Back:** always closes one level, and on home moves focus to the first row before leaving the app.

## Lists

- **Fixed sizes:** every card has a fixed size, so `setHasFixedSize` holds and nothing measures twice.
- **Shared pool:** one `RecycledViewPool` shared by all home rows, so scrolling down reuses cards from rows that left the screen.
- **Diffing off the main thread:** every adapter is a `ListAdapter`.
- **Prefetch:** nested rows set an initial prefetch count, so the first cards of a newly visible row are ready.
- **Flat cards:** a `FrameLayout` with an `ImageView` and at most two `TextView`s, and one window background so nothing paints twice.

## Low-end defaults

The TV is very low end, so the app starts from the lightest settings and only adds effects that measure as free.

- RGB\_565 posters, which use half the memory of full-color bitmaps.
- A small image memory cache, cleared on low-memory signals.
- No video or animated backdrops on browse screens.
- The smallest poster size that still looks sharp from the couch.
- The core runtime on one worker thread.

## Player screen

- **Surface:** a `SurfaceView`, with tunneled playback when the TV supports it.
- **Controls:** a thin overlay that stays hidden until a key press: center toggles play and pause, left and right seek, up and down open tracks and info.
- **Frame-rate matching:** where the Android version allows it, the app asks the display to switch to the video's frame rate; this is a device-only setting.
- **Leaving:** closing the player releases ExoPlayer and its decoder at once.

## Measuring

| Scenario | What it proves | Tool |
| --- | --- | --- |
| Cold start to home rows painted | Start-up and the cache-first load | Macrobenchmark startup metric |
| Scroll one home row end to end | Card drawing and image loading | Macrobenchmark frame timing |
| Move down through all home rows | Focus changes and row prefetch | Macrobenchmark frame timing |
| Open details, then start playback | Screen switch and time to first frame | Perfetto trace |
| Ten minutes of 4K playback | Dropped frames and CPU | Media3 decoder counters, `top` |

The baseline profile is generated from these same scenarios, and results go in `docs/benchmarks` for each release.

## Open questions

- The TV model, chip and RAM, which set the final budgets.
- The TV's Android version, which sets the lowest Android version and whether frame-rate matching is available.
