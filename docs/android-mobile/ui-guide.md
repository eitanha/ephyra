# Android mobile UI guide

**Read when:** writing or changing a screen or component of the mobile app.
**Covers:** what differs from the TV app: presses, screen sizes, lists, styling and moving between screens.
**What it looks like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p). **Component overview:** [structure.md](structure.md).

These parts of the [TV's UI guide](../android-tv/ui-guide.md) hold here too:

- [Keep the control flow simple](../android-tv/ui-guide.md#keep-the-control-flow-simple), the most important one.
- [Screens](../android-tv/ui-guide.md#screens): a screen connects a view model to a page, `Page` shows the four states, and `NavigationEffect` leaves by itself.
- [Moving between screens](../android-tv/ui-guide.md#moving-between-screens): `Navigator`, its entries, ids and not items, and a test for every rule about Back.

What it says about the remote, focus and drawing cards does not.

## Folders

```text
app-mobile/
├─ SignInActivity, SignInScreens    create the screens before sign-in, and move between them
├─ MainActivity, Screens            the same for a signed-in user
├─ signin/                   one folder per screen: the screen and what only it uses
├─ components/               what more than one screen uses: Page, BarPage, CardRow, PrimaryButton
└─ ui/                       the helpers in this guide, sizes and text styles
```

A component starts in the folder of its screen, and moves to `components/` when a second screen needs it. What the TV app needs in the same way goes to the [shared layer](../android-shared/structure.md#what-both-apps-share).

## Pressing

```kotlin
Modifier.press(play, color = Colors.OnPrimary)
```

- **Everything the user can press uses `press`.** It has Android's ripple, in the colour of what is written on it, and fills its shape, which is a pill or a circle unless you say so.
- **A line of a page or a panel uses `pressLine`.** Its ripple goes a little beyond the text at both sides, and the text stays in line with what is around it.
- **A picture with texts below it has the ripple on the picture.** All of it can be pressed, but it has no edge that the ripple could fill. So `press` and the picture's `ripple` get the same `touch`.
- **A picture with texts on it does the same,** because the ripple of `press` alone would be drawn over the texts and buttons.
- **What can be pressed and has buttons in it is left out for a keyboard,** with `canFocus = false`. Arrow keys do not lead from it to its buttons.
- **What lies over a page keeps the taps on it,** with `keepTaps`. Otherwise they reach what is below.
- **What draws to the corners comes before `press`,** such as the line between two options, because `press` cuts them off.
- **The ripple is all we use of Material:** its library `material-ripple` has nothing else in it, and is made for apps with a look of their own. For the rest, [the TV's reasons](../android-tv/ui-guide.md#decisions) hold here too.
- **Something small can still be hit:** Compose lets a finger press 48 dp around it. So "See all" is only as big as its text.
- **An icon alone says what it does,** for those who cannot see it. A picture says nothing, because the text beside it does.

## Screen sizes

- **`isWide()` is the question about the size.** It is true from 600 dp, where the tablet's layout of the design fits. Never ask what kind of device it is. Only the player has its own, `isBig()`, since [a phone on its side is wide but low](structure.md#player).
- **What only differs in size is in `sizes()`,** such as the width of a poster or the space beside a page. `isWide()` itself is for what is laid out in another way.
- **A height is never taken for granted.** A phone on its side is wide and low, and a keyboard takes half of the page. So every page scrolls.
- **A page draws behind Android's bars,** and keeps what can be read or pressed away from them with `pageEdges()`, `belowEdges()` and `sideEdges()`, or `safeDrawingPadding`.
- **Android's bars and the keyboard are only read where they are needed,** and never in `Screens`: they change in every frame while the keyboard comes in, and would build every page again.
- **Turning the screen does not start the activity again.** Compose lays the page out anew.

## Panels

- **The player is the exception:** there [a panel is a part of the page](structure.md#player), made with `Sheet` or `PopoverCard`.
- **What closes a panel lies behind it,** and not around it, so a tap on the panel is never one beside it. `Beside` does that.
- **What opens for a button is a `Panel`,** or an `OptionsPanel` when one of several is chosen. It comes up from the bottom of a phone, and stands next to its button on a wide screen. So it is written in the same `Box` as the button.
- **It closes by itself** when something is chosen. Back, a tap beside it, and pulling it down close it too.

## Lists

- **`LazyColumn`, `LazyRow` and `LazyVerticalGrid`,** and nothing of our own around them.
- **A long list has a `key` for every item,** so that the user stays at theirs when the list changes. A row of cards has none, so one that nobody moved stays at its start when something new comes first.
- **How the cards of a row look is a `CardLook` in `sizes()`:** the size of the picture, how it is cut, and the title's style. The card and [`FirstPictures`](../android-shared/structure.md#the-first-screen) both take it from there, so the picture that was loaded ahead is the one that is drawn.
- **Ask for a picture at the size it is drawn,** which `RemoteImage` does.
- **Read what moves only while drawing,** in `graphicsLayer { }` or `drawBehind`, as on the TV.

## Styling

- **A component holds no colour and no text size of its own.** It uses a name from the shared `Colors` or from `TextStyles`.
- **An icon gets its size from whoever uses it,** with `Modifier.size`, since the icons are shared with the TV.
- **What the user reads is in `strings.xml`:** the shared one when the TV app says it too, and otherwise the app's own.
- **Heights that hold a text are the least height,** with `heightIn(min = …)`, so that large text of the user's own setting still fits.
- **One screen fades into the next** in `MOVE_DURATION`, with `Fading`.
