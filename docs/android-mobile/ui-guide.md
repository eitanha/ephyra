# Android mobile UI guide

**Read when:** writing or changing a screen or component of the mobile app.
**Covers:** what differs from the TV app: presses, screen sizes, lists, styling and moving between screens.
**What it looks like:** [the design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p). **Component overview:** [structure.md](structure.md).

These parts of the [TV's UI guide](../android-tv/ui-guide.md) hold here too:

- [Keep the control flow simple](../android-tv/ui-guide.md#keep-the-control-flow-simple), the most important one.
- [Screens](../android-tv/ui-guide.md#screens): a screen connects a view model to a page, `Page` shows the four states, and `WhenDone` leaves by itself.
- [Moving between screens](../android-tv/ui-guide.md#moving-between-screens): `OpenScreens`, visits, ids and not items, and a test for every rule about Back.

What it says about the remote, focus and drawing cards does not.

## Folders

```text
app-mobile/
├─ SignInActivity, SignInScreens    create the screens before sign-in, and move between them
├─ MainActivity, Screens            the same for a signed-in user
├─ signin/                   one folder per screen: the screen and what only it uses
├─ components/               what more than one screen uses: Page, PrimaryButton
└─ ui/                       the helpers in this guide, and text styles
```

A component starts in the folder of its screen, and moves to `components/` when a second screen needs it. What the TV app needs in the same way goes to the [shared layer](../android-shared/structure.md#what-both-apps-share).

## Pressing

```kotlin
Modifier.press(open, PressLook.Card)
```

- **Everything the user can press uses `press`,** with one of the looks in `PressLook`. It shrinks a little and gets darker or lighter while the finger is down, and nothing stays highlighted after it.
- **At least 44 dp high and wide,** also when the icon in it is small.
- **An icon alone says what it does,** for those who cannot see it. A picture says nothing, because the text beside it does.

## Screen sizes

- **`isWide()` is the only question about the size.** It is true from 600 dp, where the tablet's layout of the design fits. Never ask what kind of device it is.
- **Ask it once, at the top of a page or a component,** and pass on what follows from it, such as the width of a card.
- **A height is never taken for granted.** A phone on its side is wide and low, and a keyboard takes half of the page. So every page scrolls.
- **A page draws behind Android's bars,** and keeps what can be read or pressed away from them with the insets, such as `safeDrawingPadding`.
- **Turning the screen does not start the activity again.** Compose lays the page out anew.

## Lists

- **`LazyColumn`, `LazyRow` and `LazyVerticalGrid`,** with a `key` for every item, so that a card keeps its picture when the list changes.
- **Ask for a picture at the size it is drawn,** which `Picture` does.
- **Read what moves only while drawing,** in `graphicsLayer { }` or `drawBehind`, as on the TV.

## Styling

- **A component holds no colour and no text size of its own.** It uses a name from the shared `Colors` or from `TextStyles`.
- **An icon gets its size from whoever uses it,** with `Modifier.size`, since the icons are shared with the TV.
- **What the user reads is in `strings.xml`:** the shared one when the TV app says it too, and otherwise the app's own.
- **Heights that hold a text are the least height,** with `heightIn(min = …)`, so that large text of the user's own setting still fits.
- **One screen fades into the next** in `MOVE` milliseconds, with `Fading`.
