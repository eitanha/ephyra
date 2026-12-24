# Open issues

**Read when:** picking what to fix next in the core, the Android shared layer or the TV app.
**Covers:** what the review of `f3d0dc6` found and nobody has fixed yet, in the order to do it.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens.

Delete an issue in the commit that fixes it. Line numbers are those of `f3d0dc6`.

| Issue | Kind | Size |
| --- | --- | --- |
| [1. Core tests fail at random](#1-core-tests-fail-at-random) | Broken test setup | One line |
| [2. No CI](#2-no-ci) | Missing | Medium |
| [3. The rule for a held key is written five times](#3-the-rule-for-a-held-key-is-written-five-times) | Clean code | Medium |
| [4. The player's controls have no tests](#4-the-players-controls-have-no-tests) | Missing | Medium |
| [5. `PlayerViewModel` does several jobs](#5-playerviewmodel-does-several-jobs) | Clean code | Medium |
| [6. Names with two meanings](#6-names-with-two-meanings) | Clean code | Small |
| [7. `Library.fresh()` can give an old answer](#7-libraryfresh-can-give-an-old-answer) | Bug, rare | Small |
| [8. An effect in `FeaturedPicture`](#8-an-effect-in-featuredpicture) | Clean code | Small |
| [9. Small things](#9-small-things) | Clean code | Small |
| [10. The Baseline Profile is old](#10-the-baseline-profile-is-old) | Performance | Small, needs the TV |

## 1. Core tests fail at random

**Where:** `core/tests/common/mod.rs:74`

Two tests in `core/tests/playback.rs` fail in most runs:

- `sound_that_the_player_cannot_play_is_converted_from_the_same_position`
- `an_item_that_the_server_cannot_offer_is_unplayable`

`MockServer::start()` takes its server from a pool, so a test can get one that another test just used. Most likely the other test's playback then still reports its stop, and this test counts that report as its own. The app is not at fault.

**Fix:** a new server for each test.

```rust
let jellyfin = Self(MockServer::builder().start().await);
```

| Tried on Linux with 4 cores | Runs of `playback.rs` that failed |
| --- | --- |
| Now | 37 of 40 |
| With the fix | 0 of 40 |

It depends on timing, so another computer may rarely show it.

## 2. No CI

**Where:** there is no `.github/workflows/`, although [structure.md](structure.md#repository-layout) and the [core's structure](core/structure.md) describe it.

Nothing runs the tests on a push, so issue 1 reached `main`.

**Fix:** a workflow for every push, with these jobs:

| Job | Runs |
| --- | --- |
| Rust | `cargo fmt --check`, `cargo clippy --workspace --all-targets`, `cargo test --workspace --no-fail-fast` |
| Core without UniFFI | `cargo test -p ephyra-core` |
| Kotlin | `./gradlew :shared:testDebugUnitTest :app-tv:testDebugUnitTest` |
| Release build | `./gradlew :app-tv:assembleRelease`, since R8 can break what the debug build does not |

The Gradle jobs need the Android SDK, the NDK version in `android/shared/build.gradle.kts`, `cargo-ndk` and both Android targets of Rust.

The core's structure also promises a small Kotlin program that signs in to a fake server through the bindings. It can come later.

## 3. The rule for a held key is written five times

**Where:**

| File | Moves |
| --- | --- |
| `app-tv/…/components/CardRowMotion.kt:90` | A row of cards |
| `app-tv/…/browse/GridMotion.kt:94` | The grid |
| `app-tv/…/home/RowMotion.kt:158` | A row on Home |
| `app-tv/…/home/PageMotion.kt:38` | Home, from row to row |
| `app-tv/…/details/Sections.kt:138` | Details, from section to section |

Each decides between the same three ways to move: `steady` while a key is held and there is further to go, `slowDown` when it is let go or at the end, and `once` for a single press. The conditions differ slightly, and nothing says which differences are meant. A fix in one is easily forgotten in the others, and none of them has a test.

**Fix:** one function in `ui/Motion.kt` that chooses, given where to go, the step, and whether there is further to go. Each caller only works out those three. Write down any difference that has to stay, and why.

**Done when:** `steady` and `slowDown` are called in one place, that place has tests, and the [smoothness measurements](android-tv/performance.md#measuring-smoothness) on the TV are no worse.

After that, look at what else Home shares with the other rows: `home/Studio.kt`, `RowParts.kt` and `HomeCard.kt` do the same jobs as `components/CardStudio.kt`, `CardRow.kt` and `DrawCard.kt`. Join only what is truly the same. Home's card widens, and the others do not.

## 4. The player's controls have no tests

**Where:** `app-tv/…/player/ControlsState.kt` (219 lines) and `app-tv/…/player/IntroSkip.kt`

They decide what every key does during a film: showing and hiding the controls, seeking, pausing, and skipping the intro. This is some of the hardest logic in the TV app, and only trying it on the TV checks it now.

**Fix:** unit tests with a fake `Player`. `app-tv` needs `coroutines-test` for the waiting.

1. **`IntroSkip` can be tested as it is.** Skip intro is offered once, and again only after the film has left the intro.
2. **`ControlsState` first needs its logic apart from Android.** It moves the focus itself and takes Android's `KeyEvent`, which does not work in a plain unit test. Then test that the controls hide after a while, but not while paused or in a menu, and that seeking moves only the mark until OK goes there.

## 5. `PlayerViewModel` does several jobs

**Where:** `shared/…/player/PlayerViewModel.kt` (209 lines, 182 before the last fixes)

It chooses what to play, plays it, remembers the place where the page went away, and holds the state of the previews, the intro and the episodes list. The code guide: "When helpers pile up, or a helper uses only some of the fields, there is a second component inside the first."

**Fix:** move the choosing (lines 171 to 197: `details`, `newest`, `version` and `next`) into a component of its own, which needs only the library and the `Choice`. It can then be tested without a player:

- A series plays the episode to go on with.
- A series without episodes, and an item without a file, are `Unplayable`.
- A newer answer without files does not replace the stored one.

## 6. Names with two meanings

The code guide: a Kotlin type name must make sense alone.

| Name | Means | Also means | Suggestion |
| --- | --- | --- | --- |
| `Place` | `app-tv/…/ui/Place.kt:9`: where the remote is | `shared/…/player/Place.kt:8`: where a film was left | `LeftAt` for the second |
| `CardParts` | `components/CardStudio.kt:35`: what a card draws | `home/RowParts.kt:36`: the same for Home's card | `HomeCardParts` for the second |

## 7. `Library.fresh()` can give an old answer

**Where:** `shared/…/core/Library.kt:45`, used in `PlayerViewModel.kt:176`

Its comment and the [shared layer's structure](android-shared/structure.md) say "only the server's answers". It leaves out only the first, stored answer. `find` in the core still returns a stored copy that is [less than 30 seconds old](core/caching.md) (`core/src/cache/cache.rs:12`).

**What can go wrong:** Play on a series starts the wrong episode, if one was watched on another device within those 30 seconds. Watching on this device is no problem, since that makes every stored answer out of date. Found by reading the code, not seen on the TV.

**Fix, one of the two (to settle):**

- **Say what it does (recommended).** Correct the comment and the doc to "at most 30 seconds old". The bug is rare, and the user sees at once which episode plays.
- **Ask the server for real.** The core needs a way to pass over the stored copy, which is one more thing in the interface for one caller.

## 8. An effect in `FeaturedPicture`

**Where:** `app-tv/…/home/Featured.kt:82`

```kotlin
if (image == null) LaunchedEffect(Unit) { done() }
```

The UI guide allows effects only in its few helpers. This one tells Home that there is no picture to wait for, which Home already knows.

**Fix:** delete the line, and work it out in `HomeScreen.kt`:

```kotlin
var loaded by remember { mutableStateOf(false) }
val ready = loaded || featured.about.backdrop == null
```

## 9. Small things

- **The grid's sizes are repeated.** 114, 198, 224 and 69 dp are written again in `GridLines.kt`, `PosterGrid.kt`, `PosterShapes.kt`, `PosterLine.kt` and `GridRehearsal.kt`, all in `browse/`. Name them once.
- **A request depends on the name of an enum.** `core/src/jellyfin/library.rs:182` sends `format!("{kind:?}")` to the server, so renaming a `Kind` in Rust breaks the request without an error from the compiler. Use a `match` that gives Jellyfin's names.
- **15 compiler warnings** in `shared/…/pictures/PictureLoader.kt` and `Sheets.kt`: they use parts of Coil that are marked experimental. Add `@OptIn(ExperimentalCoilApi::class)` where that is meant, so a new warning stands out.

## 10. The Baseline Profile is old

**Where:** `app-tv/src/main/baseline-prof.txt`

It was recorded before Home changed (`c26cca9`, `09e100d`). It still lists `FirstRow` and `CardStyle`, which are gone, and does not have `FeaturedPicture`, which Home now opens with. Code that is not in it [runs uncompiled the first time](android-tv/performance.md#the-profile-must-cover-every-page).

**Fix:** run `android/app-tv/measure/profile.sh`, then measure Home again: the numbers in [How smooth it is now](android-tv/performance.md#how-smooth-it-is-now) are from the old Home too. Do it after issues 3 and 6, since they rename and move what the profile lists.

## Not checked

The review ran the Rust tests, clippy and the 69 Kotlin tests, which all pass apart from issue 1. It did not try the release build or anything on a TV.
