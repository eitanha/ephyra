# Android mobile UI: structure

**Read when:** changing anything in `android/app-mobile/`.
**Covers:** what the mobile app owns, its screens and how they connect, and the limits it works within.
**How UI code is written:** [UI guide](ui-guide.md). **Project overview:** [structure.md](../structure.md). **View models, player, images, texts and look:** [Android shared layer](../android-shared/structure.md).

The phone and tablet screens, in Kotlin with Jetpack Compose.

- Screens bind to ViewModels from the Android shared layer; the app holds no Jellyfin rules.
- No dependency on `app-tv`. What both apps need is in the [shared layer](../android-shared/structure.md#what-both-apps-share).
- Layouts adapt to screen size, so every screen also uses a tablet well.
- Sign-in offers username and password first, with Quick Connect as the alternative ([core](../core/servers.md#signing-in)).

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| One app for phones and tablets | One app to build and ship; Compose adapts layouts by screen size | Every screen needs a layout that also uses a large screen well |
| Jetpack Compose, not Views | Fast building, and the same UI style as the TV app | [More memory and a later first screen](../android-tv/structure.md#decisions) than Views |
| Compose's own lists, such as `LazyColumn`, not the TV's | Scrolling, flinging and accessibility come with them. A phone is fast enough for them | The TV's cards cannot be reused |
| One border between the phone's and the tablet's layout, at 600 dp wide | Each page has two layouts at most, those of the design | A phone on its side gets the tablet's |
| Android 12 (API 31) or newer, as on the TV | Emoji and the opening screen come with Android | Does not install on older phones |

## Screens

Two activities, since [closing the signed-in one closes the user's session](../android-shared/structure.md#session). Each keeps its own list of open screens.

| Activity | Screens | Opens the other |
| --- | --- | --- |
| `SignInActivity`, where the app starts | Who's watching, Manage, Choose a server, Manage a server, Add a server, Sign in | When a user is picked or signs in, with the account's id |
| `MainActivity` | Every page of a signed-in user | To switch user, when the user signs out, or at Sign in for their server when their sign-in has ended |

### Before sign-in

The [design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says how it looks. Where Back leads is [the same as on the TV](../android-tv/structure.md#screens), and written once, in the shared `SignInDestinations.kt` and `Destinations.kt`.

- **"Manage" makes Who's watching a page to manage the users.** A tap on one then leads to their page, where they can be signed out. "Done" and Back return.
- **Choose a server has the same "Manage".** A tap on a server then leads to its page, where it can be [deleted](../android-tv/structure.md#screens).
- **Quick Connect is another side of Sign in,** not a page of its own, so both ways are open at once and Back leads to the password. The user may leave the app to approve the code, so it stays the same one for as long as a code lasts. It is not offered when the server has it turned off.
- **The server at Sign in has [its dot](../android-tv/structure.md#home) too.** Quick Connect asks the server as soon as the page opens, and again while it fails, so the page already knows whether it answers.
- **The wall of posters is left out.** The design has one behind the forms, but before the first sign-in the app has no pictures. The glow of Who's watching is in its place.
- **Android itself shows the app's icon while the app opens,** so there is no page for that.
- **The buttons are at the bottom of a phone,** near the thumb, and under the form on a tablet.

### The bar

At the top of Home, Movies and TV Shows: the server with [its dot](../android-tv/structure.md#home), the three pages, Search, and the user's picture. A phone has the pages in a second line.

- **It leaves while the user scrolls down, and comes back as soon as they scroll up.** So the other pages are always near, and a phone still shows as much as it can. The design has it only at the top. `BarPage` does this for each of these pages.
- **Back from Movies and TV Shows leads to Home,** as on the TV.

### Home

[What it shows](../android-shared/structure.md#home) comes from the shared layer.

- **It shows once [its first screen has loaded](../android-shared/structure.md#the-first-screen):** Featured, and the rows below it whose pictures the window has room for. A tablet upright has two, and a phone on its side has none. The pages of posters do the same.
- **Featured asks for its picture at the height it has with normal text.** Large text makes it higher, and the picture then covers all of it. So the page always finds the one that was loaded ahead.
- **Featured is high on a phone and wide on a tablet,** with the word "Featured", the logo, facts and buttons at its bottom. It takes 71% of the screen's height, so that the first row looks in below it. Only a tablet has room for the overview.
- **"Featured" is right above the logo, whatever its shape,** and appears with it, [as on the TV](../android-tv/structure.md#home).
- **One title is featured.** The tablet's design has dots for several, which the shared layer does not have.
- **A tap anywhere on Featured outside its buttons opens the page of the title,** as "More info" does. For an episode that is its series. A keyboard has the two buttons only.
- **Continue watching has wide pictures,** with what is left of each. All other rows have posters. A tap opens the page of the item, and only the button on Featured plays at once.
- **"See all" is beside the name of a row** that has more than it shows. Continue watching has none, since it is never cut short in a way that has a page.

### Movies, TV Shows and See all

A grid of posters. [Which lists they are](../android-shared/structure.md#browse) comes from the shared layer, and `PosterGrid` shows them all.

- **It shows once the posters on the screen [have loaded](../android-shared/structure.md#the-first-screen).** The bar can be used before that.
- **As many posters in a line as fit:** 3 on a phone, 6 on a tablet on its side, and at least as wide as those.
- **The genres, the number and the order scroll away with the posters.** Choosing another genre or order starts at the top.
- **The order is chosen from a panel,** and not changed by pressing on, as on the TV.
- **By release year, each year has a heading.** It has no number of its own, as on the TV.
- **See all has a fixed order,** which stands with the number. On a phone the name of the row is in the place of the bar.
- **The design's filter for shows with unwatched episodes is left out,** since the shared layer does not have it yet.

### Search

Finds movies and series by their name. The TV app does not have it yet, so only this app has a `Search` destination.

- **It searches while the user types,** as soon as they pause. What was found before stays until there is a new answer. The keyboard's own button only puts the keyboard away.
- **It looks at the names in the whole library,** which is what [the core's filter](../core/server-data.md) asks the server for.
- **The keyboard opens with the page,** and not again when the user comes back to it from a title.

### Details

The page of a movie, a series or an episode. What it shows and chooses [comes from the shared layer](../android-shared/structure.md#details).

- **It shows once its picture and its logo [have loaded](../android-shared/structure.md#details).** The sections come when they are there. Back is there from the start.
- **The picture is part of the page and scrolls with it,** and so does Back. Most of the screen is for the top, so the first section looks in below it. The top is higher when its text needs that.
- **Video, Audio and Subtitles are always in one row of chips.** When they do not fit, the row scrolls sideways, from one edge of the screen to the other, also on a wide screen, where the texts above it are narrower. The info icon in front of them scrolls away too, since it is not a button.
- **Play stays in its place on a phone, however long the overview is.** Under the buttons is always room for 4 lines of it and a line of chips, also when there is less to show. A longer overview ends in "…", and a tap on it shows all of it, or cuts it off again. It grows downwards. On a wide screen the overview is over the buttons and always whole.
- **A phone chooses the season from a panel,** and a wide screen has them all in a row.
- **The chosen version and tracks go with the user to the player,** also from a chapter.
- **A series and its episodes take each other's place,** so Back leaves them all at once.
- **People open nothing,** as on the TV. The design's links to IMDb and TMDb are left out, since the core does not have them yet.

### Settings

The avatar in the bar opens it. The TV app does not have it yet, so only this app has a `Settings` destination.

- **A phone has everything in one list.** A wide screen has the groups at the left, and the lines of one of them beside it.
- **Playback:** how far a skip goes, and whether the next episode starts by itself. [Both are kept](../android-shared/structure.md#storage) for everyone on the device.
- **Account:** switching the user, and signing out. Both leave the user's session. Signing out goes first, while it is still open: pages only load while they show, and Settings loads nothing that is stored. There is no line for another server, since Who's watching leads there too.
- **Only what works is shown.** The design also has a maximum quality, preferred languages, passthrough and the look of subtitles, which the core and the player do not have yet.

### Player

Our own controls over the picture and the subtitles, which [both apps share](../android-shared/structure.md#player).

- **The app lies on its side while something plays,** and Android's bars are gone. That belongs to the list of open screens and not to the page, so nothing turns when one episode follows another.
- **A tap brings the controls and takes them away.** They also go after 5 seconds (provisional), but not while the film is paused or waits, or while a panel is open.
- **Until the film is open there is only the way back.** The player is at 0 then, so skipping would lose the place where the film goes on.
- **A finger on the bar moves only its mark.** The film goes on meanwhile, without its subtitles, and jumps once the finger is lifted. A picture of the place shows over the mark. The bar keeps its length whatever time is left, or the mark would move under the finger.
- **Subtitles move above the controls,** except [styled ones](../android-shared/structure.md#styled-subtitles), which the controls cover. Skip intro, the next episode and the panels cover all of them.
- **Skipping goes at once,** as far as [the user has set](#settings), and does not end a pause.
- **"Previous episode" first starts this one again.** Only in its first 5 seconds does it go to the one before. A movie has neither that button nor the next one. The last episode has an empty place for it, so that Play stays in the middle.
- **Panels are a part of the page,** and not windows like [on the other pages](ui-guide.md#panels). Android's bars would come back with a window. They are sheets on a phone, and cards over the buttons on a tablet. The episodes and the chapters are a sheet on both.
- **What counts as a tablet here is the shorter side.** A phone on its side is as wide as a tablet, but too low for its sizes.
- **Skip intro shows by itself,** by [the same rule as on the TV](../android-tv/structure.md#player).
- **In the last 15 seconds (provisional) the next episode is announced,** and at the end it starts. "Cancel" is for this one episode, and Settings can turn it off for all. Then the player closes at the end, as after a movie. A phone has no room for the announcement beside the controls, so it waits until they are gone.
- **The speed is that of one playback.** The next one is at 1× again.
- **The fingers work on the film too,** and each of these sends the controls away:

  | Gesture | Does |
  | --- | --- |
  | Up or down on the left half | The brightness, of this app and until the player closes |
  | Up or down on the right half | The volume of the phone |
  | Two taps on a half | Skips back or forward, with a ripple from the finger that leaves together with the sign. While the sign shows, each further tap skips again |
  | Holding | Plays at 1.5× until the finger is lifted, or at the chosen speed if that is faster |

- **The brightness and the volume show at the other side,** where the finger does not cover them.
- **The lock is for one playback.** A locked film takes no touches. A tap or Back only shows the button to unlock.
- **Leaving the app while a film plays puts it in Android's small window,** and so does a button. Android draws that window's buttons, so they are not the design's: back, pause and forward. When the film ends there, its end stays until the user comes back, since the page behind the player does not fit. A next episode starts as usual.
- **Closing the small window stops the film.** It plays only for as long as it can be seen.
- **"More settings" is left out,** as on the TV.
