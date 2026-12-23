# Android TV prototype: plan

**Read when:** building any part of the first Android TV app, in the core, the Android shared layer or the TV app.
**Covers:** the order to build things in, what to leave out, and what was already tested.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens. **How the parts fit together:** [structure.md](structure.md). **What the screens look like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) (its TV screens; the first Home screen is `Main`).

The prototype is the real code with fewer features, so nothing is thrown away except the test in step 2. Each step ends with an app that runs on the TV. A step starts only when the one before it works there.

| Step | On the TV you can | It proves |
| --- | --- | --- |
| [1. Empty app](#1-empty-app) | Type the server's address and see its name | Rust runs on the TV, and Kotlin can call it |
| [2. Views or Compose](#2-views-or-compose) | Scroll the same made-up Home in both | Which one the TV app is written in |
| [3. Sign in](#3-sign-in) | Sign in, and pick your user the next time | Accounts and tokens are saved |
| [4. Home](#4-home) | See your rows with pictures, and move around with the remote | Loading, pictures and focus are fast enough |
| [5. Watch](#5-watch) | Play a movie or episode, and resume it on another device | The first usable app |
| [6. Browse](#6-browse) | Browse all movies and TV shows, and see stored pages at once | Big lists and the cache |
| [7. Measure](#7-measure) | Compare it with the official app | The [performance budgets](structure.md#performance-budgets) |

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
| The Cargo workspace, the Gradle build and the folders | [Repository layout](structure.md#repository-layout) |
| Core: `server` (read a server's public info), `jellyfin`, `log`, `client`, the runtime | [Core](core/structure.md#modules) |
| `ephyra-ffi-kotlin`, and one screen with an address field | [Android shared layer](android-shared/structure.md) |

**Done when:** a release build shows the server's name on the TV, and a wrong address shows the right [error](core/structure.md#errors). Try both `http` and `https`.

**To settle:**

- The oldest Android version supported. It must include the TV, and what the libraries need.

**Watch out for:**

- Many TVs with a 64-bit chip run a 32-bit Android, so build both.
- Reading Android's trusted certificates from Rust may need a call from Kotlin at launch. Find this out here, not later.

### 2. Views or Compose

The docs assume Views, to do less work per frame, but nobody measured it. Compose is less code, mobile already uses it, and since May 2026 Google only fixes critical bugs in Views, `Fragment` and `RecyclerView`. Google's own test shows equal scrolling, on a phone far faster than a TV. So the TV decides, before any real screen is written.

Build the same Home twice, as two small apps: one in Views as the [UI guide](android-tv/ui-guide.md) describes, one in Compose.

| Same in both | |
| --- | --- |
| Content | 8 rows of 100 made-up movies, and one Details page to open and leave |
| Pictures | The same files, in the app, loaded with Coil at the same size |
| Look | The design's poster card, with its focused look |
| Build | Release, with R8 and a Baseline Profile that is installed before measuring |

Measure each app 5 times, in turns, with the commands of [step 7](#7-measure):

| Measure | How |
| --- | --- |
| Frame time | Hold Right through a row, then hold Down through all rows |
| Cold start | Until the first row shows its pictures |
| Memory | After scrolling through everything |
| Focus | Open a movie and go back, scroll far away and back: is it the same movie? How much code did that take? |

**Use Compose if** it meets the [frame time budget](structure.md#performance-budgets), its cold start and memory stay below the official app's, and it keeps the focus in place. It does not have to beat Views. Otherwise stay with Views.

**Done when:** the user has seen the numbers and used both on the TV, and has chosen. Then write the numbers and the choice into the [Android TV doc](android-tv/structure.md#decisions), and delete the test apps. If it is Compose, rewrite the UI guide before step 3.

### 3. Sign in

| Build | From |
| --- | --- |
| Core: `account`, `store` with `ephyra.db` | [Signing in](core/structure.md#signing-in) |
| The token store and the device id | [Storage](android-shared/structure.md#storage) |
| `SessionViewModel` | [Session](android-shared/structure.md#session) |
| Screens: Who's watching, Add a server, Sign in | The design |

**Done when:** you can sign in with Quick Connect and with a password, close the app, open it, and pick your user without signing in again. Killing the app in the background and returning to it works too.

**To settle:**

- When a Quick Connect code expires. The design shows a countdown.
- What a server's row shows when it cannot be reached.

### 4. Home

| Build | From |
| --- | --- |
| Core: `media`, `cache` with a `Storage` that keeps answers in memory, `image` | [Server data](core/structure.md#server-data), [image URLs](core/structure.md#image-urls) |
| `Library`, `UiState`, Coil | [Core library](android-shared/structure.md#core-library), [images](android-shared/structure.md#images) |
| Screens: Home, with the bar at the top | The design |

**Done when:** Home shows its rows, the remote moves through them without losing its place, and scrolling a row stays within its [budget](structure.md#performance-budgets).

**To settle:**

| Question | Suggestion |
| --- | --- |
| What is Featured? | The last thing you were watching, or the newest addition |
| Which genres get a row? | The genres of what you are watching now |
| New fields in `Item` and `Details` | Logo, backdrop, landscape picture, ratings, number of seasons, last year |
| When do the rows appear? | Together, once each has an answer, so a slow row does not push the others down |
| How does "Try again" ask again? | Today a page only asks again when it is reopened |

### 5. Watch

| Build | From |
| --- | --- |
| Core: `playback`, with direct play, transcoding when the server asks for it, and reports | [Playback](core/structure.md#playback) |
| `ExoPlayerBackend`, `PlayerReporter`, `CapabilityProbe` | [Player](android-shared/structure.md#player) |
| Screens: Details for a movie, a series and an episode; Player | The design |

The player's buttons, seek bar and menus are our own, as the design shows. Media3 plays, and shows the picture and the subtitles.

**Done when:** a movie and an episode play, pause, jump and switch audio and subtitles; the position is right when you resume in another Jellyfin app; and a file the TV cannot play is converted by the server.

**To settle:**

- How to ask for the next episode of a series, for "Resume S5 · E9".
- How `Details` holds the file's video, audio and subtitle tracks.
- "More like this": a new `Query`.

### 6. Browse

| Build | From |
| --- | --- |
| Core: `Storage` over SQLite, in `cache.db` | [Caching](core/structure.md#caching) |
| `GrowingList` | [Big lists](android-shared/structure.md#big-lists) |
| Screens: Movies, TV Shows, See all | The design |

**Done when:** a list of 1,000 or more movies scrolls smoothly, and Home shows its stored rows right after a cold start, also with the server turned off.

**To settle:**

- A list of genres, and `genre` in `Filter`.
- The total number of items ("28 shows"), next to the list.
- The layout with a heading for each year. The number of shows per year is only known once that whole year has loaded, so leave it out.

### 7. Measure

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
- **Core:** server discovery, self-signed certificates, live changes over the WebSocket, sending logs, and [trying another way when playback fails](core/structure.md#when-playback-fails).

Leaving something out means not writing it yet. The interfaces stay as the docs describe them.

## Already tested

Small tests made while writing the docs. They used simulated Android and stand-ins for the core, or real Jellyfin 12.4 and 10.10.7 servers. **None ran on a TV.**

| What | Result |
| --- | --- |
| The Kotlin in the Android shared doc | Runs: loading, growing lists, session, player, pictures |
| The requests in the core doc | Both servers answer them as described |
| The [UI guide](android-tv/ui-guide.md)'s Kotlin | Runs: focus in rows and grids, a screen that Android kills and rebuilds, a card and its focused look |
| Genres, totals, "more like this", a series' next episode | Both servers have them: `/Genres`, `TotalRecordCount`, `/Items/{id}/Similar`, `/Shows/NextUp?seriesId=` |

**Libraries used:** UniFFI 0.33, Media3 1.11.2, Coil 3.7.0, `leanback-grid` 1.0.0, Fragment 1.9.2, RecyclerView 1.4.0.
