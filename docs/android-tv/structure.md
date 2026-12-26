# Android TV UI: structure

**Read when:** changing anything in `android/app-tv/`.
**Covers:** what the TV app owns and the limits it works within.
**How UI code is written:** [UI guide](ui-guide.md). **Keeping it smooth:** [what was tried on the TV](performance.md). **Building the first version:** [prototype plan](../prototype-plan.md). **Project overview:** [structure.md](../structure.md). **View models, player and images:** [Android shared layer](../android-shared/structure.md).

The TV screens and D-pad focus, in Kotlin with Jetpack Compose. This app is the project's main performance target.

- Screens bind to ViewModels from the Android shared layer; the app holds no Jellyfin rules.
- No dependency on `app-mobile`.
- Sign-in offers Quick Connect first, with username and password as the fallback ([core](../core/servers.md#signing-in)).
- The [performance budgets](../structure.md#performance-budgets) are measured here first. Cold start matters most: low-RAM TVs kill background apps, so almost every launch is a cold start.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Jetpack Compose, not Views | One UI style for both Android apps, on the toolkit Google still develops. [Smooth enough on the TV](performance.md) | About 17 MB more memory and a first screen about 0.1 s later, measured with the same simple Home in both. Rows and movement need [code of our own](performance.md#downsides) |
| Android 12 (API 31) or newer | Fewer versions to support, and emoji that come with Android | Does not install on older TVs |

## Screens

Two activities, since [closing the signed-in one closes the user's session](../android-shared/structure.md#session). Each keeps its own [list of open screens](ui-guide.md#moving-between-screens).

| Activity | Screens | Opens the other |
| --- | --- | --- |
| `SignInActivity`, where the app starts | Who's watching, Manage, Choose a server, Manage a server, Add a server, Sign in | When a user is picked or signs in, with the account's id |
| `MainActivity` | Home, and every page after it | To switch user, or at Sign in for the user's server when their sign-in has ended |

- **A page that is opened starts from its beginning,** also when it was open before, and also when it is opened from the bar. Only Back returns to where the user was in a page.
- **Up to the bar leads to the tab of the page,** whatever was used there before.
- **Who's watching is always first.** Without any server it is replaced by Add a server.
- **"Add user" leads to Sign in,** and through Choose a server when this device knows more than one. "Change server" there leads to that list too.
- **Before sign-in, Back goes one step up:** from Sign in to Choose a server, if that was on the way, and from there to Who's watching. "Change server" returns to the list in the same way, so nobody comes to a Sign in that they left. After the very first server was added, Back leads to Who's watching.
- **Choose a server has every server that was added on this device,** the newest first, and "Add server" under them. It [asks each one](../core/servers.md#servers-and-addresses) whether it answers. One that does not says so, but can still be chosen. The design marks the one that was used last, which is left out, since the core does not remember it.
- **Choosing or adding a server leads to Sign in.**
- **Manage is where a user signs out.** The design has no TV page for it, so this one is ours: the user, "Done" and "Sign out". The session is closed by then, as [signing out needs](../core/servers.md#signing-in).
- **Manage a server is where a server is deleted.** The design has no page for it, so this one is ours too. "Manage" at each server leads to it: the server, who is signed in there, "Done" and "Delete server". It says that they are signed out too, so nothing asks a second time. Nobody leaves the page while that goes on, or the list would still have the server. [The core does both](../core/servers.md#signing-in). After the last server is deleted, Who's watching is replaced by Add a server.

### Before sign-in

- **The logo is at the top of each page.** It is a vector, like the app's icon and its banner in the TV's launcher. Both of those are dark, with the jellyfish in purple and the name in white.
- **While the app opens, the logo is in the middle, with the jellyfish swimming.** It waits 200 ms (provisional) before it shows, because the app usually opens faster, and then it would only flash. Android itself shows a TV a plain colour until the app draws, never a logo.

### Home

[What its rows are](../android-shared/structure.md#home) comes from the shared layer. The [design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says how it looks, and [performance](performance.md) how it is drawn. What the design leaves open:

| Question | Answer |
| --- | --- |
| Which part of a backdrop does a narrow card show? | The middle. Jellyfin does not say where the subject is |
| An episode's card | The episode's own picture with the logo of its series. Without a picture, the backdrop of the series |
| A card without a logo | Its title |
| A card in Continue watching | How far it is, as a bar, and when open what is left. A next episode has no bar, only which one it is and its length |
| A card without a backdrop | Its poster while narrow. Open, it is dark, with the poster at the right and the logo or title at the left |
| A card without any picture | Dark, with its title |
| The details under the selected card, while a key is held | Hidden. They come back when the key is let go |
| The details under an episode's card | Those of its series |
| Genres in the details | The first two |

- **Home opens with Featured,** a picture with round corners under the bar. The first row looks in below it. A Details page has its picture over the whole screen and no bar, so the user can tell the two apart.
- **The word "Featured" is right above the logo, whatever its shape.** The app knows the shape once the logo has loaded, so the word appears with it. What is below the logo never moves.
- **From the first Down on, Home shows two rows:** the current one, enlarged, and the next one. Featured scrolls up together with the first row, and fades on the way. Up from the first row returns to it.
- **The bar leads to Movies and TV Shows,** and the user's picture to Who's watching. It has no Search yet.
- **The dot at the server's name turns grey** when the server cannot be reached.
- **A row that has more than it shows ends in a "See all" card,** which opens its page.

### Movies, TV Shows and See all

A grid of posters, 7 in a line, under a header that leaves when the grid moves up. The [design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says how it looks, and [performance](performance.md#the-grid-of-posters) how it is drawn. [Which lists they are](../android-shared/structure.md#browse) comes from the shared layer.

| Page | Its header |
| --- | --- |
| Movies, TV Shows | "All" and a chip for each genre. At the right the order and how many there are, such as "Name A–Z · 28 shows" |
| See all | The name of the row, how many there are, and the order, which is fixed |

- **Always posters,** not backdrops. An item without one is a dark card, and its name is under it as for any other.
- **OK on the order goes on to the next one:** by name, by release year, by date added. The design has no menu for it on the TV.
- **By release year, each year has a heading** and starts a new line. It has no number of its own, since that is only known once the whole year has loaded.
- **The line with the remote is at the top,** under the bar, and the one above it fades out. At the end the grid stops, and the remote moves on.
- **Up from the first line goes to the header:** to the order from the last two columns, and to the genres from the others.
- **A problem shows in the place of the order,** with its button. It stays when the header scrolls away, and Right from the end of a line leads to it from anywhere in the list.
- **The number on a poster** is how many episodes of a series are left to watch.
- **A list grows when the remote is past its middle,** so a held key does not reach the end first.
- **A genre without anything** says so, and offers all of them.

### Details

A movie, a series and an episode each have a page, which look alike. The [design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says how.

| From | Opens |
| --- | --- |
| Any card | The page of its item. A card in Continue watching opens the episode |
| More info on Home | The page of the movie or the series |
| Series Details, on an episode's page | The page of its series |
| Play or Resume, also on Home | The player. For a series, with its next episode |
| A chapter | The player, from the start of that chapter |
| An extra | The player, from its start |

- **Without the server, a page shows what is stored,** with the problem at the top right. Up from the buttons leads to it, and Down back to them.
- **A Details page has no bar.** The picture fills the screen, and what the item is stands at the bottom left, so it always ends at the same height. Back leads to the pages of the bar.
- **The focus starts on Play or Resume,** so OK twice on an episode's card plays it.
- **A series and its episodes are one page for Back.** They take each other's place, so Back returns to where the user came from, such as the card on Home, however many episodes they looked at.
- **Choosing the title that the page already shows does nothing,** such as the current episode in its row.
- **A page always opens at its top.** After going from one movie to another in More like this, Back shows the first one from its top again. Only the player returns to the place it was started from.
- **Below the buttons are sections,** and a page leaves out those it has nothing for:

| Page of | Sections, from the top |
| --- | --- |
| A movie | More like this, Chapters, Cast & crew, Extras, About |
| A series | Episodes, More like this, Cast & crew, Extras, About |
| An episode | Episodes, Chapters, Cast & crew, About |

- **Down goes through the sections one at a time.** The one with the focus moves to the top of the screen, and the ones above it and the picture fade out. `Sections` does this, so a page only lists its sections.
- **About has nothing to select,** so it shows under the section before it. Lines without a value are left out.
- **In a row, the selected card stays at the left and the row slides under it,** as on Home. At the end the row stops, and the selection moves on.
- **The menus of video, audio and subtitles open above their buttons,** which are low on the page. One goes to the right from its button, or to the left when the button is in the right half of the screen.
- **Episodes opens at the episode that will play.** Down leads to the episodes at once, and Up from them to the seasons. OK on a season shows its episodes. Moving over the seasons does not, so passing them loads nothing.
- **A person's picture shows the head and shoulders.** Servers have high portraits close to the face, so the circle holds more of the height than fits. The narrow gap at its sides is filled with the picture's own edges in mirror image.
- **OK on a person does nothing yet.** The design has no page for a person.
- **Audio and Subtitles are menus,** Video only tells. Only an item with more than one version gets a menu there, to choose one. The design has none for this.
- **A menu too long for the space under its button** moves up, and scrolls when it is taller than the screen.
- **A button that is on,** such as Watched, has the purple of an open one. With the remote on it, it is purple with a white ring, so the user sees what a press did.

### Player

Our own controls over [the picture and the subtitles](../android-shared/structure.md#player).

| Key | Without the controls | With them |
| --- | --- | --- |
| OK | Pauses, and shows them. While paused: goes on. With Skip intro on the screen: skips | Presses what has the focus |
| Left, Right | Shows them, and starts seeking | Moves the focus. On the bar and on Play: seeks |
| Up, Down | Shows them, on Play | Moves the focus |
| Back | Closes Skip intro, otherwise leaves the player | Ends seeking, otherwise hides them. A paused film stays paused, with nothing over it |
| Play, pause, rewind, fast forward | The same as on the screen, wherever the focus is | The same |

- **Until the film is open, only Back does something.** The player is at 0 then, so seeking would lose the place where the film goes on.
- **Seeking only moves the mark on the bar,** by 10 seconds, and faster the longer the key is held. The video waits. OK, or Play, goes on from there. Back returns to where it was.
- **Play is beside the bar,** and the other buttons are under them: Restart, Next episode and Episodes at the left, audio and subtitles at the right. The button that leaves the player is alone at the top.
- **Audio and subtitles open the same menus as on [a Details page](#details),** with the format of each track and whether it is external. Without those, two tracks in one language could look the same.
- **Left and Right on Play seek too,** in both directions, and the focus goes to the bar with the first press.
- **Up and Down leave the bar,** since Left and Right seek there. Down goes to Play, wherever the mark is, and Up to the button that leaves the player.
- **Up from the buttons under the bar goes to Play,** also from the ones at the right, which are nearer to the bar.
- **A picture of the place shows over the mark,** with the time under it. At the ends of the bar both stop at its end. Without [previews on the server](../core/images.md#previews), only the time shows. The subtitles are hidden meanwhile, since they belong to where the film still is.
- **Subtitles move above the controls,** except [styled ones](../android-shared/structure.md#styled-subtitles), which the controls cover.
- **The controls go away the moment the video plays:** when it starts, after a pause, after seeking and after Restart. A key brings them back, and without another one they go away after 5 seconds (provisional), but not while a menu is open.
- **A long press of OK is one press.** Its rest does not reach Play, which has the focus by then, and would let the film go on.
- **Skip intro shows by itself for 5 seconds when the intro of an episode starts,** when [the server has marked it](../core/server-data.md#asking-jellyfin). A paused film does not use them up. OK goes on at the end of the intro. It does not go with the controls, and is above the bar while they show, where Up from the bar leads to it.
- **While Skip intro shows without the controls, OK never pauses.** Down and then OK does, or Back first. Once gone, it only comes back when the film goes back into the intro. A movie never has it, whatever the server has marked.
- **Episodes opens a list over the lower part of the film,** in the place of the controls. It has the seasons and the episodes of one of them, and starts at the one that plays. Another one plays at once. OK on the one that plays goes on with it. Back brings the controls again, on Episodes.
- **A movie has Chapters in its place,** and no Next episode. OK plays from the start of a chapter. Without chapters there is no button.
- **The film goes on under the list,** unless it was paused.
- **While the film is paused, "Paused" is right above the logo, whatever its shape,** and appears with it, as ["Featured" does on Home](#home). An episode's number and title are below the logo, and never move.
- **The controls and the name of what is paused fade in and out together.** Menus and lists fade too.
- **At the end the player closes.** The next episode has a button, and [does not start by itself yet](https://linear.app/eitanha/issue/EPH-7).
- **"More settings" is left out,** since nothing that belongs in it is built.
