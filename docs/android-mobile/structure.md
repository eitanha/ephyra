# Android mobile UI: structure

**Read when:** changing anything in `android/app-mobile/`.
**Covers:** what the mobile app owns and the limits it works within.
**Project overview:** [structure.md](../structure.md). **View models, player and images:** [Android shared layer](../android-shared/structure.md).

The phone and tablet screens, in Kotlin with Jetpack Compose.

- Screens bind to ViewModels from the Android shared layer; the app holds no Jellyfin rules.
- No dependency on `app-tv`.
- Layouts adapt to screen size, so every screen also uses a tablet well.
- Sign-in offers username and password first, with Quick Connect as the alternative ([core](../core/structure.md#signing-in)).

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| One app for phones and tablets | One app to build and ship; Compose adapts layouts by screen size | Every screen needs a layout that also uses a large screen well |
| Jetpack Compose, not Views | Fast building, and the same UI style as the TV app | [More memory and a later first screen](../android-tv/compose-test.md#results) than Views |

## Not decided yet

- The list of screens and how they connect.
