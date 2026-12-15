---
name: desktop-glue
description: Use for any work on the desktop glue in desktop/src/: main.cpp, the VideoHost interface and its backends in platform/ (Windows DirectComposition, macOS Core Animation in Objective-C++, Wayland subsurfaces, X11), creating the mpv handle with the video layer's native window, stacking and resizing the video and UI layers, and input routing. Use it for any C++ or Objective-C++ in the repo. Load it before planning the change, not after.
---

# Desktop glue

The desktop glue is the thin C++ layer of the desktop app. It starts the app, creates the native video layer for each OS, creates the mpv handle with fixed video and input options, places the transparent QML layer on top, and hands the mpv handle to the desktop bridge. It holds no logic about Jellyfin data.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/desktop-glue.md`: the structure of the glue and the layer model per OS. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/desktop-glue.md`: this component's rules (DG-n), including the C++ and Objective-C++ style.
4. `docs/architecture.md`: how the glue fits with the bridge and the QML UI.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes a backend, the `VideoHost` interface, the mpv options, the hand-over to the bridge, input routing or the test plan, update `docs/components/desktop-glue.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request. Keep each OS backend's change in its own subtask.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists.

## Crossing into another component

- A change to the mpv handle or how it is handed over: also load `desktop-bridge`.
- A change to the QML window or the player screen's transparency: also load `desktop-ui`.

## Checks before you finish

From `desktop/`:

- clang-format check, clang-tidy and clazy with no new warnings.
- Configure, build and test with a preset from `CMakePresets.json` (`cmake --preset`, `cmake --build --preset`, `ctest --preset`) on the OS whose backend you changed. CI builds all three.

Then go through the done checklists at the end of both conventions files.
