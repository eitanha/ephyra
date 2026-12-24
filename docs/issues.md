# Open issues

**Read when:** picking what to fix next in the core, the Android shared layer or the TV app.
**Covers:** what the review of `f3d0dc6` found and nobody has fixed yet, in the order to do it.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens.

Delete an issue in the commit that fixes it. Line numbers are those of `f3d0dc6`.

| Issue | Kind | Size |
| --- | --- | --- |
| [10. The Baseline Profile is old](#10-the-baseline-profile-is-old) | Performance | Small, needs the TV |

## 10. The Baseline Profile is old

**Where:** `app-tv/src/main/baseline-prof.txt`

It was recorded before Home changed (`c26cca9`, `09e100d`). It still lists `FirstRow` and `CardStyle`, which are gone, and does not have `FeaturedPicture`, which Home now opens with. Code that is not in it [runs uncompiled the first time](android-tv/performance.md#the-profile-must-cover-every-page).

**Fix:** run `android/app-tv/measure/profile.sh`, then measure Home again: the numbers in [How smooth it is now](android-tv/performance.md#how-smooth-it-is-now) are from the old Home too. Do it after issues 3 and 6, since they rename and move what the profile lists.

## Not checked

The review ran the Rust tests, clippy and the 69 Kotlin tests, which all pass apart from issue 1. It did not try the release build or anything on a TV.
