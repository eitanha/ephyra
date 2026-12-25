# Open issues

**Read when:** picking what to fix next in the core, the Android shared layer or the TV app.
**Covers:** what the review of `f3d0dc6` found and nobody has fixed yet, in the order to do it.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens.

Delete an issue in the commit that fixes it.

| Issue | Kind | Size |
| --- | --- | --- |
| [10. Smoothness was not measured after the last changes](#10-smoothness-was-not-measured-after-the-last-changes) | Performance | Small, needs the TV |

## 10. Smoothness was not measured after the last changes

**Where:** [How smooth it is now](android-tv/performance.md#how-smooth-it-is-now)

Its numbers are from before three changes:

- Home opens with a card that scrolls away (`c26cca9`, `09e100d`).
- One rule in `Motion` decides how everything moves. On Home, a key that comes on the way now keeps the speed. Before, it started from rest again.
- The Baseline Profile was recorded again, for the pages as they are now.

In an emulator everything moves as it should, but [an emulator hides stutters](android-tv/performance.md#one-change-drew-everything-again).

**Fix:** run `install.sh` and then `smooth.py` from `android/app-tv/measure` on the TV, and put the new numbers in. Nothing may be worse than before.
