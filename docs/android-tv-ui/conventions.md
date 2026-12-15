# Android TV UI: conventions

**Read when:** before writing or reviewing code in this component. Read [common conventions](../common/conventions.md) first; this file adds to them and does not repeat them.
**Covers:** `android/app-tv/` and `android/benchmark-tv/`. Kotlin style: the [Android shared layer rules](../android-shared-layer/conventions.md#kotlin-style-for-all-android-code-all-must).
**Not here:** screen logic (ViewModels and UI state live in the Android shared layer); how the app is built ([structure.md](structure.md)).
**Rule ids:** TV-n.
**Target hardware:** a very low-end TV: assume a 32-bit system, a slow quad-core chip, an old GPU and about 1 GB of RAM shared with video decoding (provisional, [plan.md](../plan.md)). When a rule leaves room for judgment, choose less work per frame and less memory held.

## Design

**TV-1 (MUST) Build screens from `FragmentActivity`, Fragments, ViewBinding and plain RecyclerView.** Don't add Leanback, Compose (not even as a dependency), Data Binding or Material Components for Views. *Why:* these are deliberate departures, listed in [common conventions](../common/conventions.md#where-we-depart-from-common-practice): Leanback is deprecated and heavy, Compose lagged on this TV, and Material themes cost more to resolve. *Check:* review of `build.gradle.kts` and the version catalog.

**TV-2 (MUST) Lay out browse screens as one vertical RecyclerView of horizontal rows that share one `RecycledViewPool`.** Give items fixed sizes and call `setHasFixedSize(true)`. Don't nest RecyclerViews deeper than rows in a column, and don't use wrap-content items. *Why:* cards are reused across rows and never measured twice. *Check:* review.

```kotlin
// Good: every row shares one pool
private val cardPool = RecyclerView.RecycledViewPool()
fun setUpRow(row: RecyclerView) {
    row.setRecycledViewPool(cardPool)
    row.setHasFixedSize(true)
}

// Bad: a pool per row, so cards are inflated again for every row
row.setRecycledViewPool(RecyclerView.RecycledViewPool())
```

**TV-3 (MUST) Put D-pad focus rules only in the `tv.focus` helper:** the remembered position per row, `nextFocus` ids and the focus-search override on rows. Fragments call the helper and hold no focus logic of their own. *Why:* focus is the hardest part of a TV app to get right, and one place is easier to test. *Check:* review; the Robolectric focus tests (TV-17).

**TV-4 (MUST) Show focus with a scale on a hardware layer plus a drawn border.** Don't use elevation shadows, blur or shared-element transitions. *Why:* those are slow on an old GPU.

**TV-5 (SHOULD) Build cards and rows from `FrameLayout` and `LinearLayout`.** Use `ConstraintLayout` only on the details screen. Avoid nested weights, `RelativeLayout` and deep view trees. *Why:* each of those adds measure passes.

**TV-6 (MUST) Play video with Media3 on a `SurfaceView`, with tunneled playback when the TV supports it.** Don't use `TextureView` or software scaling. *Why:* a `SurfaceView` lets the hardware compose the video without a copy through the GPU.

**TV-7 (MUST) Get shared-layer objects from `TvGraph`, built once in `Application`.** Fragments never create the core, the player or the image loader. *Why:* there must be one of each per process.

## Performance

**TV-8 (MUST) Size every cache from the device's memory class.** Read `ActivityManager.memoryClass` and `isLowRamDevice()` once at start. Start the image memory cache near 10% of `memoryClass` and tune it with `dumpsys meminfo`.

**TV-9 (MUST) Keep images small** (SH-10 applies): posters at the slot's exact pixel size in `RGB_565`; backdrops only on the details screen, requested at half the screen width and scaled up by the GPU; nothing on the home screen but posters and thumbnails.

**TV-10 (MUST) Keep threads few:** the core runs one Tokio worker on the TV, and at most two images decode at a time. *Why:* decoding must never starve the UI thread on a four-core chip.

**TV-11 (SHOULD) Prefetch little:** `initialPrefetchItemCount` equal to the number of visible cards, a small `setItemViewCacheSize`, and prefetch of the next row only.

**TV-12 (MUST) Keep `onBindViewHolder` trivial.** It sets text that is already prepared and starts one image load. No string formatting, no allocation, no layout changes. *Why:* bind runs on every scroll step.

```kotlin
// Bad: formats text on every bind
holder.binding.title.text = "${item.name} (${item.year})"

// Good: the UI model was built off the main thread
holder.binding.title.text = card.title
imageLoader.load(card.posterUrl, holder.binding.posterImage)
```

**TV-13 (MUST) Draw each pixel at most twice.** Keep one window background; cards and rows draw no background of their own. *Check:* Debug GPU overdraw on the device shows nothing drawn more than twice.

**TV-14 (MUST) Keep start-up empty.** `Application.onCreate` only builds `TvGraph`. No App Startup initializers, system fonts only, and the theme's window background acts as the splash.

**TV-15 (MUST) Free memory on pressure.** `onTrimMemory` clears the image memory cache and drops the data of off-screen rows.

**TV-16 (SHOULD) Cap the player buffer.** Size `DefaultLoadControl`'s buffer for the TV's RAM and tune it with the 10-minute 4K sample from the [app budgets](../structure.md#performance-budgets).

## Testing

**TV-17 (MUST) Test every screen and its focus order** with Robolectric and D-pad key events, plus a Roborazzi screenshot of each screen.

**TV-18 (MUST) Benchmark start-up, scrolling and memory** with Macrobenchmark on the real TV before each release, and save the results in `docs/benchmarks/` (SH-11 applies).

**TV-19 (MUST) Run the playback checklist on the real TV before each release:** direct play of a 4K file, a transcode, text and ASS subtitles, and audio passthrough. Nothing automated covers these yet.

## Logging

**TV-20 (SHOULD) Add `androidx.tracing` sections around `onBindViewHolder` and focus changes in debug builds**, so Perfetto shows where a dropped frame went.

## Views style (all MUST)

| Rule | Setting |
| --- | --- |
| Packages | `<root>.tv.<feature>` per screen, `<root>.tv.focus` for the focus helper |
| Layout files | `activity_main.xml`, `fragment_home.xml`, `item_poster_card.xml`, `view_home_row.xml` |
| View ids | `snake_case` (`poster_image`); ViewBinding turns them into `posterImage` |
| Resources | Sizes in `dimens.xml`, colors in `colors.xml`, text in `strings.xml`; nothing hard-coded in layouts |
| Styles | `Widget.Jf.Tv.PosterCard`, `TextAppearance.Jf.Tv.Title` |
| Custom views | Named for what they are (`PosterCardView`); only where a plain view plus a style can't do it |
| Fragments | The binding is set in `onViewCreated` and cleared in `onDestroyView` |

## Done checklist

- No Leanback, Compose, Data Binding or Material dependency was added (TV-1).
- Focus rules live in `tv.focus` and a D-pad test covers the new screen (TV-3, TV-17).
- `onBindViewHolder` formats and allocates nothing (TV-12).
- New screens have a Roborazzi screenshot (TV-17).
- Overdraw is at most two layers (TV-13).
- A change to a list screen, start-up or memory has release-build Macrobenchmark numbers from the TV in the pull request.
- The shared done checklist holds.
