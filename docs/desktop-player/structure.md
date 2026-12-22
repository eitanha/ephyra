# Desktop player: structure

**Read when:** changing anything in `desktop/player/`, or how desktop video reaches the screen.
**Covers:** the player's interface, its video outputs, and how it uses mpv.
**Project overview:** [structure.md](../structure.md). **Contract it implements:** [`PlayerBackend`](../core/structure.md#playback). **Window, player page and start-up order:** [Desktop UI](../desktop-ui/structure.md#window-and-player).

The `ephyra-player` crate: libmpv plus the code that puts its video on screen. Created with a video output, it takes a [`playback::Stream`](../core/structure.md#the-player) and sends events.

- It depends on `ephyra-core` only for `PlayerBackend` and its types, and on no Qt or QML.
- It owns the video output and draws video and subtitles. It never creates or styles windows.
- It holds the libmpv wrapper, the mpv event loop, the video outputs, and a test program in `examples/` that plays a URL in a plain window with no UI and no server. The test program proves each output on each OS before the UI exists.

## Video output

The video output is how frames get on screen. Everything else in the player is written once for every OS: creating mpv, commands, tracks, events, `PlayerBackend`. The output is an interface with two implementations:

| Output | How frames reach the screen | OS | Status |
| --- | --- | --- | --- |
| Native surface (two layers) | mpv draws into its own surface under the Qt window, which is transparent on the player page; the OS composites the two. Qt keeps its default graphics API | macOS (an `NSView` under Qt's view), Wayland (a `wl_subsurface` below Qt's surface) | Built now |
| Render context (one layer) | mpv draws each frame into an OpenGL framebuffer that the UI's video item places in the QML scene. Qt must render with OpenGL | Windows, X11 | Planned; built once it can be tested on those systems |

With a native surface the player receives a native window handle; with a render context it draws into a framebuffer the video item hands it. Neither needs Qt in this crate.

## mpv

- **Decoding:** VideoToolbox on macOS; VA-API or NVDEC on Linux; D3D11VA once Windows is added.
- **Calls:** mpv accepts calls from any thread. The player uses mpv's non-blocking commands, so `PlayerBackend` methods return at once.
- **Events:** one player thread waits on mpv's events and queues them to the core. The same loop reads mpv's log messages and forwards them to [the core's log](../core/structure.md#logging), up to `info`: the detailed ones contain the request headers.
- **Certificates:** certificate checking is turned on, with the [certificate the user accepted](../core/structure.md#certificates-and-plain-http), if any, as a trusted file. The access token is in the stream's headers.

## Decisions

| Decision | Buys | Costs |
| --- | --- | --- |
| Separate from the Desktop UI | A clean interface with no Qt types; each video output testable alone; per-OS risk kept in one crate | One more crate and boundary for a few hundred lines |
| libmpv | mpv's renderer and hardware decoding | — |
| Native surface (two layers) on macOS and Wayland | mpv's best renderer and HDR output; Qt keeps its default graphics API | One surface implementation per windowing system |
| Render context (one layer) planned for Windows and X11 | A path to those systems without their hard window-layering tricks | Two video outputs to keep; Qt pinned to OpenGL there; weaker HDR on Windows |

## Open questions

- Write the native surfaces in Rust (`objc2`, `wayland-client` crates; leaning this way) or in Objective-C++/C++ built by the crate?
