# Android TV prototype: plan

**Read when:** building any part of the first Android TV app, in the core, the Android shared layer or the TV app.
**Covers:** the order to build things in, what to leave out, and what was already tested.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens. **How the parts fit together:** [structure.md](structure.md). **What the screens look like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) (its TV screens; the first Home screen is `Main`).

The prototype is the real code with fewer features, so nothing is thrown away. Each step ends with an app that runs on the TV. A step starts only when the one before it works there.

| Step | On the TV you can | It proves |
| --- | --- | --- |
| [1. Empty app](#1-empty-app) | Type the server's address and see its name | Rust runs on the TV, and Kotlin can call it |
| [2. Sign in](#2-sign-in) | Sign in, and pick your user the next time | Accounts and tokens are saved |
| [3. Home](#3-home) | See your rows with pictures, and move around with the remote | Loading, pictures and focus are fast enough |
| [4. Watch](#4-watch) | Play a movie or episode, and resume it on another device | The first usable app |
| [5. Browse](#5-browse) | Browse all movies and TV shows, and see stored pages at once | Big lists and the cache |
| [6. Measure](#6-measure) | Compare it with the official app | The [performance budgets](structure.md#performance-budgets) |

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

## The test app

The [smoothness tests](android-tv/performance.md) were made in a small app of their own, with made-up data. **The real app starts from scratch, and takes the good parts over** in the step that needs them:

| Part of the test app | What to do | Step |
| --- | --- | --- |
| Build setup: a release build with R8, a Baseline Profile, no emoji loader, [no navigation sounds](android-tv/ui-guide.md#no-navigation-sounds) | Copy | 1 |
| The rows and cards, the loop that moves them, the rehearsal, the two background threads | Move over, and clean up | 3 |
| The scripts that record and measure | Copy | 3 |
| Made-up data, the Details page, moving between screens | Write new, from the [UI guide](android-tv/ui-guide.md) | When needed |

- **Do not rewrite the drawing code from memory.** Small details make it smooth, such as moving on the very first frame. Move it over in pieces and measure after each one, so a slowdown shows which piece caused it.
- **Cleaning up** means making it follow the [code guide](code-guide.md). `Motion`, for example, is an abstract class in the test app. Here it is a normal class that is given what it moves.
- **Keep the test app.** If the real Home stutters, run both on the same TV: that shows whether the drawing or the real data is the cause.
- **Its code is not on GitHub yet.** Push it to a branch of its own, `prototype/compose-home`, and never merge that into `main`.

## The steps

Each step has a list of decisions that are not in the docs yet. Settle them with the user before writing that code, then write the answer into the component's doc.

### 1. Empty app

| Build | From |
| --- | --- |
| The Cargo workspace, the Gradle build and the folders | [Repository layout](structure.md#repository-layout) |
| Core: `server` (read a server's public info), `jellyfin`, `log`, `client`, the runtime | [Core](core/structure.md#modules) |
| `ephyra-ffi-kotlin`, and one screen with an address field | [Android shared layer](android-shared/structure.md) |
| The app's build setup | [The test app](#the-test-app) |

**Done when:** a release build shows the server's name on the TV, and a wrong address shows the right [error](core/errors.md). Try both `http` and `https`.

**Watch out for:**

- Many TVs with a 64-bit chip run a 32-bit Android, so build both.
- Reading Android's trusted certificates from Rust needs [a call from Kotlin at launch](android-shared/structure.md#network).

### 2. Sign in

| Build | From |
| --- | --- |
| Core: `account`, `store` with `ephyra.db` | [Signing in](core/servers.md#signing-in) |
| The token store and the device id | [Storage](android-shared/structure.md#storage) |
| `SessionViewModel` | [Session](android-shared/structure.md#session) |
| Screens: Who's watching, Choose a server, Add a server, Sign in | The design |

**Done when:** you can sign in with Quick Connect and with a password, close the app, open it, and pick your user without signing in again. Killing the app in the background and returning to it works too.

**Settled:** [when a Quick Connect code expires](core/servers.md#signing-in), that Who's watching does not check the servers, and [how the screens connect](android-tv/structure.md#screens). Until step 3, Home only shows who is signed in.

### 3. Home

| Build | From |
| --- | --- |
| Core: `media`, `cache` with a `Storage` that keeps answers in memory, `image` | [Server data](core/server-data.md), [image URLs](core/images.md) |
| `Library`, `UiState`, Coil | [Core library](android-shared/structure.md#core-library), [images](android-shared/structure.md#images) |
| Screens: Home, with the bar at the top | The design, and [how Home stays smooth](android-tv/performance.md) |

**Take the drawing of Home from the [test app](#the-test-app).** The design's Home already ran there with made-up data, and [every step that made it smooth](android-tv/performance.md) is written down. New here are rows and pictures that arrive from a server while the user is already moving, so measure again with those.

**Done when:** Home shows its rows, the remote moves through them without losing its place, and holding Right or Down stays within its [budget](structure.md#performance-budgets). The test does not meet it yet: [each run had one stutter longer than one frame](android-tv/performance.md#how-smooth-it-is-now).

**Settled:**

| Question | Answer |
| --- | --- |
| What is Featured, and which genres get a row? | [What Home shows](android-shared/structure.md#home) |
| Which pictures and texts does a card show? | [Home](android-tv/structure.md#home) |
| New fields in `Item` | [Server data](core/server-data.md) |
| When do the rows appear? | Together, once each has an answer |

### 4. Watch

| Build | From |
| --- | --- |
| Core: `playback`, with direct play, transcoding when the server asks for it, and reports | [Playback](core/playback.md) |
| `ExoPlayerBackend`, `PlayerReporter`, `CapabilityProbe` | [Player](android-shared/structure.md#player) |
| [Pictures while seeking](core/images.md#previews), from the server's trickplay images | [Android shared layer](android-shared/structure.md#pictures-while-seeking), and the design |
| Screens: Details for a movie, a series and an episode; Player | The design |

The player's buttons, seek bar and menus are our own, as the design shows. Media3 plays, and shows the picture. We draw the texts of [plain subtitles](android-shared/structure.md#plain-subtitles), and libass draws [styled ones](android-shared/structure.md#styled-subtitles).

**Done when:** a movie and an episode play, pause, jump and switch audio and subtitles; seeking shows a picture of the place, when the server has them; the position is right when you resume in another Jellyfin app; and a file the TV cannot play is converted by the server.

**Settled:** [the queries](core/server-data.md#asking-for-items) for a series' next episode, the episodes around one, and "More like this"; [how `Details` holds the tracks](core/server-data.md#items-and-details); [how the pages connect](android-tv/structure.md#details), and [what the remote does in the player](android-tv/structure.md#player).

### 5. Browse

| Build | From |
| --- | --- |
| Core: `Storage` over SQLite, in `cache.db` | [Caching](core/caching.md) |
| `GrowingList` | [Big lists](android-shared/structure.md#big-lists) |
| Screens: Movies, TV Shows, See all | The design |

**Done when:** a list of 1,000 or more movies scrolls smoothly while Down is held, and Home shows its stored rows right after a cold start, also with the server turned off.

**Settled:**

| Question | Answer |
| --- | --- |
| Which genres are there, and how many movies? | [Two questions of their own](core/server-data.md#library), `genres` and `count` |
| What does the text for the order do? | It is a button that goes on to the [next order](android-tv/structure.md#movies-tv-shows-and-see-all), since the design has no menu for it on the TV |
| The layout with a heading for each year | It shows when the order is by year. Without the number of shows per year, which is only known once that whole year has loaded |
| Home without the server | It shows [the rows that are stored](android-shared/structure.md#home) |

### 6. Measure

Compare with the official app on the same TV, server and library, with a release build.

| Budget | Measure with |
| --- | --- |
| Cold start | [`start.py`](android-tv/performance.md#measuring-smoothness), which records the screen to see when the rows and their pictures are there |
| Stutters | [Android's record of every frame](android-tv/performance.md#measuring-smoothness). Not `dumpsys gfxinfo`: its times include waiting in a queue |
| Memory | `start.py` for Home. `adb shell dumpsys meminfo <app>` while browsing |

Then replace the numbers the docs call provisional.

**Not done yet.** It needs the TV with both apps on it. [How smooth every page is](android-tv/performance.md#details) was measured there, but not next to the official app. Known already: opening Home takes up to 14 small requests to the server, 8 of them for the genres. Still to measure or see on the TV:

- The whole comparison with the official app.
- Movies and TV Shows with a real library, and pictures while seeking from a server's own previews.

## Left out for now

- **Screens:** Search, and Settings except switching user and signing out.
- **Player:** Up next, skipping recaps and credits, quality, speed, subtitle style and offset, and the info overlay.
- **Sign-in:** picking a name from the server's public users.
- **Core:** server discovery, self-signed certificates, live changes over the WebSocket, sending logs, and [trying another way when playback fails](core/playback.md#when-playback-fails).

Leaving something out means not writing it yet. The interfaces stay as the docs describe them.

## Already tested

Small tests made while writing the docs. They used simulated Android and stand-ins for the core, or real Jellyfin 12.4 and 10.10.7 servers. **Only Home ran on a TV.**

| What | Result |
| --- | --- |
| The Kotlin in the Android shared doc | Runs: loading, growing lists, session, player, pictures |
| The requests in the core doc | Both servers answer them as described |
| The [UI guide](android-tv/ui-guide.md)'s Kotlin | Runs in simulated Android: the four states of a page, opening and going back, a grid that keeps its place and its column, the focused look, and an app that Android kills and restores. `LazyRow`s and buttons were not tried |
| Home in Views and in Compose, then the design's Home in Compose. On two TVs | Compose is smooth enough, so the app is written in it. [How Home was made smooth](android-tv/performance.md) |
| Genres, totals, "more like this", a series' next episode | Both servers have them: `/Genres`, `TotalRecordCount`, `/Items/{id}/Similar`, `/Shows/NextUp?seriesId=` |
| Backdrop, logo and rating in a list, also in Continue watching | Both servers send them without being asked, for an episode with the logo and backdrop of its series |
| Genres in a list | Asking for them took 1 to 4 ms more for 100 movies. Not measured: the number of seasons, for many series |

**Libraries used:** UniFFI 0.33, Media3 1.11.2, libass-android 0.6.0-rc01, Coil 3.7.0, Compose 1.13.0, Navigation 3 1.2.2, Lifecycle 2.11.1.
