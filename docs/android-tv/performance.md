# Making the TV app smooth

**Read when:** writing a TV screen with rows, cards or a backdrop, measuring smoothness on the TV, or updating Compose.
**Covers:** what was tried to make Home smooth in Compose, what went wrong, what fixed it, what that costs, and how to measure it.
**How UI code is written:** [UI guide](ui-guide.md). **What the TV app is:** [structure.md](structure.md).

Everything here was tried on 24 December 2026 with a made-up Home on a real TV. Each cause was found in a recording from the TV.

| | |
| --- | --- |
| TV | Xiaomi MiTV-AFMU0: quad Cortex-A55, 2 GB RAM, Android 14 (32-bit), 1920 × 1080 at 60 Hz |
| Build | Release, with R8 and an installed Baseline Profile |
| Libraries | Compose 1.13.0 (BOM 2026.12.00), Coil 3.7.0 |
| Pictures | From files in the app, not from a server |

**The design has changed since.** In the Home that was tested, all rows had the same size. Now the current row is enlarged, the next one is smaller, and details sit below the selected card. What was learned still holds, but the numbers and sizes have to be [measured again](../prototype-plan.md#3-home).

## In short

- **Only what is on screen exists:** the visible rows and one more above and below, and in each row the visible cards and a few more. A large library takes no more memory than a small one.
- **[A row is one element](#an-element-per-card-was-too-slow)** that draws its cards itself.
- **[One loop moves a list](#each-key-press-stopped-the-movement)** and never restarts while a key is held.
- **[Pictures and texts are prepared in the background](#loading-pictures-took-the-processor),** on two threads with a low priority.
- **A held key is not slowed down.** Android repeats it every 50 ms, so Home moves 20 cards or rows a second. A lower speed hides slow code and feels slow.

## What went wrong, and what fixed it

| What we saw | Cause | Fix |
| --- | --- | --- |
| Several frames skipped when moving down | Compose measured all cards of a row in one step | [A row is one element](#an-element-per-card-was-too-slow) |
| The list stood still for a frame at each repeat of the key | Each key press started a new animation | [One loop](#each-key-press-stopped-the-movement) |
| Stutters while pictures load | Decoding used all four cores | [Two threads with a low priority](#loading-pictures-took-the-processor) |
| The backdrop took twice the time of a frame | Four full-screen layers | [One layer](#the-backdrop-was-four-layers) |
| Rows below the first were not prepared | The page scrolled while it opened | [Do not scroll while it opens](#the-page-scrolled-while-it-opened) |
| A stutter at the first key presses | An emoji font arrived and every text was measured again | [Leave the font out](#an-emoji-font-arrived-late) |

### An element per card was too slow

**First try: a `LazyRow` of cards in a `LazyColumn`,** the usual way. `LazyColumn` prepares a row before it is on screen, but only in steps that fit in a frame, and measuring all cards of a row was one step of 25 ms. So the row was never finished: Compose tried again in every frame, and then built the row during the key press.

**Second try: prepare the cards one by one,** with a prefetch strategy of our own, and keep all of Home's rows in memory. For simple posters this removed every stutter longer than one frame. But it used a deprecated part of Compose, and memory grew with the number of rows.

**Then the cards of the design came,** which widen when selected. While Down was held, the main thread needed up to 62 ms for a frame that built rows, and a new row is needed every 50 ms. Most of that was composing and measuring about 9 cards.

**What worked: a row is a title and one `Spacer`.** It has the focus, handles Left, Right and OK, and draws the visible cards in `drawBehind`. Moving a row or widening a card only draws again: nothing is composed or measured.

```kotlin
Spacer(
    Modifier.fillMaxWidth().height(CardHeight)
        .onFocusChanged { /* motion.enter() or motion.leave(), when it changed */ }
        .onKeyEvent {
            val by = when (it.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
            if (by != 0 && it.type == KeyEventType.KeyDown) motion.step(by)
            by != 0 // Also at the ends, so the focus does not leave the row
        }
        .semantics { contentDescription = row.cards[selected].label }
        .drawBehind { drawCards(row.cards, motion, parts) }
        .clickable(null, null) { open(row.cards[motion.selected]) },
)
```

- **The selected card is saved** with `rememberSaveable`, so a row is in the same place after Details or after scrolling away.
- **Setting the same look again must not draw again.** How open each card is and how visible its ring is are kept in a `data class`, so Compose sees that nothing changed. While Down is held, a row that loses the focus has nothing to close and does not animate.
- **Going up to Featured needs `focusRestorer`** on its buttons. A row is as wide as the screen, so Compose would otherwise pick the button closest to its middle, "More info".

The same Home before and after, with a key held at Android's own speed. A stutter is a frame that came at least 8 ms later than Android had planned. One frame lasts 16.7 ms, and a delay of up to 25 ms counts as one frame:

| | One element per card | One element per row |
| --- | --- | --- |
| Hold Right, 1 run | 6 stutters in 180 frames, longest 17 ms | 2 in 182, longest 15 ms |
| Hold Down, Up, Down | 12 in 106, longest 39 ms (1 run) | 4 to 8 in 99 to 111, longest 18 to 31 ms (3 runs) |
| Main thread's time for layout in the Down recording | 394 ms | 95 ms |

The run for holding Right was made just before pictures moved to [their own threads](#loading-pictures-took-the-processor). The runs for holding Down are of the final version.

With rows this light, the page needs only one row (195 dp) more than the screen shows, above and below. A row is ready before it is needed, and is dropped when it is further away:

```kotlin
val nearby = remember { LazyLayoutCacheWindow(ahead = RowHeight, behind = RowHeight) }
LazyColumn(..., cacheWindow = nearby)
```

`LazyLayoutCacheWindow` is still marked experimental. Nothing else here is, and nothing is deprecated.

### Each key press stopped the movement

Each key used to cancel the running animation and start another. An animation spends its first frame at its starting place, so the row stood still for a frame at every repeat of the key: 24 of 248 frames showed nothing new. **Recordings of late frames do not show this,** because no frame was late. Record the scroll position too ([below](#check-that-the-movement-is-even)).

**What worked: one loop runs as long as the list moves,** and a key only changes where it goes. It is used for the page and for the rows. This is the class from the test; in the app, what it moves is passed in as an interface instead of a subclass, as the [code guide](../code-guide.md#composition) asks:

```kotlin
/** Moves something to a place in pixels. A new place only changes where the running loop goes */
abstract class Motion(private val scope: CoroutineScope, protected val remote: Remote) {
    private class Plan(val slide: TargetBasedAnimation<Float, AnimationVector1D>, val length: Long, val each: (Float) -> Unit, val then: () -> Unit)

    private var plan: Plan? = null
    private var began = 0L
    private var lastFrame = 0L
    private var running = false
    private var speed = 0f

    protected abstract fun scrolled(): Int
    /** Runs the loop, and gives it what moves by a number of pixels. For a LazyColumn: list.scroll { loop { scrollBy(it.toFloat()) } } */
    protected abstract suspend fun moving(loop: suspend (by: (Int) -> Unit) -> Unit)

    /** [each] gets how far along the change of the cards is, on every frame. [then] runs on arrival */
    protected fun move(to: Int, spec: FiniteAnimationSpec<Float>, atLeast: Int = 0, each: (Float) -> Unit = {}, then: () -> Unit = {}) {
        val slide = TargetBasedAnimation(spec, Float.VectorConverter, scrolled().toFloat(), to.toFloat(), speed)
        plan = Plan(slide, maxOf(slide.durationNanos, atLeast * MS), each, then)
        began = lastFrame
        if (running) return
        running = true
        scope.launch {
            try {
                moving { by ->
                    withFrameNanos { now -> began = now - FRAME; frame(now, by) } // Moves on the very first frame
                    while (plan != null) withFrameNanos { now -> frame(now, by) }
                }
            } finally { running = false; plan = null; speed = 0f }
        }
    }

    // The work is done inside withFrameNanos. After it, the change would only show in the next frame
    private fun frame(now: Long, by: (Int) -> Unit) {
        val plan = plan ?: return
        val time = now - began
        lastFrame = now
        by(plan.slide.getValueFromNanos(time).roundToInt() - scrolled())
        speed = plan.slide.getVelocityVectorFromNanos(time).value
        plan.each(Ease.transform((time / (DURATION * 1e6f)).coerceIn(0f, 1f)))
        if (time < plan.length) return
        this.plan = null
        speed = 0f
        plan.then()
    }

    /** For a held key: one [step] for every repeat, at an even speed. The list stays about one step behind, so a repeat can come a frame early or late */
    protected fun steady(to: Int, step: Int): FiniteAnimationSpec<Float> {
        val steps = abs(to - scrolled()) / step.toFloat()
        val pace = if (steps < 1.5f) lerp(.6f, .96f, (steps - 1f).coerceAtLeast(0f) * 2) else (.96f + (steps - 1.5f) * .1f).coerceAtMost(1.2f)
        return tween((steps * REPEAT / pace).roundToInt().coerceAtLeast(1), easing = LinearEasing)
    }

    /** For when the key is let go: goes on at the current speed and slows down, without going past [to] */
    protected fun slowDown(to: Int): FiniteAnimationSpec<Float> {
        val rate = maxOf(sqrt(Spring.StiffnessMedium), abs(speed) / abs(to - scrolled()).coerceAtLeast(1)).coerceAtMost(200f)
        return spring(stiffness = rate * rate)
    }
}
```

`DURATION` is 220 and `REPEAT` 50, both in ms. `MS` is 1,000,000 ns and `FRAME` 16,666,667 ns. `Ease` is the design's `CubicBezierEasing(.2f, 0f, 0f, 1f)`.

- **A single press left or right** takes 220 ms with `Ease`. Up and down use `slowDown`.
- **A held key uses `steady`,** and `slowDown` when it reaches the first or last place, so the list does not stop suddenly.
- **Whether a key is held** comes from `repeatCount` in `onPreviewKeyEvent` on the whole page.
- **Compose must not scroll by itself:** `LocalBringIntoViewSpec` gets a `BringIntoViewSpec` that always returns 0.

### Loading pictures took the processor

Decoding used all four cores, and took them from the threads that put the movement on the screen. Three runs of holding Down had 31 stutters. With two threads of a low priority they had 20, though 2 of those were longer than one frame and none were before.

```kotlin
val Background = Executors.newFixedThreadPool(2) { work ->
    Thread { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); work.run() }
}.asCoroutineDispatcher()
```

- **Coil uses it too,** through `ImageLoader.Builder.coroutineContext(Background)`. Requests get the application's context, not the activity's, so none of their work needs the main thread.
- **A row loads its visible cards, one before and three after.** Cards further away are dropped, and their loading is cancelled.
- **Ask for each picture at the size it is drawn.** In the test, a backdrop of 512 × 288 pixels took 0.6 MB, and a row about 8 MB. A logo was 184 × 110.
- **Coil's memory cache has a fixed limit,** 48 MB in the test. It does not grow with the library.
- **Texts on cards are measured there too,** with a `TextMeasurer` that has no cache.
- **Until a picture is there,** the card is a plain dark one.

### The backdrop was four layers

The picture, two gradients and the fade were four full-screen layers, and a frame took the graphics chip about 32 ms. It takes about 13 ms with one layer:

- **The gradients are drawn into the picture once,** when it loads, by a Coil `Transformation`. This makes the backdrop appear about 0.1 s later.
- **It fades through `graphicsLayer`** with `CompositingStrategy.ModulateAlpha`. The default fades a copy of the whole screen. Rows that fade out at the top use the same.

### The page scrolled while it opened

If a `LazyColumn` scrolls while its first rows are being prepared, Compose 1.13 loses one of them and stops preparing the rest. Focusing Featured did this, because the list tried to bring it to the line where rows stop. Featured now starts on that line, so nothing scrolls.

The cause is in Compose, and is unchanged in 1.13.1 and 1.14.0-alpha03.

### An emoji font arrived late

A library that comes with Compose loads an emoji font shortly after launch, and then every text is measured again, during the first key presses. Android 12 has emoji of its own, so the manifest removes the loader:

```xml
<provider android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup" android:exported="false" tools:node="merge">
    <meta-data android:name="androidx.emoji2.text.EmojiCompatInitializer" tools:node="remove" />
</provider>
```

### Smaller things that were needed

- **Read the scroll position only while drawing,** such as inside `graphicsLayer { }`. Reading it anywhere else rebuilds the page in every frame.
- **`focusRestorer` with a remembered position** for the page. Without the position, going back from Details lost the place.
- **A Baseline Profile,** recorded again after larger changes to a screen. An old one does not cover the new code.

## The widening card

Sizes in dp, of a row at its normal size.

- **The backdrop always has the size of the open card,** 256 × 144. A narrow card (96 × 144) shows a part of it, and opening the card slides the picture into place and widens the clip.
- **Scroll and widths change in the same frame,** in whole pixels, by the same loop. With two animations the selected card shakes.
- **The row stops at its end.** It scrolls to `min(index × 108, width of all cards − 864)`, where the width includes the 160 that the open card adds. After that the selection moves right instead.
- **While a key is held, cards stay narrow.** The next one is selected before a card could open. The one it stops at opens.
- **Gradients are made once** for the width of an open card and are clipped, not made again for every width.

## What is left

- **Holding Down is still the weakest.** In the three final runs, 4 of the 18 stutters were longer than one frame.
- **One stutter comes back at every launch,** in the first moment Home scrolls: the graphics chip loads 8 drawing programs, about 8 ms.
- **Single presses** had about one stutter of one frame each, as the movement starts from rest: 8 in 9 presses of Right. This was measured with one element per card, and not again after that.
- **Memory** was 72 MB after moving around Home, measured once.
- **Checked by hand on the TV:** the end of a row, a card without a logo, going to Details and back, going up to Featured and back down, and pictures keeping up while Right is held. No crashes.
- **Not tested:** pictures and rows arriving from a server, a Home with more than 8 rows, and the official app on the same TV. A second TV, a Skyworth GO710FR, looked good but was not measured.

## Downsides

- **Screen readers:** a row is one element, so only the selected card is described. "Card 3 of 12" and reading the other cards need code of ours. Not tried with TalkBack.
- **Mouse and touch:** a click opens the selected card, not the one under the pointer.
- **More code of our own:** drawing, key handling and movement, which Compose would otherwise do and keep up to date. Tests that look for a card as an element do not find it either.
- **Fixed sizes:** the page's movement adds up known heights. A row with another height has to be added to that sum.
- **A fixed repeat of 50 ms.** With a remote or TV that repeats at another speed, the movement becomes less even. The real app should measure the time between repeats.
- **Written for 60 Hz and left to right.** Another refresh rate only affects the first frame of a movement. Languages written from right to left need mirrored rows.
- **Pictures can come late.** With two threads and one row prepared, a fast move can show dark cards for a moment, more so with a slow server.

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

Before measuring:

- **Launch the app once after installing it,** and move around. The first time, the graphics driver compiles its drawing programs, which took up to 0.2 s and does not happen again.
- **Measure at the full speed of a held key,** and several times. Single runs of the same version differed by up to twice as many stutters.

### Check that the movement is even

A list that stands still for a frame is not late, so the query above misses it. Write the position into the recording on every frame, and look at the differences:

```kotlin
Trace.setCounter("scrolled", scrolled().toLong())
```

The recording then also needs `linux.ftrace` with `atrace_apps` set to the app, and the app `<profileable android:shell="true" />` in its manifest. While Right is held, each frame should move about 72 pixels: a card and its gap are 216, and a new one comes every 3 frames.
