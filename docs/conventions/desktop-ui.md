# Coding conventions: Desktop UI (QML)

**Read the [Shared conventions](shared.md) file first.** This file holds only the rules specific to the Desktop UI, and it assumes the shared rules (SH-n). QML here follows Qt's [QML coding conventions](https://doc.qt.io/qt-6/qml-codingconventions.html) unless a rule below says otherwise.

- **Covers:** `desktop/qml/`.
- **Structure:** `docs/components/desktop-ui.md`; until the repo exists, the [Desktop UI architecture doc](../components/desktop-ui.md).
- **Not here:** anything that decides something. Screen logic lives in the Desktop bridge's screen QObjects (SH-1); QML only lays out, binds and animates. The native video window belongs to the Desktop glue.
- **Rule ids:** DU-n.
- **How playback looks:** mpv draws the video in its own native layer, and the QML window is a transparent layer that the OS places on top. So the player screen draws only its controls.

## Design

**DU-1 (MUST) Bind declaratively to the bridge's objects in `Jf.Models` and to their model roles.** JavaScript may format a single value for display, and nothing more: no transforming, sorting, filtering or deciding. *Why:* decisions in QML can't be shared or unit-tested, and JavaScript is slower than the compiled bindings. *Check:* review; ask for a new property on the screen QObject instead.

```qml
// Bad: QML decides from Jellyfin data
visible: item.type === "Episode" && item.parentIndex > 0

// Good: the screen QObject decides and exposes the answer
visible: item.showsEpisodeNumber
```

**DU-2 (MUST) Show lists with `ListView` or `GridView`, light delegates and `reuseItems: true`.** Never use `Repeater` or `Column` for a long list.

**DU-3 (MUST) Load screens and heavy panels through a `Loader` whose `active` follows visibility.** Don't create every screen at start-up and hide it.

**DU-4 (MUST) Take colors, sizes and fonts from the `Theme` singleton.** No literal colors or pixel sizes in screens.

**DU-5 (MUST) Use Qt Quick Controls with the Basic style, customized.** Not Fusion, Material or the native styles. *Why:* a deliberate departure, listed on the Shared conventions file: Basic is the lightest style and looks the same on all three systems.

**DU-6 (MUST) Make everything work from the keyboard and a remote,** using `KeyNavigation` and `FocusScope`. Nothing may be mouse-only.

**DU-7 (MUST) Keep `PlayerScreen.qml` transparent.** The controls overlay is its only drawn content. Nothing opaque, no `Rectangle` and no image may cover the video area while playing. *Why:* the OS composites the UI layer over mpv's video layer, so anything opaque hides the video. *Check:* the transparency screenshot test (DU-19).

```qml
// Bad: the root paints over the video
Rectangle { anchors.fill: parent; color: "black" }

// Good: the root draws nothing; only the controls have a background
Item {
    id: root
    anchors.fill: parent
    PlayerControls { anchors.bottom: parent.bottom }
}
```

**DU-8 (MUST) Leave subtitles to mpv,** which draws them in the video layer. Never draw subtitles in QML.

**DU-9 (MUST) Hide the player controls after a few seconds, and stop all animation while they are hidden.** No clocks, spinners or animated effects left running over playing video. *Why:* every change on the UI layer makes the OS compose it again over the video (DU-14).

## Performance

**DU-10 (MUST) Give every `Image` a `sourceSize` equal to the size it draws, and `asynchronous: true`** (SH-10 applies).

**DU-11 (MUST) Hide things with `visible: false`, not `opacity: 0`.** A transparent item still costs.

**DU-12 (SHOULD) Use anchors and fixed sizes inside delegates,** not `RowLayout` or `ColumnLayout`, which run an extra layout pass.

**DU-13 (MUST) Don't use `layer.enabled`, `ShaderEffect` or `MultiEffect` without a profiler trace** in the pull request that shows it is worth it.

**DU-14 (MUST) Keep the UI layer still while video plays.** It redraws only when something on it changes, so an idle overlay costs the compositor nothing per frame.

**DU-15 (MUST) Let the Qt Quick compiler compile all QML ahead of time in release builds.** Read the `qmlsc` output and fix any function it could not compile, usually by adding types.

**DU-16 (MUST) Profile with the QML profiler on Windows, macOS and Linux before each release** (SH-11 applies).

## Testing

**DU-17 (MUST) Give each reusable component a Qt Quick Test case with stub models,** starting with `PosterCard`, `HomeRow` and the player controls.

**DU-18 (MUST) Run `qmllint` on every module in CI with zero warnings allowed.**

**DU-19 (MUST) Keep a screenshot test that checks the player screen is fully transparent outside the controls.**

## QML style (all MUST)

| Rule | Setting |
| --- | --- |
| Formatting | `qmlformat` with default settings, checked in CI |
| Files | One component per file, `UpperCamelCase.qml`; screens end in `Screen`, reusable parts are plain nouns |
| Modules | One `qt_add_qml_module` per folder, URIs `Jf.App`, `Jf.Screens`, `Jf.Components`, `Jf.Player`, `Jf.Theme` |
| Attribute order | `id`, property declarations, signals, functions, object properties, child objects, states, transitions (Qt's order) |
| Ids | `lowerCamel`; the root item's id is `root` |
| Properties | Typed (`int`, `string`, `url`, model types), never `var` where a type fits; `required property` for delegate data; `readonly` where QML shouldn't write |
| Scoping | `pragma ComponentBehavior: Bound` in files with delegates; no unqualified access to outer ids (qmllint flags it) |
| Text | Every user-visible string in `qsTr()` (SH-12) |

## Done checklist

- No decision about Jellyfin data was written in QML (DU-1).
- The player screen is still transparent, and its screenshot test passes (DU-7, DU-19).
- `qmllint` and `qmlformat` are clean, and `qmlsc` compiled every function (DU-15, DU-18).
- Every new `Image` has `sourceSize` and `asynchronous: true` (DU-10).
- New reusable components have a Qt Quick Test case (DU-17).
- The shared done checklist holds.
