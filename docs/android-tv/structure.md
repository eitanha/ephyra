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

## Not decided yet

- The screens after Home and how they connect.
