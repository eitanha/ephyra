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

## Not decided yet

- The list of screens and how they connect.
