# Desktop UI: structure

**Read when:** changing anything in `desktop/ui/`, or how the window and the player fit together.
**Covers:** the window and entry point, the view models, the player page, and images, logging and storage on desktop.
**Project overview:** [structure.md](../structure.md). **Contracts it uses:** [Rust core](../core/structure.md), [Desktop player](../desktop-player/structure.md).

| Part | Language | Does |
| --- | --- | --- |
| `qml/` | QML | The screens, including `PlayerPage.qml` |
| `ephyra-desktop` | Rust (CXX-Qt) | The desktop's [view models](../structure.md#screen-logic): one `QObject` per screen, which calls the core and exposes the page's state to QML. Also converts core types to Qt types |
| `main.cpp` | C++ | The entry point; creates the Qt window |

QML and the entry point reach the core only through `ephyra-desktop`.

## Core calls to screen state

- The screen QObject awaits core calls. CXX-Qt's `qt_thread().queue(...)` runs a closure on the GUI thread to deliver each result.
- For a subscription, a task loops on `next()` and queues each update to the GUI thread.
- When a screen QObject is destroyed, its core handles are dropped, which stops the work.

## Window and player

The UI owns the window; the [player](../desktop-player/structure.md) owns the [video output](../desktop-player/structure.md#video-output). The UI never calls libmpv.

- **The UI draws** everything the user clicks: menus, seek bar, buttons, track picker. The player draws video and subtitles.
- **One player page.** `PlayerPage.qml` always holds a video item under the controls: empty and transparent when the player uses a native surface, drawing frames when it uses a render context.
- **Choosing the output.** Fixed at build time on macOS and Windows. On Linux, chosen at start-up from the windowing system Qt reports (Wayland or X11), before the window opens, since a render context needs Qt set to OpenGL first.

1. **Start-up:** the UI picks the output, creates the Qt window, creates the player with that output (a native surface gets the window's native handle), and hands the player to the core as its `PlayerBackend`.
2. **Opening the player page:** the UI shows `PlayerPage.qml` and tells the player to show its output; the core calls `load(plan)` and mpv starts drawing.
3. **While playing:** pause, play and seek go from QML through `ephyra-desktop` straight to the player; mpv's events go to the core, and `ephyra-desktop` passes position and state to QML.
4. **Leaving the page:** the player hides its output; the opaque QML screens are back on top.
5. **Resize and fullscreen:** a native surface follows its parent window, or the UI tells it the new size; a render context draws at the video item's size.

## Images

- QML `Image` with `sourceSize` set to the drawn size, so it decodes small.
- Compressed files go in Qt's network disk cache, which the UI sets up; decoded pixels in QML's own image cache.
- Qt's disk cache is keyed by URL, so images download again after the server address switches.
- Qt's network access manager is set up with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any.
- Provisional limit, to adjust after measuring: disk cache 100–200 MB, least recently used files removed first; at most two full-screen backdrops in memory.

## Platform duties

- **Logging:** Qt's message handler (`qInstallMessageHandler`) forwards Qt and QML messages (`qWarning`, `console.log`) to [the core's log](../core/structure.md#logging).
- **Access token:** the OS keychain, behind the core's `SecretStore` trait.
- **Device-only settings:** `QSettings`.
- **Network changes:** the UI tells the core.
- Recent macOS versions ask the user for permission to reach the local network; server discovery and home addresses need it.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Qt 6 + QML | Native speed, no web engine | CXX-Qt is pre-1.0 |
| Qt linked dynamically under LGPLv3 | No commercial Qt license | GPL-only Qt modules excluded |

## Not decided yet

- The list of screens and how they connect.
