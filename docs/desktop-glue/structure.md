# Jellyfin client architecture: Desktop glue and native video window

*Dec 15, 2026*

The desktop glue is the small C++ part of the desktop app in `desktop/src`. Its main job is the video window: mpv draws the video in its own native window with its best renderer (`gpu-next`, HDR included), and the Qt Quick UI sits on top as a transparent layer that the operating system's compositor blends over it. This replaces the earlier plan of drawing mpv inside Qt Quick, so Qt is no longer forced onto OpenGL. It is one component of the [high-level structure](../structure.md), and its coding rules are in its [conventions.md](conventions.md), on top of the [common conventions](../common/conventions.md).

## What it owns

| Part | What it does |
| --- | --- |
| `main.cpp` | Starts the Qt app and the QML engine, loads `Jf.App` |
| `VideoHost` | Creates the app's top-level window, the mpv video layer and the Qt UI layer, and keeps them in step |
| Platform backends | One file per windowing system: Windows, macOS, Wayland, X11 |
| mpv handle | Created here with the video layer's native handle and handed to the desktop bridge, which drives mpv through libmpv's client API |

All player logic lives in the desktop bridge. The glue only deals with windows, layers, geometry and input.

## The layer model

Every platform follows the same model, so QML and the bridge never see a difference:

1. **The app owns the top-level window.** Title bar, fullscreen, minimize and close are the app's, not mpv's.
2. **Bottom layer: video.** mpv renders into a native child surface of that window with `vo=gpu-next` and the platform's best graphics API.
3. **Top layer: UI.** A Qt Quick window with a transparent background, using Qt's default graphics backend on each platform (Direct3D 11, Metal, Vulkan or OpenGL).
4. **The compositor blends them.** Transparent UI pixels show the video; opaque ones cover it. No copy of the video frame ever passes through Qt.

Outside the player, the UI layer paints an opaque background and the video layer is hidden, so browsing costs the same as a plain Qt app.

## Per-platform design

| Platform | Video layer | UI layer on top | Hardest part |
| --- | --- | --- | --- |
| Windows | mpv child window, Direct3D 11 swap chain | Qt child window whose Direct3D 11 swap chain goes through DirectComposition, so its alpha blends over the video | Keeping both swap chains presenting without tearing during live resize |
| macOS | mpv's layer-backed view inside the window's content view | Qt Quick view with a transparent Metal layer, stacked above it by Core Animation | Matching backing scale and EDR (HDR) settings across both layers |
| Wayland | A subsurface for mpv's output under the app's toplevel surface | Qt's surface stacked above as a sibling subsurface, or the UI as the toplevel with video below | mpv has no window embedding on Wayland, so mpv must render to a surface the app hands it |
| X11 | mpv child window via the window id | An ARGB override window kept over the video area | True transparency needs a running compositing manager |

### Windows

- One app top-level window with two child windows in a fixed z-order: video below, UI above.
- mpv renders with `gpu-next` on Direct3D 11 into the lower child window through its window id option.
- The UI child window has no redirection bitmap; Qt presents through DirectComposition, so its transparent pixels show the video underneath.
- Child windows move with their parent, so moving the window needs no syncing; only size changes do.

### macOS

- The window's content view holds two sibling views: mpv's view below, the Qt Quick view above.
- The Qt view's Metal layer is not opaque, and Core Animation composites the two.
- For HDR, the mpv layer turns on extended dynamic range while the UI layer stays standard range, so controls keep normal brightness.

### Wayland

- Wayland has no way to put one app's window inside another by id, so the app creates the surfaces itself: a toplevel surface, a video subsurface below and the UI above.
- mpv needs to render into the video subsurface on the app's own Wayland connection. Getting mpv's Wayland output onto an app-provided surface is the riskiest piece of the whole design, so it is the first spike in the build order.
- Subsurfaces are put in synchronized mode, so a resize commits the video and the UI in the same frame.

### X11

- mpv renders into a child window through its window id option, which X11 supports directly.
- The UI is a 32-bit ARGB window kept above the video area and moved with it.
- Without a compositing manager, transparency does not work. The fallback hides the video-area UI and shows controls in an opaque bar, and the app warns once.

## Keeping the layers in step

`VideoHost` is the only code that changes geometry, and it always changes both layers together.

| Event | Handling |
| --- | --- |
| Resize | Both layers resized in one batch: `DeferWindowPos` with one DirectComposition commit on Windows, one `CATransaction` on macOS, a synchronized subsurface commit on Wayland, back-to-back configure requests on X11 |
| Move | Free on Windows, macOS and Wayland, where layers are children; the X11 UI window is moved with the parent |
| Scale (DPI) change | Both layers get the new scale before the next frame; mpv is told the new size in physical pixels |
| Fullscreen | The app's top-level window goes fullscreen; the layers follow as a resize |
| Minimize or hidden | mpv keeps decoding audio but stops presenting video until the window is visible |

During a fast live resize, one frame of mismatch between video and UI can still show on some systems. Playback controls are hidden while a resize is in progress, so a stray frame shows only video.

## Input routing

- **The UI owns all input.** The UI layer covers the whole window and is never click-through, so every mouse, keyboard, touch and gamepad event goes to Qt.
- **mpv takes none.** mpv starts with its default key bindings, window keyboard and mouse input, on-screen controller and on-screen display turned off.
- **Video clicks:** clicks on transparent areas reach QML like any other click, so a click to pause or a double-click for fullscreen is plain QML.
- **Cursor:** the UI hides the cursor after a short idle time in the player, and shows it again on movement.
- **Focus:** the video child surface never takes keyboard focus; on Windows it is created disabled.

## HDR and color

- mpv handles tone mapping and HDR output through `gpu-next`.
- The UI stays standard range. The compositor places it at the system's standard white level, so controls don't glare over HDR video.
- Where the Wayland compositor has no color management support, HDR falls back to tone-mapped standard range.

## Costs of this design

- **More platform code:** four backends instead of one shared video item, each needing its own tests on real systems.
- **Wayland risk:** depends on getting mpv output onto an app-provided surface.
- **X11 limits:** full transparency only with a compositing manager.
- **In return:** mpv's best renderer, HDR, every subtitle format drawn by mpv, and Qt free to use Direct3D, Metal or Vulkan.

## Testing

- **Spikes first:** one small app per platform that opens the window, plays a sample file and draws a translucent QML bar over it.
- **Resize checks:** a scripted resize and scale change, captured to check that video and UI line up.
- **CI:** Windows, macOS and Linux X11 builds in CI; Wayland checked on a test machine with GNOME and KDE.

## Open questions

- Which Wayland compositors to support from the first release beyond GNOME and KDE.
- Whether the X11 fallback without a compositing manager is worth keeping or X11 users are simply asked to run one.
