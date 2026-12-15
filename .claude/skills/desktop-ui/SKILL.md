---
name: desktop-ui
description: Use for any work on the desktop QML UI in desktop/qml/: screens, components, the transparent player screen and its controls, the Theme singleton, QML modules, focus and keyboard navigation, and Qt Quick tests. Use it for any .qml file, even a small change. Load it before planning the change, not after.
---

# Desktop UI

The desktop UI is QML. It only lays out, binds and animates; anything that decides something lives in the desktop bridge's screen QObjects. During playback mpv draws the video in its own native layer, and the QML window is a transparent layer on top, so the player screen draws only its controls.

## Read first

Read these in full at the start of every task. They change as the code grows, so don't work from an earlier read.

1. `docs/components/desktop-ui.md`: the structure of the QML UI. The code follows this doc.
2. `docs/conventions/shared.md`: the shared conventions every component follows (SH-1 to SH-15), what MUST and SHOULD mean, and when to stop and ask.
3. `docs/conventions/desktop-ui.md`: this component's rules (DU-n).
4. `docs/architecture.md`: how the UI fits with the bridge and the glue.

## Workflow (MUST)

1. Design review. Hold the planned change against the component doc and the conventions. If it adds or changes screens, modules, shared components, the theme or the test plan, update `docs/components/desktop-ui.md` first and get that reviewed.
2. Split the work into small subtasks, each one pull request.
3. For each subtask, write the code to match the doc and the rules, with tests, and run the checks below.
4. If the code ended up differing from the doc, revise the doc in the same pull request.

Stop and ask instead of guessing in the cases the shared conventions' "When to stop and ask" lists.

## Crossing into another component

- Anything QML needs to know or decide that isn't there yet: also load `desktop-bridge`, because it belongs in a screen QObject.
- A change to the window or the player screen's transparency: also load `desktop-glue`.

## Checks before you finish

From `desktop/`:

- `qmllint` with zero warnings and a `qmlformat` check on every changed module.
- Configure, build and test with a preset from `CMakePresets.json` (`cmake --preset`, `cmake --build --preset`, `ctest --preset`), which runs the Qt Quick tests.

Then go through the done checklists at the end of both conventions files.
