# Compose on the TV: test report

**Read when:** writing a TV screen with rows or a backdrop, measuring smoothness on the TV, or updating Compose.
**Covers:** how Compose and Views compared on the TV, what made Compose smooth, and how to measure it.
**The choice that came out of it:** [structure.md](structure.md#decisions).

Tested on 24 December 2026. The same made-up Home was built twice, in Compose and in Views: Featured with its backdrop, "Continue watching", 7 rows of 100 posters, and a Details page.

| | |
| --- | --- |
| TV | Xiaomi MiTV-AFMU0: quad Cortex-A55, 2 GB RAM, Android 14 (32-bit), 1920 × 1080 at 60 Hz |
| Build | Release, with R8 and an installed Baseline Profile |
| Libraries | Compose 1.13.0 (BOM 2026.12.00), Coil 3.7.0, `leanback-grid` 1.0.0, RecyclerView 1.4.0 |
| Pictures | From files in the app, not from a server |

## Results

A stutter is a frame that came at least 8 ms later than Android had planned. One frame lasts 16.7 ms, and a delay of up to 25 ms counts as one frame. Each movement was measured 5 times per app, in turns.

| | Compose | Views |
| --- | --- | --- |
| Hold Right: stutters longer than one frame | None | 1, in one of 5 runs |
| Hold Down, Up, Down: the same | None | 1 to 5 per run |
| 7 single presses of Down: the same | None | 3 to 6 per run |
| Longest delay | 21 ms | 43 ms |
| Launch until every picture on the first screen shows, middle of 4 runs | 0.56 s (0.54 to 0.66) | 0.47 s (0.41 to 0.61) |
| Memory after some scrolling, 2 runs | 86 MB | 68 MB |
| Focus after opening a movie, going back, and scrolling away and back | Same movie | Same movie |

- **Shorter stutters remain in Compose:** 1 to 3 per run holding Right, 6 to 13 holding Down and Up, and 7 or 8 in 7 single presses. In the single presses they come as the movement starts, mainly because the graphics chip wakes up from rest.
- **Only Compose was tuned.** This shows that Compose is good enough, not that Views cannot be better.
- **Not tested:** pictures and rows arriving from a server, a Home with many more rows, and the official app's start and memory. Compare with those in [step 7 of the prototype plan](../prototype-plan.md#7-measure).

## What made Compose smooth

At first Compose also skipped several frames in a row when moving down. Each cause below was found in a trace and fixed in a way the real app can use.

### Measure the cards of a row one by one

`LazyColumn` prepares rows before they are on screen, but only in steps that fit in a frame. It measures all the cards of a row in one step, which took 25 ms. So the row was never finished: Compose tried again in every frame, and then built the row during the key press.

Each row's `LazyRow` gets this strategy, which makes every card its own step:

```kotlin
/** Prepares the cards of a row one by one while the row is still off screen, measuring each of them too */
@Suppress("DEPRECATION") // The replacement, LazyLayoutCacheWindow, cannot measure the cards of a row ahead of time
class CardByCard(private val firstGuess: Int) : LazyListPrefetchStrategy by LazyListPrefetchStrategy() {
    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) {
        val count = if (nestedPrefetchItemCount > 0) nestedPrefetchItemCount else firstGuess
        // The limits a LazyRow in a column gives its cards. With others, Compose would measure them again
        repeat(count) { schedulePrecompositionAndPremeasure(firstVisibleItemIndex + it, Constraints()) }
    }
}
```

The page's `LazyColumn` gets a `LazyLayoutCacheWindow` large enough for all of Home's rows (2500 dp each way), so a row is built once and then kept.

### Do not scroll while the page opens

If the list scrolls while its first rows are being prepared, Compose loses one of them and stops preparing the rest. Focusing Featured did this, because the list tried to bring it to the line where rows stop. Featured now starts on that line, so nothing scrolls.

### Leave out the emoji loader

A library that comes with Compose loads an emoji font shortly after launch, and then every text is measured again: 17 per row, during the first key presses. Android 12 has emoji of its own, so the manifest removes the loader:

```xml
<provider android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup" android:exported="false" tools:node="merge">
    <meta-data android:name="androidx.emoji2.text.EmojiCompatInitializer" tools:node="remove" />
</provider>
```

### Draw the backdrop as one layer

The picture, two gradients and the fade were four full-screen layers, and a frame took the graphics chip about 32 ms. It takes about 13 ms with one layer:

- **The gradients are drawn into the picture once,** when it loads, by a Coil `Transformation`. This makes the backdrop appear about 0.1 s later.
- **It fades through `graphicsLayer`** with `CompositingStrategy.ModulateAlpha`. The default fades a copy of the whole screen.

### Also needed

- **Read the scroll position only while drawing,** such as inside `graphicsLayer { }`. Reading it anywhere else rebuilds the page in every frame.
- **The focused look is an `IndicationNodeFactory`.** Compose creates it only for the card with the focus, and it only redraws.
- **`focusRestorer` with a remembered position** in each list. Without the position, going back from Details lost the place.
- **A Baseline Profile,** recorded again after larger changes to a screen.

The two problems with preparing rows are in Compose itself. The code behind them is unchanged in 1.13.1 and 1.14.0-alpha03. When updating Compose, check whether they are fixed and these workarounds can go.

## Measuring smoothness

`dumpsys gfxinfo` misleads on this TV: its times include waiting in a queue, and jump between about 11 and 23 ms while the screen shows the same. Use Android's own record of when each frame was planned and shown.

1. Record while moving with the remote. A key must really be held down, for example with `adb shell uinput`. `adb shell input` only sends single presses.

```bash
adb shell perfetto --txt -c - -o /data/misc/perfetto-traces/frames.pb <<'END'
buffers: { size_kb: 32768 }
data_sources: { config { name: "android.surfaceflinger.frametimeline" } }
duration_ms: 8000
END
```

2. Copy it with `adb exec-out cat`, and run this in Perfetto's `trace_processor`. It compares each gap between frames with the planned gap, so a pause with nothing to draw does not count:

```sql
with frame as (
  select a.ts + a.dur as shown, e.ts + e.dur as planned
  from actual_frame_timeline_slice a
  join expected_frame_timeline_slice e on a.surface_frame_token = e.surface_frame_token and a.upid = e.upid
  where a.layer_name glob '*<app>*' and a.present_type != 'Dropped Frame'
  group by a.surface_frame_token
), delay as (
  select ((shown - lag(shown) over (order by shown)) - (planned - lag(planned) over (order by shown))) / 1e6 as ms
  from frame
)
select count(*) as frames, sum(ms between 8 and 25) as one_frame, sum(ms > 25) as longer, max(ms) as longest from delay;
```

Launch the app once after installing it and before measuring. The first time, the graphics driver compiles its drawing programs, which took over 100 ms and does not happen again.
