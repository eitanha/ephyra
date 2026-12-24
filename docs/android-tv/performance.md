# Making the TV app smooth

**Read when:** writing a TV screen with rows, cards or a backdrop, measuring smoothness on the TV, or updating Compose.
**Covers:** what was tried to make Home smooth in Compose, what went wrong, what fixed it, what that costs, and how to measure it.
**How UI code is written:** [UI guide](ui-guide.md). **What the TV app is:** [structure.md](structure.md).

Everything here was tried on 24 December 2026 with a made-up Home on two real TVs. Each cause was found in a recording from the TV. Home went through three versions:

1. **Posters:** rows of simple posters.
2. **The widening card:** the selected card widens to show its whole backdrop. All rows have the same size.
3. **Two rows:** below the first screen, Home shows the current row, enlarged, and the next one. This is the design's Home, and the one to build.

| | |
| --- | --- |
| TV for versions 1 and 2 | Xiaomi MiTV-AFMU0: quad Cortex-A55, 2 GB RAM, Android 14 (32-bit), 1920 × 1080 at 60 Hz |
| TV for version 3 | Skyworth GO710FR: the same in all of these |
| Build | Release, with R8 and an installed Baseline Profile |
| Libraries | Compose 1.13.0 (BOM 2026.12.00), Coil 3.7.0 |
| Pictures | From files in the app, not from a server |

## In short

- **Only what is near the screen is in memory:** the rows on the screen and one more above and below, and in each row the visible cards and a few more. A large library takes no more memory than a small one.
- **[The rows are one element](#an-element-per-card-was-too-slow)** that draws its cards itself. Going down builds nothing.
- **[One loop moves a list](#each-key-press-stopped-the-movement)** and never restarts while a key is held.
- **[Pictures and texts are prepared in the background](#loading-pictures-took-the-processor),** on two threads with a low priority.
- **[Home rehearses its movement](#the-first-scrolls-froze)** once after opening, behind the backdrop.
- **A held key is not slowed down.** Android repeats it every 50 ms, so Home moves 20 cards or rows a second. A lower speed hides slow code and feels slow.

## What went wrong, and what fixed it

| What we saw | Cause | Fix |
| --- | --- | --- |
| Several frames skipped when moving down | Compose built and measured every card of a new row | [The rows are one element](#an-element-per-card-was-too-slow) |
| The list stood still for a frame at each repeat of the key | Each key press started a new animation | [One loop](#each-key-press-stopped-the-movement) |
| Stutters while pictures load | Decoding used all four cores | [Two threads with a low priority](#loading-pictures-took-the-processor) |
| Freezes of up to 0.3 s in the first scrolls after installing | The TV was building its drawing programs | [Rehearse behind the backdrop](#the-first-scrolls-froze) |
| Stutters once rows changed their size | A shade drawn over every card, and text made again for every size | [Draw both into pictures once](#every-card-had-a-layer-too-many) |
| The backdrop took twice the time of a frame | Four full-screen layers | [One layer](#the-backdrop-was-four-layers) |
| Rows below the first were not prepared | The page scrolled while it opened | [Do not scroll while it opens](#the-page-scrolled-while-it-opened) |
| A stutter at the first key presses | An emoji font arrived and every text was measured again | [Leave the font out](#an-emoji-font-arrived-late) |

### An element per card was too slow

**First try: a `LazyRow` of cards in a `LazyColumn`,** the usual way. `LazyColumn` prepares a row before it is on screen, but only in steps that fit in a frame, and measuring all cards of a row was one step of 25 ms. So the row was never finished: Compose tried again in every frame, and then built the row during the key press.

**Second try: prepare the cards one by one,** with a prefetch strategy of our own, and keep all of Home's rows in memory. For simple posters this removed every stutter longer than one frame. But it used a deprecated part of Compose, and memory grew with the number of rows.

**Then the cards widened.** While Down was held, the main thread needed up to 62 ms for a frame that built rows, and a new row is needed every 50 ms. Most of that was composing and measuring about 9 cards.

**Third try: a row is one element** that draws its cards, in a `LazyColumn` that keeps one more row ready above and below. Moving along a row or widening a card only draws again. A stutter is a frame that came at least 8 ms later than Android had planned. One frame lasts 16.7 ms, and a delay of up to 25 ms counts as one frame:

| | One element per card | One element per row |
| --- | --- | --- |
| Hold Right, 1 run | 6 stutters in 180 frames, longest 17 ms | 2 in 182, longest 15 ms |
| Hold Down, Up, Down | 12 in 106, longest 39 ms (1 run) | 4 to 8 in 99 to 111, longest 18 to 31 ms (3 runs) |
| Main thread's time for layout in the Down recording | 394 ms | 95 ms |

The run for holding Right was made just before pictures moved to [their own threads](#loading-pictures-took-the-processor). The runs for holding Down are of the final version of the widening card.

**What we have now: all rows together are one element.** Two rows that change their size while they move are not a scrolling list, so the `LazyColumn` is gone. All the rows below the first screen are one `Box` that has the focus, handles the arrow keys and OK, and has three layers. "Continue watching" is an element of its own, built the same way with one layer.

- **The three layers take turns.** Each shows one row. A layer that has left at the top shows the row that comes in at the bottom, so going down composes and measures nothing.
- **A layer only draws again when its own row changes.** Moving along the current row does not draw the next row again.
- **Where a row is follows from one number,** the place of Home: 0 is the first screen, 1 the first row, and 1.5 halfway to the second. It decides the height, the size and the fading of each row.

```kotlin
repeat(3) { layer ->
    fun row() = page.at.toInt().let { top -> (top..top + 2).firstOrNull { it % 3 == layer && it in 1..rows.size } }
    Spacer(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val row = row()
                alpha = if (row == null) 0f else between(Alphas, row, page.at)
                if (row != null) translationY = between(Places, row, page.at).dp.toPx()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawBehind {
                val row = row() ?: return@drawBehind
                val grown = (1f - abs(row - page.at)).coerceIn(0f, 1f) // 1 is the current row, 0 the next one
                ready[row]?.let { drawRow(rows[row - 1], motions[row - 1], it, grown) }
            },
    )
}
```

| In dp | Row before | Current row | Next row | Row after it |
| --- | --- | --- | --- | --- |
| Top of the row | −320 | 69 | 360 | 560 |
| Visible | No | Yes | Yes | No |
| Cards, compared with the first screen | 0.896 | 1.3125 | 0.896 | 0.896 |

On the first screen, all rows wait at 560 and are not visible. While Home moves, everything is in between.

- **The place of Home and the selected card of every row are saved** with `rememberSaveable`, so Home is the same after Details.
- **Setting the same look again must not draw again.** How open each card is and how visible its ring is are kept in a `data class`, so Compose sees that nothing changed. While Down is held, a row that loses the focus has nothing to close and does not animate.
- **Say where the focus goes** with `focusProperties`: from the bar down to the page, from "Continue watching" down to the rows, and from the rows up. The rows' element is as big as the screen, so Compose does not find it, or the page, by itself.
- **Going up to Featured needs `focusRestorer`** on its buttons. Otherwise Compose picks the button closest to the middle of the row, "More info".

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
    /** Runs the loop, and gives it what moves by a number of pixels: loop { scroll += it }. For a LazyColumn: list.scroll { loop { scrollBy(it.toFloat()) } } */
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

- **A single press** takes 220 ms with `Ease`, in every direction.
- **A held key uses `steady`,** and `slowDown` when it reaches the first or last place, so the list does not stop suddenly.
- **Whether a key is held** comes from `repeatCount` in `onPreviewKeyEvent` on the whole page.
- **In a `LazyColumn`, Compose must not scroll by itself:** `LocalBringIntoViewSpec` gets a `BringIntoViewSpec` that always returns 0.

### Loading pictures took the processor

Decoding used all four cores, and took them from the threads that put the movement on the screen. Three runs of holding Down had 31 stutters. With two threads of a low priority they had 20, though 2 of those were longer than one frame and none were before.

```kotlin
val Background = Executors.newFixedThreadPool(2) { work ->
    Thread { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); work.run() }
}.asCoroutineDispatcher()
```

- **Coil uses it too,** through `ImageLoader.Builder.coroutineContext(Background)`. Requests get the application's context, not the activity's, so none of their work needs the main thread.
- **The current row loads its visible cards, one before and three after.** The next row loads its visible cards. The row above and the one after the next load as many as they show first. Everything else is dropped, and its loading is cancelled.
- **Ask for each picture at the biggest size it is drawn:** 672 × 378 pixels for a backdrop in the rows, and 512 × 288 in "Continue watching". A backdrop in the rows takes 1 MB.
- **Coil's memory cache has a fixed limit of 48 MB.** It does not grow with the library.
- **Texts are measured there too,** with a `TextMeasurer` that has no cache, and [titles](#every-card-had-a-layer-too-many) are drawn into their pictures.
- **Until a picture is there,** the card is a plain dark one.

### The first scrolls froze

The first time the graphics chip draws something in a new way, it needs a program for it. The very first time, the TV has to build each of them, about 50 ms, and stores them. Home needs 16 of them to move, so the first scrolls froze again and again, and then it was smooth.

**What worked: Home draws its movement once after opening,** while it stands still. Nobody sees it, because it is behind the backdrop:

- **What it draws:** Featured, "Continue watching" and a row, in 14 steps of 60 ms. It draws them half faded and not faded, in the sizes between next and current, and with a card opening and closing.
- **Between two pixels too.** Moving things have soft edges, which need programs of their own. Drawn only on whole pixels, 3 or 4 were still missing.
- **It starts when the backdrop has loaded,** which hides it, and its own pictures too.
- **Any key stops it,** so it does not get in the way.

The real app can do the same behind its loading screen. A screen that moves in new ways needs a rehearsal of its own.

The first scrolls the very first time the app is used, with its storage cleared before every run:

| | Without the rehearsal, 2 runs | With it, 3 runs |
| --- | --- | --- |
| Drawing programs built during the scrolls | 16, together 0.8 s | 0, 0 and 1 |
| Longest freeze | 265 and 290 ms | 36 to 50 ms |

When the programs are already there, the rehearsal makes no measurable difference. Pressing a key as soon as the app opens gives 6 or 7 stutters in about 82 frames with it, and 5 or 6 without it.

### Every card had a layer too many

Once rows changed their size while moving, two things on the cards cost too much in every frame. Both became part of a picture:

- **The dark shade under the logo is drawn into the picture once,** when it loads. Drawn over every card, it was one more layer for the graphics chip in every frame.
- **Titles that change size are pictures too:** the titles of rows, and of cards without a logo. Text has to be made again, letter by letter, for every size it goes through.

With both, holding Down went from 19 stutters in 81 frames to 8 in 100, and single presses from 11 in 61 to 3 in 69.

### The backdrop was four layers

The picture, two gradients and the fade were four full-screen layers, and a frame took the graphics chip about 32 ms. It takes about 13 ms with one layer:

- **The gradients are drawn into the picture once,** when it loads, by a Coil `Transformation`. This makes the backdrop appear about 0.1 s later.
- **It fades through `graphicsLayer`** with `CompositingStrategy.ModulateAlpha`. The default fades a copy of the whole screen. The first screen and the rows use the same.

### The page scrolled while it opened

This is for screens with a `LazyColumn`. Home no longer has one.

If a `LazyColumn` scrolls while its first rows are being prepared, Compose 1.13 loses one of them and stops preparing the rest. In the first two versions, focusing Featured did this, because the list tried to bring it to the line where rows stop. Featured then started on that line, so nothing scrolled.

The cause is in Compose, and is unchanged in 1.13.1 and 1.14.0-alpha03.

### An emoji font arrived late

A library that comes with Compose loads an emoji font shortly after launch, and then every text is measured again, during the first key presses. Android 12 has emoji of its own, so the manifest removes the loader:

```xml
<provider android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup" android:exported="false" tools:node="merge">
    <meta-data android:name="androidx.emoji2.text.EmojiCompatInitializer" tools:node="remove" />
</provider>
```

<<<<<<< HEAD:docs/android-tv/performance.md
### Smaller things that were needed
=======
### Draw the backdrop as one layer

The picture, two gradients and the fade were four full-screen layers, and a frame took the graphics chip about 32 ms. It takes about 13 ms with one layer:

- **The gradients are drawn into the picture once,** when it loads, by a Coil `Transformation`. This makes the backdrop appear about 0.1 s later.
- **It fades through `graphicsLayer`** with `CompositingStrategy.ModulateAlpha`. The default fades a copy of the whole screen. The first screen and the rows use the same.

### Also needed
>>>>>>> origin/main:docs/android-tv/compose-test.md

- **Read the scroll position only while drawing,** such as inside `graphicsLayer { }`. Reading it anywhere else rebuilds the page in every frame.
- **`focusRestorer` with a remembered position** for the page. Without the position, going back from Details lost the place.
- **A Baseline Profile,** recorded again after larger changes to a screen. An old one does not cover the new code.

## The widening card

Sizes in dp, as on the first screen. In the rows, the canvas makes the whole card bigger or smaller, but not its corners and its ring.

- **The backdrop always has the size of the open card,** 256 × 144. A narrow card (96 × 144) shows a part of it, and opening the card slides the picture into place and widens the clip. So one picture is enough.
- **Scroll and widths change in the same frame,** by the same loop. With two animations the selected card shakes.
- **The row stops at its end.** It scrolls to `min(index × 108, width of all cards − 864)`, where the width includes the 160 that the open card adds. After that the selection moves right instead.
- **While a key is held, cards stay narrow** and there are no details under them. The next one is selected before a card could open. The one it stops at opens.

## How smooth it is now

Both versions on the Skyworth TV, with the same key presses. Each cell has the stutters of one frame, the longer ones, and the frames shown:

| | Before: rows of one size | Now: two rows |
| --- | --- | --- |
| Hold Down, Up, Down, first run | 11 + 3 of 83, longest 84 ms | 7 + 1 of 105, longest 30 ms |
| The same, second run | 8 + 2 of 98, longest 34 ms | 6 + 1 of 96, longest 103 ms |
| Hold Right, 1 run | 8 + 2 of 153, longest 39 ms | 2 + 1 of 147, longest 29 ms |
| 6 single presses, 1 run | 4 + 2 of 67, longest 39 ms | 8 + 0 of 70, longest 24 ms |
| Memory after holding Right | 65 MB | 61 MB |

- **It does not meet the [budget](../structure.md#performance-budgets) yet.** Every run with a held key still had one stutter longer than one frame. Single presses had none.
- **About as smooth as the version before,** although its cards are bigger. With so few runs, small differences mean nothing.
- **The 103 ms** were a drawing program that the [rehearsal](#the-first-scrolls-froze) had missed. It is built once and does not come back.
- **Launch until the first frame** took 529 to 599 ms.
- **Checked by hand on the TV:** the end of a row, cards without a logo, going to Details and back, going up to the first screen and the bar and down again, and pictures keeping up while Right is held. No crashes.
- **Not tested:** pictures and rows arriving from a server, a Home with more than 8 rows, two rows on the Xiaomi TV, and the official app. Compare with it in [step 6 of the prototype plan](../prototype-plan.md#6-measure).

## Downsides

- **Screen readers:** the rows are one element, so only the selected card and its row are described. "Card 3 of 12" and reading the other cards need code of ours. Not tried with TalkBack.
- **Mouse and touch:** a click opens the selected card, not the one under the pointer.
- **More code of our own:** drawing, key handling and movement, which Compose would otherwise do and keep up to date. Tests that look for a card as an element do not find it either.
- **Fixed sizes:** all rows have the same height and the same kind of card. Another kind of row needs its own drawing and places.
- **The rehearsal has to be kept up to date.** If Home gets a new way of moving and the rehearsal does not, the freezes come back, and only on a TV that has not used the app before.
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

- **Launch the app once after installing it,** and move around, so the TV has [its drawing programs](#the-first-scrolls-froze). To measure the very first use instead, clear the app's storage with `adb shell pm clear`. Installing the same version again is not enough. A program that is built shows up as `cache_miss` in a recording of `gfx`.
- **Count from the first key press.** The rehearsal also has late frames, which nobody sees.
- **Measure at the full speed of a held key,** and several times. Single runs of the same version differed by up to twice as many stutters.

### Check that the movement is even

A list that stands still for a frame is not late, so the query above misses it. Write the position into the recording on every frame, and look at the differences:

```kotlin
Trace.setCounter("scrolled", scrolled().toLong())
```

The recording then also needs `linux.ftrace` with `atrace_apps` set to the app, and the app `<profileable android:shell="true" />` in its manifest. While Right is held, each frame should move a third of a card and its gap, because a new one comes every 3 frames: 72 pixels in "Continue watching" and 92 in the current row. Give the page and the rows a counter each.
