# Making the TV app smooth

**Read when:** writing a TV screen with rows, cards or a backdrop, measuring smoothness on the TV, or updating Compose.
**Covers:** what was tried to make Home smooth in Compose, what went wrong, what fixed it, what that costs, and how to measure it.
**How UI code is written:** [UI guide](ui-guide.md). **What the TV app is:** [structure.md](structure.md).

Everything here was first tried on 24 December 2026 in a test app with a made-up Home, on two real TVs. Each cause was found in a recording from the TV. The app's own Home is [built from it](#how-smooth-it-is-now). The test's Home went through three versions:

1. **Posters:** rows of simple posters.
2. **The widening card:** the selected card widens to show its whole backdrop. All rows have the same size.
3. **Two rows:** below the first screen, Home shows the current row, enlarged, and the next one. This is the design's Home, and the one the app has.

| | |
| --- | --- |
| TV for versions 1 and 2 | Xiaomi MiTV-AFMU0: quad Cortex-A55, 2 GB RAM, Android 14 (32-bit), 1920 × 1080 at 60 Hz |
| TV for version 3 | Skyworth GO710FR: the same in all of these |
| Build | Release, with R8 and an installed Baseline Profile |
| Libraries | Compose 1.13.0 (BOM 2026.12.00), Coil 3.7.0 |
| Pictures | From files in the test app. The app's own Home gets them from a server |

## In short

- **Only what is near the screen is in memory:** the rows on the screen and one more above and below, and in each row the visible cards and a few more. A large library takes no more memory than a small one.
- **[The rows are one element](#an-element-per-card-was-too-slow)** that draws its cards itself. Going down builds nothing.
- **[One loop moves a list](#each-key-press-stopped-the-movement)** and never restarts while a key is held.
- **[Pictures and texts are prepared in the background](#loading-pictures-took-the-processor),** on two threads with a low priority.
- **[Home rehearses its movement](#the-first-scrolls-froze)** once after opening, behind a curtain.
- **[All of this is a rule for every page](ui-guide.md#always-make-it-fast),** not only for Home.
- **A held key is not slowed down.** Android repeats it about every 50 ms, so Home moves about 20 cards or rows a second. A lower speed hides slow code and feels slow.

## What went wrong, and what fixed it

| What we saw | Cause | Fix |
| --- | --- | --- |
| Several frames skipped when moving down | Compose built and measured every card of a new row | [The rows are one element](#an-element-per-card-was-too-slow) |
| The list stood still for a frame at each repeat of the key | Each key press started a new animation | [One loop](#each-key-press-stopped-the-movement) |
| Stutters while pictures load | Decoding used all four cores | [Two threads with a low priority](#loading-pictures-took-the-processor) |
| Freezes of up to 0.3 s in the first scrolls after installing | The TV was building its drawing programs | [Rehearse behind a curtain](#the-first-scrolls-froze) |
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

**What we have now: all rows together are one element.** Two rows that change their size while they move are not a scrolling list, so the `LazyColumn` is gone. All of Home's rows are one `Box` that has the focus, handles the arrow keys and OK, and has three layers. Until 25 December 2026 "Continue watching" was an element of its own on the first screen. Now it is the first of these rows.

- **The three layers take turns.** Each shows one row. A layer that has left at the top shows the row that comes in at the bottom, so going down composes and measures nothing.
- **A layer only draws again when its own row changes.** Moving along the current row does not draw the next row again.
- **Where a row is follows from one number,** the place of Home: 0 is the first screen, 1 the first row, and 1.5 halfway to the second. It decides the height, the size and the fading of each row.

The code is in [`HomeRows.kt`](../../android/app-tv/src/main/kotlin/ephyra/tv/home/HomeRows.kt), and the cards are drawn in [`HomeCard.kt`](../../android/app-tv/src/main/kotlin/ephyra/tv/home/HomeCard.kt).

| In dp | Row before | Current row | Next row | Row after it |
| --- | --- | --- | --- | --- |
| Top of the row | −320 | 69 | 360 | 560 |
| Visible | No | Yes | Yes | No |
| Cards, compared with the first screen | 0.896 | 1.3125 | 0.896 | 0.896 |

On the first screen the first row looks in at 462, with cards of the size 1. The others wait at 560 and are not visible. While Home moves, everything is in between.

- **The place of Home and the selected card of every row are saved** with `rememberSaveable`, so Home is the same after Details.
- **Setting the same look again must not draw again.** How open each card is and how visible its ring is are kept in a `data class`, so Compose sees that nothing changed. While Down is held, a row that loses the focus has nothing to close and does not animate.
- **Say where the focus goes** with `focusProperties`: from the bar down to the page, from the buttons of Featured down to the rows, and from the rows up. The rows' element is as big as the screen, so Compose does not find it, or the page, by itself.
- **Going up to Featured needs [`Parts`](ui-guide.md#focus)** on its buttons. Otherwise Compose picks the button closest to the middle of the row, "More info".

### Each key press stopped the movement

Each key used to cancel the running animation and start another. An animation spends its first frame at its starting place, so the row stood still for a frame at every repeat of the key: 24 of 248 frames showed nothing new. **Recordings of late frames do not show this,** because no frame was late. Record the scroll position too ([below](#check-that-the-movement-is-even)).

**What worked: one loop runs as long as the list moves,** and a key only changes where it goes. This is [`Motion`](../../android/app-tv/src/main/kotlin/ephyra/tv/ui/Motion.kt). The page has one, and so does each row:

- **It moves on the very first frame,** as if it had begun one frame earlier.
- **It works inside `withFrameNanos`.** After it, a change would only show in the next frame.
- **A new place on the way keeps the current speed,** so nothing jerks. A key that comes again before the last movement has ended uses `slowDown`.
- **A single press** takes 220 ms with the design's easing, in every direction.
- **A held key uses `steady`:** one step for every repeat, at an even speed. The list stays about one step behind, so a repeat can come a frame early or late. At the first or last place, and when the key is let go, `slowDown` takes over, so the list does not stop suddenly.
- **`Motion` chooses between these three,** so Home, the rows of cards, the grid and the sections of Details all move alike. They only say where to go, how long one step is, and whether there is more after it. An open card on Home counts as the end, because the row stops there.
- **`Remote` measures how fast the key repeats,** since a remote or TV can differ from Android's 50 ms.
- **With animations turned off** in Android's settings, it jumps to the end.
- **Whether a key is held** comes from `repeatCount` in `onPreviewKeyEvent` on the whole page.
- **In a `LazyColumn`, Compose must not scroll by itself:** `LocalBringIntoViewSpec` gets a `BringIntoViewSpec` that always returns 0.

### Loading pictures took the processor

Decoding used all four cores, and took them from the threads that put the movement on the screen. Three runs of holding Down had 31 stutters. With two threads of a low priority they had 20, though 2 of those were longer than one frame and none were before.

```kotlin
val IMAGE_DISPATCHER = Executors.newFixedThreadPool(2) { work ->
    Thread { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); work.run() }
}.asCoroutineDispatcher()
```

- **Coil loads and decodes there too,** through `fetcherCoroutineContext` and `decoderCoroutineContext`. It only looks into its memory on the thread that asks, so a picture that is there shows [in the first frame](../android-shared/structure.md#the-first-screen). The cards ask from `IMAGE_DISPATCHER`. Requests get the application's context, not the activity's, so nothing else of them needs the main thread.
- **The current row loads its visible cards, one before and three after.** The next row loads its visible cards. The row above and the one after the next load as many as they show first. Everything else is dropped, and its loading is cancelled.
- **Ask for each picture at the biggest size it is drawn:** 672 × 378 pixels for a backdrop in the rows, which takes 1 MB.
- **Coil's memory cache has a fixed limit of 48 MB.** It does not grow with the library.
- **Texts are measured there too,** with a `TextMeasurer` that has no cache, and [titles](#every-card-had-a-layer-too-many) are drawn into their pictures.
- **Until a picture is there,** the card is a plain dark one.

### The first scrolls froze

The first time the graphics chip draws something in a new way, it needs a program for it. The very first time, the TV has to build each of them, about 50 ms, and stores them. Home needs 16 of them to move, so the first scrolls froze again and again, and then it was smooth.

**What worked: Home draws its movement once after opening,** while it stands still. Nobody sees it, because it is behind a curtain in the color of the page:

- **What it draws:** Featured, the first row and the last, in 24 steps of 60 ms. It draws them half faded and not faded, in all the sizes on the way to the current one, with a card opening and closing, and with cards that have no picture yet.
- **Each layer in its own rhythm.** The graphics chip draws things of several layers together, and a mixture of faded and not faded is a program of its own.
- **Between two pixels too.** Moving things have soft edges, which need programs of their own. Drawn only on whole pixels, 3 or 4 were still missing.
- **It starts when the picture of Featured has loaded,** and its own pictures too. The curtain is a gradient, because the graphics chip leaves out everything under a plain color.
- **Any key stops it,** so it does not get in the way.

A screen that moves in new ways needs a rehearsal of its own. The [grid of posters](#the-grid-of-posters) has one.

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

The picture, two gradients and the fade were four full-screen layers, and a frame took the graphics chip about 32 ms. It took about 13 ms with one layer. Details still has such a backdrop. On Home, the picture of Featured is smaller now, but is made the same way:

- **The gradients are drawn into the picture once,** when it loads. The Coil `Transformation` that crops the picture to its size draws them too, in `Cropped.kt`. This makes the backdrop appear about 0.1 s later.
- **It fades through `graphicsLayer`** with `CompositingStrategy.ModulateAlpha`. The default fades a copy of the whole screen. What fades on the first screen and in the rows uses the same.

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

### Smaller things that were needed

- **Read the scroll position only while drawing,** such as inside `graphicsLayer { }`. Reading it anywhere else rebuilds the page in every frame.
- **A remembered place** for the page and for each row, in `Places`. Without it, going back from Details lost the place.
- **A Baseline Profile** that [covers every page](#the-profile-must-cover-every-page).

## The grid of posters

Movies, TV Shows and See all show all of a library, 7 posters in a line. The first version was a `LazyColumn` with an element for each poster. With 1,200 movies on the Skyworth TV, holding Down went on about 10 lines a second in place of 20, with 10 late frames in 59, one of them 209 ms, and at the end nothing had the focus any more.

**So the grid is built as Home is:** one element that has the focus and draws the posters, moved by the same [loop](#each-key-press-stopped-the-movement).

- **Five layers take turns showing the lines,** one more than can be on the screen at once.
- **The texts of a line are measured first, then its pictures load,** both [in the background](#loading-pictures-took-the-processor). Only the lines on the screen and one above and below are ready.
- **Each poster is a layer of its own.** [Why](#one-change-drew-everything-again).
- **The corners are cut into the picture** when it loads, so nothing is clipped while drawing.
- **While a key is held, the ring goes over at once,** since the next poster comes before it could fade.
- **A longer list changes nothing on the screen.** Where each line is, is worked out again for the whole list, but no line that is shown is made again.
- **It rehearses once after opening,** like [Home](#the-first-scrolls-froze). It happens under the grid, behind the same curtain.

### One change drew everything again

In an emulator the grid had 6 late frames in 264. On the TV, the same version had about 40 in 240. **An emulator has the computer's fast processor and hides all of this.** Three things were wrong:

- **Every line was drawn again for every step and every picture.** Which poster has the remote was one state that all lines read, so each step drew 35 posters and 70 texts again, for 10 ms of a frame on average and up to 36. Now each poster is a layer of its own, and is only drawn again when something on it changes.
- **Every poster had values that depended on the scroll position,** each a `derivedStateOf`. Compose has to work each of them out again to find out that it did not change: a third of the main thread's time. Now the loop that moves the grid sets plain values on each layer, `ShownLine`. Setting the same value again does nothing.
- **A poster got its texts one by one,** and was drawn for each. Now they are one state.

| Holding Down, then Up, through 1,200 movies on the Skyworth TV | Late frames | Later than one frame |
| --- | --- | --- |
| Before | 42 of 236, 39 of 246 | 5, 3 |
| A layer for each poster | 22 of 281 | 2 |
| Without `derivedStateOf` | 9 of 298 | 1 |
| With [a profile that covers it](#the-profile-must-cover-every-page) | 7 of 301 | 0 |

Its rehearsal works: in the first scrolls after installing, the TV had no drawing program to build.

## Details

Its rows were a `LazyRow` with an element for each card. That was 13 late frames in 119 while Right was held, 7 or 8 in 91 from section to section, and a freeze of 66 to 100 ms when a page opened.

- **A row is now a [`CardRow`](ui-guide.md#rows-of-cards),** built as the grid is: one element, layers that take turns, one loop, and the pictures and texts made in the background.
- **The page itself moves with [`Motion`](#each-key-press-stopped-the-movement)** too, in place of an animation for each section.

| Late frames on the Skyworth TV | Before | Now |
| --- | --- | --- |
| Right held, then Left | 13 of 119, 2 of them later than one frame | 0 of 95 |
| Down and up through the sections | 7 of 91 and 8 of 91 | 2 of 86, none later than one frame |
| Opening the page | 5 or 6, up to 66 and 100 ms | 3, up to 67 ms |

Opening still has a freeze of about 0.07 s, while nothing on the screen moves. In the same run, the grid had 10 late frames of 296, 1 of them later than one frame, and Home 1 or 2 in each test. The app took 128 MB of memory (PSS) after all of it and some seconds of a film.

## The profile must cover every page

A Baseline Profile holds what ran while it was recorded. The first one was recorded on Home only, so Movies and Details ran uncompiled the first time.

- **`profile.sh` goes to every page.** At its end it says how much it has of each, which has to be hundreds.
- **An emulator is good enough to record on.** The profile only says what runs, not how fast. Look at the screen while it records: when a page changes, the keys in the script have to change too. It stops by itself when it is no longer in the app.
- **It saves after every page.** Android only stores what ran shortly before, so with one save at the end, all of Movies was missing.

## The widening card

Sizes in dp, as on the first screen. In the rows, the canvas makes the whole card bigger or smaller, but not its corners and its ring.

- **The backdrop always has the size of the open card,** 256 × 144. A narrow card (96 × 144) shows a part of it, and opening the card slides the picture into place and widens the clip. So one picture is enough.
- **Scroll and widths change in the same frame,** by the same loop. With two animations the selected card shakes.
- **The row stops at its end.** It scrolls to `min(index × 108, width of all cards − 864)`, where the width includes the 160 that the open card adds. After that the selection moves right instead.
- **While a key is held, cards stay narrow** and there are no details under them. The next one is selected before a card could open. The one it stops at opens.

## How smooth it is now

The app's Home and the test app, on the Skyworth TV with the same key presses, in turns. Each cell has the stutters of one frame, the longer ones, and the frames shown, for 2 runs:

| | Test app | Home, made-up server |
| --- | --- | --- |
| Hold Down, Up, Down | 5 + 0 of 164, 2 + 0 of 163 | 3 + 0 of 164, 4 + 0 of 164 |
| Hold Right, then Left | 1 + 0 of 235, 1 + 0 of 235 | 2 + 0 of 236, 1 + 0 of 236 |
| 8 single presses | 4 + 0 of 113, 3 + 0 of 113 | 3 + 0 of 110, 3 + 0 of 110 |

- **As smooth as the test app,** also with its pictures and rows coming from a server, on the same network.
- **With a real library** on a real server, holding Down, Up, Down gave 1 or 2 stutters of one frame in 122 frames, in 4 runs. That library has few rows.
- **The Baseline Profile matters.** Without it installed, the same runs had 2 or 3 stutters longer than one frame.
- **The very first use can still have a freeze or two of about 50 ms,** for a drawing program that the [rehearsal](#the-first-scrolls-froze) missed. Its last change, a rhythm for each layer, was not measured on a first use.
- **Launch until the first frame** took 334 to 454 ms.
- **Checked by hand on the TV:** cards without a logo, a backdrop or any picture, a slow server, a server that is gone and comes back, going to another page and back, and Android stopping the app.
- **Every page, on 25 December 2026,** after the changes to how Home opens and how everything moves. One run of `smooth.py` with the [mock server](../mock-server.md):

  | Test | Late frames | Later than one frame | The longest |
  | --- | --- | --- | --- |
  | Home: hold Down, Up, Down | 5 of 197 | 0 | 19 ms |
  | Home: hold Right, then Left | 1 of 163 | 0 | 22 ms |
  | Home: 8 single presses | 4 of 110 | 0 | 21 ms |
  | Home: its first row | 1 of 120 | 0 | 21 ms |
  | Movies: hold Down, then Up | 2 of 60 | 0 | 18 ms |
  | Details: down and up through the sections | 2 of 106 | 0 | 17 ms |
  | Details: hold Right, then Left | 0 of 83 | 0 | 5 ms |
  | Details: opening the page | 0 to 3 of about 19, in 4 runs | 2 in each | 94 to 120 ms |

  Only opening a page is worse than before. That is EPH-2 on Linear.
- **Not tested:** the memory of the app's Home (the test app took 61 MB after holding Right), the Xiaomi TV, and the official app. Compare with it in [step 6 of the prototype plan](../prototype-plan.md#6-measure).

## What subtitles cost

The same film of 1080p with each kind, on the Skyworth TV, for about 16 seconds each, from `play.py`:

| | Styled | Plain | None |
| --- | --- | --- | --- |
| Pictures of the film that were missing | 2 of 400 | 1 of 397 | 2 of 398 |
| Late frames of the page | 4 of 575, none later than one frame | 0 of 6 | Nothing to draw |
| Processor, of its four cores | 1.3 | 0.3 | 0.3 |

- **The styled ones are a hard case:** a song that fills up, a sign that moves and one that spins, all of them in every frame.
- **Memory does not grow.** Over a whole film of 2 minutes with styled subtitles, the app stayed at 145 MB from the 12th second on. Of that, 48 MB was native memory, where libass keeps its letters. With plain subtitles that was 22 MB.
- **Not tested:** a real film with many signs at once, and one in 4K.

## Downsides

- **Screen readers:** the rows are one element, so only the selected card and its row are described. "Card 3 of 12" and reading the other cards need code of ours. Not tried with TalkBack.
- **Mouse and touch:** a click opens the selected card, not the one under the pointer.
- **More code of our own:** drawing, key handling and movement, which Compose would otherwise do and keep up to date. Tests that look for a card as an element do not find it either.
- **Fixed sizes:** all rows have the same height and the same kind of card. Another kind of row needs its own drawing and places.
- **The rehearsal has to be kept up to date.** If Home gets a new way of moving and the rehearsal does not, the freezes come back, and only on a TV that has not used the app before.
- **Written for 60 Hz and left to right.** Another refresh rate only affects the first frame of a movement. Languages written from right to left need mirrored rows.
- **Pictures can come late.** With two threads and one row prepared, a fast move can show dark cards for a moment, more so with a slow server.

## Measuring smoothness

**When:** after a change that can affect how the UI performs, and only to see that it did not get worse. A change of texts, of the core or of anything else that does not draw or move needs no run.

The scripts are in [`android/app-tv/measure`](../../android/app-tv/measure). They install a second copy of the app next to the one in use, with `-Psuffix=.measure`. Sign in there once, to the [mock server](../mock-server.md), and let it be the first in "Who's watching". It has the same titles every time, so numbers from two days can be compared.

| Script | What it does |
| --- | --- |
| `install.sh` | Installs the release with its Baseline Profile compiled, as an app store would |
| `smooth.py` | Moves around Home, Movies and a Details page, and counts the late frames and the frames in which nothing moved. About a minute |
| `play.py` | Plays the same film with styled subtitles, plain ones and none, and counts the pictures that were missing, the late frames, the processor time and the memory. About a minute and a half |
| `start.py` | Starts any app cold, also the official one, and says when its first frame shows, when the screen stops changing, and its memory. From a recording of the screen |
| `profile.sh` | Records the Baseline Profile of every page, from the `record` build. Plays something, so use the mock server |
| `remote.py` | Presses or really holds a key: `remote.py hold:RIGHT:2000 wait:500 press:OK` |

What they do, and why:

`dumpsys gfxinfo` misleads on this TV: its times include waiting in a queue, and jump between about 11 and 23 ms while the screen shows the same. Use Android's own record of when each frame was planned and shown.

- **A key must really be held down,** which `adb shell uinput` can. `adb shell input` only sends single presses.
- **Each gap between two frames is compared with the planned gap,** in Perfetto's `trace_processor`. So a pause with nothing to draw does not count.

Before measuring:

- **Launch the app once after installing it,** and move around, so the TV has [its drawing programs](#the-first-scrolls-froze). To measure the very first use instead, clear the app's storage with `adb shell pm clear`. Installing the same version again is not enough. A program that is built shows up as `cache_miss` in a recording of `gfx`.
- **Count from the first key press.** The rehearsal also has late frames, which nobody sees.
- **Measure at the full speed of a held key,** and several times. Single runs of the same version differed by up to twice as many stutters.

### Check that the movement is even

A list that stands still for a frame is not late, so the number of late frames misses it. `Motion` therefore writes its place into the recording on every frame, with a counter called "page", "row" or "grid", and `smooth.py` counts the frames in the middle of a movement in which it did not change. This needs `<profileable android:shell="true" />` in the manifest.

### Find what takes the time

The same line in the manifest lets `simpleperf` sample a release build: `adb shell simpleperf record --app <app> -e task-clock -f 2000 -g --duration 6 -o /data/local/tmp/p.data`. The names it reports are in `build/outputs/mapping/release/mapping.txt`. This is how the time spent on `derivedStateOf` was found, which no recording of frames showed.

While Right is held, each frame should move a third of a card and its gap, because a new one comes every 3 frames: 92 pixels in the current row.
