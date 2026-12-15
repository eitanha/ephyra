# jf: a fast Jellyfin client

`jf` is a placeholder name. Three native apps share one Rust core:

- **Android TV:** Kotlin, Android Views, Media3 ExoPlayer. The main performance target is a low-end TV.
- **Android phone:** Kotlin, Jetpack Compose, Media3 ExoPlayer.
- **Desktop (Windows, macOS, Linux):** Qt 6 with a QML interface drawn on top of mpv's own native video window.
- **Rust core:** API client, cache, sign-in, settings and every playback decision, bound to Kotlin with UniFFI and to Qt with CXX-Qt.

No code has been written yet. The design comes first: read the docs below before writing any.

## Docs

- [Structure](docs/structure.md): components, how they fit together and the top-level layout
- [Plan](docs/plan.md): build order, what is pending and open questions
- [Common coding conventions](docs/common/conventions.md)
- One folder per component in `docs/`, each with `structure.md` and `conventions.md`
- Component skills in `.claude/skills/`
- [Desktop framework decision](docs/adr/0001-desktop-framework.md)

Coding agents start at [CLAUDE.md](CLAUDE.md).
