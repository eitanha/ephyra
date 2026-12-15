# Jellyfin client architecture: Desktop UI

*Dec 15, 2026*

The desktop UI is written in QML on Qt 6 and runs on Windows, macOS and Linux. It holds layout, animation and input only; every piece of data and logic comes from the desktop bridge's view models. During playback it is a transparent layer over mpv's native video window. It is one component of the [high-level structure](../structure.md), and its coding rules are in its [conventions.md](conventions.md), on top of the [common conventions](../common/conventions.md).

## Modules

| Module | Holds |
| --- | --- |
| `Jf.App` | The root window, navigation stack, global shortcuts |
| `Jf.Screens` | One file per screen |
| `Jf.Components` | Cards, rows, buttons, dialogs, the focus ring |
| `Jf.Player` | Player controls, track picker, seek bar, overlays |
| `Jf.Theme` | Colors, type sizes, spacing, durations as singletons |
| `Jf.Models` | View models from the desktop bridge, imported, never written in QML |

## Screens

| Screen | Built from | Notes |
| --- | --- | --- |
| Home | `ListView` of horizontal `ListView`s | Continue watching, next up, latest per library |
| Library | `GridView` | Paged from the core, placeholder cards while a page loads |
| Details | `Flickable` with a backdrop and an episode list | Backdrop sized to the window |
| Search | Text field and one result grid | Queries go to the core, which debounces them |
| Player | Transparent page with controls over the video window | See below |
| Settings | Simple list pages | Audio, subtitles, quality, renderer options |
| Sign-in | Server address, Quick Connect, password | Password first on desktop |

Screens are loaded asynchronously through a `StackView`, and screens that leave the stack are destroyed rather than kept hidden.

## Player page

- **Transparent:** the player page and the root window clear to transparent, so mpv's native video window shows through. Every other page paints an opaque background.
- **Controls:** a bottom bar with the seek bar, play and pause, tracks and fullscreen, and a top bar with the title. Both fade out after a short idle time and back in on movement or a key.
- **All input here:** the UI layer gets every click and key; mpv has its own input turned off. Space pauses, arrows seek, F toggles fullscreen, a click pauses and a double click toggles fullscreen.
- **No video in QML:** nothing in QML draws or copies video frames. Subtitles are drawn by mpv too.
- **Resize:** controls hide while a window resize is in progress, so a stray frame during the resize shows only video.

## Input

- **Mouse and keyboard first,** with a visible focus ring for keyboard use.
- **Gamepad and remote:** arrow keys and gamepad directions move focus the same way, so the app works from the couch on a living room PC.
- **Shortcuts:** defined once in `Jf.App` and shown in a help overlay.

## Performance rules

- **Compiled QML:** all modules go through the Qt Quick Compiler, and the type-checked bindings are required to compile; a warning fails the build.
- **Delegate reuse:** `ListView` and `GridView` reuse delegates and keep a small cache buffer; delegates are flat, with one `Image` and at most two `Text` items.
- **Images:** every `Image` is asynchronous with a `sourceSize` equal to its displayed size, and the URL already asks the server for that size.
- **No live effects on lists:** no shadows, blur or layer effects inside list delegates. Effects are allowed only on single elements such as a backdrop, and only after measuring.
- **Bindings:** no JavaScript work inside bindings beyond simple expressions; anything heavier belongs in the view model.
- **Default graphics backend:** Qt Quick uses Direct3D 11 on Windows, Metal on macOS, and Vulkan or OpenGL on Linux, since the video no longer runs inside Qt.

## Theme and scaling

- One dark theme to start, with all values in `Jf.Theme`.
- Sizes in device-independent units, so high-DPI screens and mixed-DPI setups scale correctly.
- A larger "10-foot" layout for fullscreen couch use is a later option, built from the same components with bigger theme values.

## Measuring

| Scenario | What it proves | Tool |
| --- | --- | --- |
| Cold start to home rows painted | Start-up and the cache-first load | Timestamps logged from the core and QML |
| Scroll the library grid end to end | Delegate reuse and image loading | Qt Quick render timing, frame times |
| Open details, then start playback | Screen switch and time to first frame | Timestamps from the bridge and mpv |
| Playback with controls shown | That the UI layer adds little GPU or CPU cost over mpv alone | Task manager or `top`, GPU counters |

## Open questions

- Whether the 10-foot fullscreen layout is part of the first release.
- Whether a light theme is wanted.
