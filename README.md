# jf: a fast Jellyfin client

`jf` is a placeholder name. Three native apps share one Rust core:

- **Android TV:** Kotlin, Android Views, Media3 ExoPlayer. The main performance target is a low-end TV.
- **Android phone:** Kotlin, Jetpack Compose, Media3 ExoPlayer.
- **Desktop (Windows, macOS, Linux):** Qt 6 with a QML interface drawn on top of mpv's own native video window.
- **Rust core:** API client, cache, sign-in, settings and every playback decision, bound to Kotlin with UniFFI and to Qt with CXX-Qt.

No code has been written yet. The design comes first: read the docs below before writing any.

## Docs

- [Architecture](docs/architecture.md)
- [Code structure](docs/code-structure.md)
- [Coding conventions](docs/conventions/shared.md), with one file per component in `docs/conventions/`
- Component docs in [`docs/components/`](docs/components/)
- [Component skills](docs/skills.md), in `.claude/skills/`
- [Desktop framework decision](docs/adr/0001-desktop-framework.md)

Coding agents start at [CLAUDE.md](CLAUDE.md).
