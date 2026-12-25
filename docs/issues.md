# Open issues

**Read when:** picking what to fix next in the core, the Android shared layer or the TV app.
**Covers:** what the review of `f3d0dc6` found and nobody has fixed yet, in the order to do it.
**How the code should look:** [code guide](code-guide.md), and [UI guide](android-tv/ui-guide.md) for the screens.

Delete an issue in the commit that fixes it.

| Issue | Kind | Size |
| --- | --- | --- |
| [11. A page opens with a longer freeze](#11-a-page-opens-with-a-longer-freeze) | Performance | Unknown, needs the TV |

## 11. A page opens with a longer freeze

**Where:** `app-tv/.../details/`, and [how smooth it is now](android-tv/performance.md#how-smooth-it-is-now)

When the page of a movie opens on the TV, two frames are later than one frame, the longest by 94 to 120 ms in 4 runs on 25 December 2026. [Before](android-tv/performance.md#details) it was up to 67 ms. Nothing on the screen moves at that moment, so it shows as a short wait, not as a stutter. Which change made it longer is not known.

**Fix:** record the opening with `smooth.py 1 opening`, look in Perfetto at what the main thread does in those two frames, and build that part a few frames later, as the [UI guide](android-tv/ui-guide.md#always-make-it-fast) asks for.
