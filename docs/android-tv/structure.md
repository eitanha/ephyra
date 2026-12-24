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
| `SignInActivity`, where the app starts | Who's watching, Manage, Add a server, Sign in | When a user is picked or signs in, with the account's id |
| `MainActivity` | Home, and every page after it | To switch user, or at Sign in for the user's server when their sign-in has ended |

- **Who's watching is always first.** Without any server it is replaced by Add a server.
- **"Add user" signs in to the server that was added last.** "Change server" there adds another one.
- **Adding a server leads to Sign in,** and Back from there does not return to the address.
- **Manage is where a user signs out.** The design has no TV page for it, so this one is ours: the user, "Done" and "Sign out". The session is closed by then, as [signing out needs](../core/servers.md#signing-in).

### Home

[What its rows are](../android-shared/structure.md#home) comes from the shared layer. The [design](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p) says how it looks, and [performance](performance.md) how it is drawn. What the design leaves open:

| Question | Answer |
| --- | --- |
| Which part of a backdrop does a narrow card show? | The middle. Jellyfin does not say where the subject is |
| An episode's card | The episode's own picture with the logo of its series. Without a picture, the backdrop of the series |
| A card without a logo | Its title |
| A card without a backdrop | Its poster while narrow. Open, it is dark, with the poster at the right and the logo or title at the left |
| A card without any picture | Dark, with its title |
| The details under the selected card, while a key is held | Hidden. They come back when the key is let go |
| Genres in the details | The first two |

- **The bar leads to Movies and TV Shows,** and the user's picture to Who's watching. It has no Search yet.
- **The dot at the server's name turns grey** when the server cannot be reached.
- **Pages that are not built yet** open `LaterScreen`, which only says so.

## Not decided yet

- The screens after Home and how they connect.
