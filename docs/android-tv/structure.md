# Android TV UI: structure

**Read when:** changing anything in `android/app-tv/`.
**Covers:** what the TV app owns and the limits it works within.
**How UI code is written:** [UI guide](ui-guide.md). **Building the first version:** [prototype plan](../prototype-plan.md). **Project overview:** [structure.md](../structure.md). **View models, player and images:** [Android shared layer](../android-shared/structure.md).

The TV screens and D-pad focus, in Kotlin with Android Views. This app is the project's main performance target.

- Screens bind to ViewModels from the Android shared layer; the app holds no Jellyfin rules.
- No dependency on `app-mobile`.
- Sign-in offers Quick Connect first, with username and password as the fallback ([core](../core/structure.md#signing-in)).
- The [performance budgets](../structure.md#performance-budgets) are measured here first. Cold start matters most: low-RAM TVs kill background apps, so almost every launch is a cold start.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Android Views, not Compose | Less work per frame on a weak TV | A different UI style from the mobile app |

## Not decided yet

- Views or Compose. Views is assumed until both are [compared on the TV](../prototype-plan.md#2-views-or-compose).
- The list of screens and how they connect.
