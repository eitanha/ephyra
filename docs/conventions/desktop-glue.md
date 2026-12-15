# Coding conventions: Desktop glue (C++ and Objective-C++)

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the desktop glue, and it assumes the shared rules (SH-n). The glue is the only C++ in the project, and SH-2 keeps it thin.

- **Covers:** `desktop/src/`: the app entry point (`main.cpp`) and the native video window (`VideoHost` and its backends in `platform/`).
- **Structure:** `docs/components/desktop-glue.md`; until the repo exists, the [Desktop glue and native video window architecture doc](../components/desktop-glue.md), which owns how each OS composites the layers.
- **Not here:** mpv commands and playback logic (the [Desktop bridge](desktop-bridge.md) file), and QML (the [Desktop UI](desktop-ui.md) file).
- **Rule ids:** DG-n.

mpv draws video in its own native layer with `vo=gpu-next`, and the Qt Quick UI is a transparent layer the operating system composites on top. The glue deals only with windows, layers, geometry and input.

## Structure

**DG-1 (MUST) Keep `main.cpp` to start-up:** install the log handler, start the QML engine, create the `VideoHost` and load `Jf.App`. No application state and no Jellyfin logic there.

**DG-2 (MUST) Put each windowing system behind one `VideoHost` interface,** with one backend per system in `platform/` (`windows`, `macos`, `wayland`, `x11`), picked once at start-up. No OS `#ifdef`s in shared code. *Why:* each backend can be read and tested alone. *Check:* `#ifdef` for an OS appears only in the backend factory.

```cpp
// Bad: OS checks spread through shared code
void PlayerWindow::resize(QSize size) {
#ifdef Q_OS_WIN
    SetWindowPos(m_videoHwnd, /* ... */);
#elif defined(Q_OS_MACOS)
    /* ... */
#endif
}

// Good: shared code calls the interface
void PlayerWindow::resize(QSize size) { m_videoHost->setGeometry(QRect({}, size)); }
```

**DG-3 (MUST) Create the mpv handle in the glue,** with the video layer's native handle and the fixed option set (DG-4), then hand it to the desktop bridge. The glue sends no mpv commands, reads no properties and makes no playback decisions. *Why:* the bridge is the single place that drives mpv (DB-9).

**DG-4 (MUST) Use the fixed mpv option set:** `vo=gpu-next`, no on-screen controller or display, no mpv key bindings, no window input, no decorations. No mpv UI or input handling may sit in front of ours.

**DG-5 (MUST) Run Qt Quick on each OS's default graphics API** (Direct3D 11, Metal, Vulkan, or OpenGL where that is the default). Never force OpenGL, and never draw video through Qt's scene graph.

**DG-6 (MUST) Make each backend own its native objects** (windows, views, layers, surfaces) **and release them in its destructor.** Native handles never leave the backend as raw integers.

**DG-7 (MUST) Make `VideoHost` the only code that changes geometry,** and always change both layers in one batch. *Why:* layers that follow window changes on their own drift apart during a resize.

**DG-8 (MUST) Send all input to the UI layer;** the video surface never takes focus or clicks. No input routing that depends on which layer the pointer is over.

**DG-9 (MUST) Report an OS that can't composite at start-up with a clear error, or use the documented X11 fallback.** Never switch silently to a different video path.

**DG-10 (MUST) Keep Jellyfin decisions out of the glue** (SH-1). If a change would add an `if` about Jellyfin data here, it belongs in the bridge or the core.

## Performance

**DG-11 (MUST) Never pass video frames through Qt:** mpv presents straight to its layer, and the compositor blends the UI on top.

**DG-12 (MUST) Hide the video layer and make the UI opaque outside the player,** so browsing costs the same as a plain Qt app.

**DG-13 (MUST) Handle a resize as one batched update of both layers.** No polling of window geometry per frame.

## Testing

**DG-14 (MUST) Build a spike per OS first,** before the bridge drives mpv: a small app that opens the window, plays a sample clip and draws a translucent QML bar over it.

**DG-15 (MUST) Test that the layers stay in step** with a scripted resize and scale change, captured and compared: Windows, macOS and Linux X11 in CI; Wayland on a test machine with GNOME and KDE.

**DG-16 (MUST) Test input** by clicking and typing over the video area and checking the events reach QML.

## Logging

**DG-17 (MUST) Forward Qt's warnings to the tracing subscriber the bridge installs** (DB-19), so there is one log.

**DG-18 (MUST) Log at `info`, from each backend, which windowing system and graphics API it chose at start-up.**

## Style: C++ and Objective-C++ (all MUST)

| Rule | Setting |
| --- | --- |
| Standard | C++20, on the latest Qt 6 LTS release; Objective-C++ (`.mm`) only in the macOS backend, with ARC on |
| Formatting | clang-format, `BasedOnStyle: WebKit`, `ColumnLimit: 100`, which matches Qt's own layout |
| Static analysis | clang-tidy with `bugprone-*`, `performance-*`, `modernize-*` and `cppcoreguidelines-*` minus `owning-memory` and `avoid-magic-numbers`; clazy at level 1 for Qt-specific mistakes; both as errors in CI |
| Warnings | `-Wall -Wextra -Wpedantic` on GCC and Clang, `/W4` on MSVC, as errors in CI |
| Naming | Qt style: classes `UpperCamel`, functions and properties `lowerCamel`, members `m_name`, files lowercase |
| Ownership | QObjects owned by a parent or by the QML engine; COM objects in `ComPtr`; Wayland and X11 objects in small RAII wrappers; everything else in `std::unique_ptr`; no `new` without a parent and no `delete` |
| Signals | Function-pointer `connect` syntax; no string-based `SIGNAL()` and `SLOT()` macros |
| Errors | No exceptions thrown by our code; failures reported through return values or signals |
| Containers | Qt types at Qt API boundaries, standard library types inside |
| Licensing | Qt linked dynamically under LGPLv3; any new Qt module checked for GPL-only licensing before it's added |

```cpp
// Bad: a raw COM pointer that leaks on an early return
IDCompositionVisual* visual = nullptr;
m_device->CreateVisual(&visual);

// Good: ComPtr releases it
Microsoft::WRL::ComPtr<IDCompositionVisual> visual;
m_device->CreateVisual(&visual);
```

```cpp
// Bad: string-based connect, checked only at run time
connect(window, SIGNAL(widthChanged(int)), this, SLOT(onResize()));

// Good: checked by the compiler
connect(window, &QWindow::widthChanged, this, &VideoHost::onResize);
```

## Done checklist

- New OS code sits in its backend; shared code has no OS `#ifdef` (DG-2).
- The glue sends no mpv commands (DG-3).
- Both layers change in one batch, and all input reaches QML (DG-7, DG-8).
- Native objects are owned by RAII types (DG-6 and the Ownership row).
- clang-format, clang-tidy, clazy and the layer and input tests pass on each OS touched.
- The shared done checklist holds.
