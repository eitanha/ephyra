# Android TV prototype: plan

**Read when:** building the first Android TV app.
**Covers:** the order to build things in, what to leave out, and what was already tested.
**How the code should look:** [code guide](../code-guide.md). **How the parts fit together:** [structure.md](../structure.md). **What the screens look like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) (its TV screens; the first Home screen is `Main`).

The prototype is the real code with fewer features, so nothing is thrown away. Each step ends with an app that runs on the TV. A step starts only when the one before it works there.

| Step | On the TV you can | It proves |
| --- | --- | --- |
| [1. Empty app](#1-empty-app) | Type the server's address and see its name | Rust runs on the TV, and Kotlin can call it |
| [2. Sign in](#2-sign-in) | Sign in, and pick your user the next time | Accounts and tokens are saved |
| [3. Home](#3-home) | See your rows with pictures, and move around with the remote | Loading, pictures and focus are fast enough |
| [4. Watch](#4-watch) | Play a movie or episode, and resume it on another device | The first usable app |
| [5. Browse](#5-browse) | Browse all movies and TV shows, and see stored pages at once | Big lists and the cache |
| [6. Measure](#6-measure) | Compare it with the official app | The [performance budgets](../structure.md#performance-budgets) |

## Working with the TV

The code is written on the computer that is on the same network as the TV, and the TV is controlled with `adb`.

**On the TV, once:** turn on developer options (press OK seven times on the build number in Settings), then USB or network debugging.

| To | Command |
| --- | --- |
| Connect | `adb connect <TV address>:5555`, or first `adb pair` if the TV shows a pairing code |
| See its Android version | `adb shell getprop ro.build.version.sdk` |
| See if it is 32 or 64 bit | `adb shell getprop ro.product.cpu.abilist` |
| Install the app | `adb install -r <file>.apk` |
| Press a key | `adb shell input keyevent KEYCODE_DPAD_RIGHT` |
| See the screen | `adb exec-out screencap -p > screen.png` |
| Read the log | `adb logcat` |

**On the computer:** a JDK, the Android SDK with its NDK, Rust with the `armv7-linux-androideabi` and `aarch64-linux-android` targets, and `cargo-ndk`.

**A Jellyfin server** the TV can reach, over plain HTTP or with a normal certificate. Test with a few movies and one series, not only with one file.

## The steps

Each step has a list of decisions that are not in the docs yet. Settle them with the user before writing that code, then write the answer into the component's doc.

### 1. Empty app

| Build | From |
| --- | --- |
| The Cargo workspace, the Gradle build and the folders | [Repository layout](../structure.md#repository-layout) |
| Core: `server` (read a server's public info), `jellyfin`, `log`, `client`, the runtime | [Core](../core/structure.md#modules) |
| `ephyra-ffi-kotlin`, and one screen with an address field | [Android shared layer](../android-shared/structure.md) |

**Done when:** a release build shows the server's name on the TV, and a wrong address shows the right [error](../core/structure.md#errors). Try both `http` and `https`.

**To settle:**

- The oldest Android version supported. It must include the TV, and what the libraries need.

**Watch out for:**

- Many TVs with a 64-bit chip run a 32-bit Android, so build both.
- Reading Android's trusted certificates from Rust may need a call from Kotlin at launch. Find this out here, not later.

### 2. Sign in

| Build | From |
| --- | --- |
| Core: `account`, `store` with `ephyra.db` | [Signing in](../core/structure.md#signing-in) |
| The token store and the device id | [Storage](../android-shared/structure.md#storage) |
| `SessionViewModel` | [Session](../android-shared/structure.md#session) |
| Screens: Who's watching, Add a server, Sign in | The design |

**Done when:** you can sign in with Quick Connect and with a password, close the app, open it, and pick your user without signing in again. Killing the app in the background and returning to it works too.

**To settle:**

- When a Quick Connect code expires. The design shows a countdown.
- What a server's row shows when it cannot be reached.

### 3. Home

| Build | From |
| --- | --- |
| Core: `media`, `cache` with a `Storage` that keeps answers in memory, `image` | [Server data](../core/structure.md#server-data), [image URLs](../core/structure.md#image-urls) |
| `Library`, `UiState`, Coil | [Core library](../android-shared/structure.md#core-library), [images](../android-shared/structure.md#images) |
| Screens: Home, with the bar at the top | The design |

**Done when:** Home shows its rows, the remote moves through them without losing its place, and scrolling a row stays within its [budget](../structure.md#performance-budgets).

**To settle:**

| Question | Suggestion |
| --- | --- |
| What is Featured? | The last thing you were watching, or the newest addition |
| Which genres get a row? | The genres of what you are watching now |
| New fields in `Item` and `Details` | Logo, backdrop, landscape picture, ratings, number of seasons, last year |
| When do the rows appear? | Together, once each has an answer, so a slow row does not push the others down |
| How does "Try again" ask again? | Today a page only asks again when it is reopened |

### 4. Watch

| Build | From |
| --- | --- |
| Core: `playback`, with direct play, transcoding when the server asks for it, and reports | [Playback](../core/structure.md#playback) |
| `ExoPlayerBackend`, `PlayerReporter`, `CapabilityProbe` | [Player](../android-shared/structure.md#player) |
| Screens: Details for a movie, a series and an episode; Player | The design |

The player's buttons, seek bar and menus are our own, as the design shows. Media3 plays, and shows the picture and the subtitles.

**Done when:** a movie and an episode play, pause, jump and switch audio and subtitles; the position is right when you resume in another Jellyfin app; and a file the TV cannot play is converted by the server.

**To settle:**

- How to ask for the next episode of a series, for "Resume S5 · E9".
- How `Details` holds the file's video, audio and subtitle tracks.
- "More like this": a new `Query`.

### 5. Browse

| Build | From |
| --- | --- |
| Core: `Storage` over SQLite, in `cache.db` | [Caching](../core/structure.md#caching) |
| `GrowingList` | [Big lists](../android-shared/structure.md#big-lists) |
| Screens: Movies, TV Shows, See all | The design |

**Done when:** a list of 1,000 or more movies scrolls smoothly, and Home shows its stored rows right after a cold start, also with the server turned off.

**To settle:**

- A list of genres, and `genre` in `Filter`.
- The total number of items ("28 shows"), next to the list.
- The layout with a heading for each year. The number of shows per year is only known once that whole year has loaded, so leave it out.

### 6. Measure

Compare with the official app on the same TV, server and library, with a release build.

| Budget | Measure with |
| --- | --- |
| Cold start | `adb shell am force-stop <app>`, then `adb shell am start -W <app>/<activity>`, and a screen recording to see when the rows appear |
| Frame time | `adb shell dumpsys gfxinfo <app>` |
| Memory | `adb shell dumpsys meminfo <app>` |

Then replace the numbers the docs call provisional.

## Left out for now

- **Screens:** Search, Choose a server, and Settings except switching user and signing out.
- **Player:** Up next, pictures while seeking, quality, speed, subtitle style and offset, and the info overlay.
- **Core:** server discovery, self-signed certificates, live changes over the WebSocket, sending logs, and [trying another way when playback fails](../core/structure.md#when-playback-fails).

Leaving something out means not writing it yet. The interfaces stay as the docs describe them.

## Already tested

Small tests made while writing the docs. They used simulated Android and stand-ins for the core, or real Jellyfin 12.4 and 10.10.7 servers. **None ran on a TV.**

| What | Result |
| --- | --- |
| The Kotlin in the Android shared doc | Runs: loading, growing lists, session, player, pictures |
| The requests in the core doc | Both servers answer them as described |
| Genres, totals, "more like this", a series' next episode | Both servers have them: `/Genres`, `TotalRecordCount`, `/Items/{id}/Similar`, `/Shows/NextUp?seriesId=` |

**Libraries used:** UniFFI 0.33, Media3 1.11.2, Coil 3.7.0, `leanback-grid` 1.0.0, Fragment 1.9.2, RecyclerView 1.4.0.

### Focus

Use `leanback-grid` for every row and grid. It is Google's small library of TV lists, separate from the deprecated Leanback screens. Android's normal list loses your place:

| What happens | Normal list | `leanback-grid` |
| --- | --- | --- |
| Open a movie, then go back | Jumps to the first movie | Same movie |
| The focused movie leaves the list | Jumps elsewhere | The next movie |
| Scroll far down, then back up | A different movie | Same movie |

It needs three things from us:

- **`setSaveChildrenPolicy(SAVE_ALL_CHILD)`** on the outer list, so each row keeps its own place.
- **Focus is requested once,** when the page's list is filled. A Details page puts it on Play or Resume.
- **A reused row is emptied first.** Otherwise it is compared with another row's movies, and loses its place:

```kotlin
if (row.title != shown) {
    cards.submitList(null)
}
cards.submitList(row.items)
```
