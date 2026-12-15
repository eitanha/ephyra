# Jellyfin client: coding conventions (shared)

*Dec 15, 2026*

This file holds the shared conventions: every rule that applies to all components, what MUST and SHOULD mean, and when to stop and ask. Each component file holds only the rules specific to that component and assumes you have read this one, so read this file first, then your component's file, then that component's architecture doc. The repo layout and module boundaries are in [Jellyfin client: code structure and conventions](../code-structure.md), and the overall design is in [Jellyfin client architecture](../architecture.md). In the repo this file becomes `docs/conventions/shared.md`, and each component file becomes `docs/conventions/<component>.md`.

## How to use this doc

1. Find your component in the table below. If a change touches two components, read both files.
2. Read this file and your component's file in full before writing code.
3. Read your component's architecture doc. The architecture decides what to build; this doc decides how the code is written. If they disagree, follow the architecture and say so in your pull request so the doc gets fixed.
4. When a change crosses a boundary, also read the file on the other side. The FFI crates `jf-ffi-kotlin` and `jf-ffi-qt` follow the Rust rules on the Rust core file as well as their own file. Android TV UI and Android phone UI follow the Kotlin style on the Android shared layer file. A change to how the mpv handle is created or handed over touches both Desktop glue and Desktop bridge.
5. Name rules by their id, such as `RC-4`, in review comments, commit bodies and pull request descriptions.

## Components

| Component | Code it covers | Language and toolkit | Rule ids | Commit scope | Rules | Architecture doc |
| --- | --- | --- | --- | --- | --- | --- |
| Rust core | `core/` workspace: `jf-core`, `jf-api-models`, `jf-cli`, `jf-test-support`, benches | Rust, Tokio, SQLite | RC | `core` | [Rust core file](rust-core.md) | [Rust core](../components/rust-core.md) |
| Android shared layer | `jf-ffi-kotlin` facade crate, generated Kotlin bindings, `android/shared/` | Rust (UniFFI) and Kotlin, Media3 | AS | `shared` | [Android shared layer file](android-shared-layer.md) | [Android shared layer](../components/android-shared-layer.md) |
| Desktop bridge | `jf-ffi-qt` crate | Rust (CXX-Qt), libmpv | DB | `bridge` | [Desktop bridge file](desktop-bridge.md) | [Desktop bridge](../components/desktop-bridge.md) |
| Desktop glue | `desktop/src/`: entry point and the native video window | C++20, Objective-C++ on macOS | DG | `desktop` | [Desktop glue file](desktop-glue.md) | [Desktop glue and native video window](../components/desktop-glue.md) |
| Android TV UI | `android/app-tv/`, `android/benchmark-tv/` | Kotlin, Android Views | TV | `tv` | [Android TV UI file](android-tv-ui.md) | [Android TV UI](../components/android-tv-ui.md) |
| Android phone UI | `android/app-phone/`, `android/benchmark-phone/` | Kotlin, Jetpack Compose | PH | `phone` | [Android phone UI file](android-phone-ui.md) | [Android phone UI](../components/android-phone-ui.md) |
| Desktop UI | `desktop/qml/` | QML, Qt Quick | DU | `desktop` | [Desktop UI file](desktop-ui.md) | [Desktop UI](../components/desktop-ui.md) |

Rules on this file use the id SH.

## What MUST and SHOULD mean

- **MUST** is required. CI or review rejects code that breaks it. Changing a MUST rule takes an ADR in `docs/adr/` and an update to this doc in the same pull request.
- **SHOULD** is the default. Depart from it only for a concrete reason, and write that reason next to the code, for example `// Departs from TV-11: this row never holds more than three cards`, or in the pull request description.
- **Why** gives the reason behind a rule, so you can judge cases it doesn't name.
- **Check** says what catches a break: a CI job, a test, or review. Review means the reviewer, a person or an agent, checks it by reading the diff, because no tool does.

## When to stop and ask

Stop and ask in the pull request or the task, rather than guess, when a change would:

- alter a decision in an architecture doc, or undo a departure listed at the end of this file;
- add a dependency, a crate, a Gradle module or a QML module, or change the FFI surface;
- need `unsafe`, a lint suppression or a skipped test that the component file doesn't already allow;
- make a choice that other components would see and no rule covers, or follow one rule by breaking another.

Never turn off a lint, skip a test or loosen a setting to get CI green.

## Words used in every file

- **Core:** the Rust core crates. The core owns the Jellyfin API, the cache, playback decisions, progress reporting, image URLs and settings.
- **FFI crate:** `jf-ffi-kotlin` (UniFFI) or `jf-ffi-qt` (CXX-Qt). Each one converts and forwards between the core and one platform. The Kotlin one is also called the facade.
- **Screen logic:** the per-screen state and actions a UI binds to. On Android it is a ViewModel in the Android shared layer. On desktop it is a screen QObject in the Desktop bridge.
- **UI model:** an immutable value made for drawing one item, such as `HomeRowUi`, built from core records off the main thread.
- **`PlayerBackend`:** the core's trait for a video player. ExoPlayer implements it on Android, and the Desktop bridge implements it with libmpv on desktop.
- **Video layer and UI layer:** on desktop, mpv draws video into its own native window or surface (the video layer), and the QML window is a transparent layer that the OS composites on top (the UI layer).
- **`VideoHost`:** the Desktop glue interface, with one implementation per windowing system, that creates, stacks and resizes the two layers.
- **Graph:** the hand-written object that builds and holds an app's long-lived objects: `AppGraph` in the Android shared layer, `TvGraph` and `PhoneGraph` in the apps.
- **Budgets:** the start-up, memory and frame-time targets in the high-level architecture doc.
- **`jf`:** a placeholder for the app's name in crate, package and module names. It gets renamed once, everywhere, when the app has a name.

## Rules for every component

**SH-1 (MUST) Put every decision about Jellyfin data in Rust.** API calls, caching, playback decisions, progress, image URLs, settings and desktop screen logic live in the core or an FFI crate. Kotlin, C++ and QML draw screens, play video and call OS services. *Why:* one implementation serves three apps, and UI threads stay free. *Check:* review. An `if` on item type, server version, codec or user setting in Kotlin, C++ or QML is a finding.

**SH-2 (MUST) Keep C++ thin.** Write C++ only for the desktop entry point and the Desktop glue that sets up the native video window, all under `desktop/src/`. *Why:* Rust covers everything else with one toolchain. *Check:* review rejects C++ files anywhere else.

**SH-3 (MUST) Treat each file's performance rules as correctness rules.** Breaking one is a bug. When a change touches a hot path or a list screen, post benchmark numbers in the pull request. *Why:* the target TV is very low end, and the budgets are measured. *Check:* review and the Benchmarks job.

**SH-4 (MUST) Use each language's mainstream formatter, linter and naming guide, set up as the component file says.** The only exceptions are the departures at the end of this file. *Check:* CI jobs 1, 2 and 5.

**SH-5 (MUST) Work in small, reviewed steps.** Start each change with a short design review against the architecture doc and this doc. Split the work into subtasks that each fit one pull request, and finish and review each one before starting the next. Never take on a whole component in one change. *Why:* small changes can be checked against the rules one by one.

**SH-6 (MUST) Update the docs in the same pull request as the code.** That covers the component's doc in `docs/components/`, this doc, the architecture doc and the build root's `README.md`. *Check:* review.

**SH-7 (SHOULD) Start from the nearest existing example.** Before writing a new screen, endpoint or test, find a similar one in the repo and follow its shape. *Why:* code from many agents stays consistent.

**SH-8 (MUST) Document a component's structure before writing its code, then keep the doc matching the code.** The repo has a `docs/` folder with one doc per component in `docs/components/`: `rust-core.md`, `android-shared-layer.md`, `desktop-bridge.md`, `desktop-glue.md`, `android-tv-ui.md`, `android-phone-ui.md` and `desktop-ui.md`. Work in this order:

1. Before writing a component, or a new module, screen or FFI call inside one, write or update its doc: modules and files, public types and what each is for, what it calls across component boundaries, which thread each part runs on, how errors flow, and the test plan.
2. Get the doc reviewed. This is the design review from SH-5.
3. Write the code to match the doc.
4. When the code ends up differing from the doc, revise the doc in the same pull request so the two match again.

*Why:* each agent starts from the doc, so a missing or stale doc sends the next agent the wrong way. *Check:* review rejects a pull request that adds or changes a component's structure without the matching change to its doc. Until the repo exists, the component's architecture doc plays this role; it is copied into `docs/components/` when the repo is created, and from then on the file in the repo is the one to update.

**SH-9 (MUST) Never log secrets.** Don't log the access token, `api_key`, a password, or a URL or header that carries one, at any level and in any language. *Why:* logs end up in bug reports. *Check:* review.

**SH-10 (MUST) Load every image at the size it is drawn.** Get image URLs from the core, sized for the slot they fill, and decode them at that size. Never load full-size artwork and scale it down. *Why:* decoding large images costs memory and CPU, worst of all on the TV. *Check:* review; each UI file says how its image loader is set up.

**SH-11 (MUST) Measure performance on release builds only.** Numbers from debug builds mislead, most of all on a slow device. Post release-build numbers from the hardware the component file names. *Check:* review of the numbers in the pull request.

**SH-12 (MUST) Keep user-visible text in the platform's translation resources:** `strings.xml` on Android and `qsTr()` in QML. The core and the FFI crates return data and error kinds, never sentences for the user. *Why:* the apps can be translated without code changes. *Check:* Android Lint and qmllint flag hard-coded text; review for the rest.

**SH-13 (MUST) Use the same log levels everywhere.** `error` for failures the user sees, `warn` for retries and fallbacks, `info` for session and playback milestones, `debug` for requests, `trace` for payload sizes. Release builds log at `info`. *Why:* logs from Rust, Kotlin and C++ read the same way in one bug report. *Check:* review.

**SH-14 (MUST) Cross the FFI boundary once per screen load and once per page, never once per list item.** The core returns everything a screen or a page needs in one call, and the UI side never loops over items calling into Rust. *Why:* each crossing converts data and may switch threads, which adds up fast on the TV. *Check:* review; the FFI round-trip benchmark.

**SH-15 (SHOULD) Read code examples as shapes, not names.** The examples in these files show how a rule looks in code; their type and function names are illustrative. Use the names in the component's doc in `docs/components/`.

## Done checklist for every change

- The component's doc in `docs/components/` was written or updated before the code and matches the code (SH-8).
- Formatters and linters pass with no new warnings and no new suppressions.
- New behaviour has tests at the level the component file names, and CI is green.
- New public items have doc comments.
- Nothing logs a token, `api_key` or password.
- Benchmark numbers are in the pull request if a hot path or a list screen changed.
- The component file's own done checklist holds.
- Other docs are updated (SH-6), and an ADR is added if a decision changed.

## Repo-wide rules

The same commit, branch, review and CI rules cover all three build roots, and every row below is a MUST rule. Setup happens in the order the code gets written: the Rust core and the desktop app first, because both can be built and tested in the cloud, then Android once a real device is at hand. The TV stays the main performance target throughout.

| Area | Rule |
| --- | --- |
| Commits | [Conventional Commits](https://www.conventionalcommits.org/): `feat(core): page library results`. Scopes: `core`, `shared`, `bridge`, `tv`, `phone`, `desktop`, `ci`, `docs`. Imperative subject under 72 characters |
| Branches | Trunk-based on `main`; short-lived `feat/...`, `fix/...`, `chore/...` branches; no long-lived branches until there are releases to maintain |
| Pull requests | One concern each; a template with Before and After, how it was tested, and benchmark numbers when a hot path or a list screen changed; squash-merged once CI is green |
| Versions | One SemVer version for the repo, tagged `v0.x.y`; a change to the FFI surface bumps the minor version while in 0.x |
| Decisions | A short record in `docs/adr/` (MADR template) for each choice that would be expensive to undo: a new dependency, a new FFI shape, a departure from this doc |
| Docs | A `README.md` in each build root saying how to build, test and run it; this doc and the architecture doc kept current in the same pull request as the change |
| Dependencies | Renovate opens update pull requests weekly; CXX-Qt, UniFFI and Media3 updated by hand, one at a time |
| Formatting | `.editorconfig` at the repo root: UTF-8, LF line endings, final newline, no trailing spaces; each language's formatter owns the rest |

## CI checks, in the order they get set up

| # | Job | Runs | Blocks merge |
| --- | --- | --- | --- |
| 1 | Core | `cargo fmt --check`, `cargo clippy -D warnings`, `cargo nextest`, `cargo deny check` | Yes |
| 2 | Desktop | CMake build on Windows, macOS and Linux; `ctest`; `qmllint`; `qmlformat` check; clang-format check; clang-tidy and clazy | Yes |
| 3 | Licenses | `cargo deny` licenses, the Qt module licence list, and (once Android exists) a Gradle license report | Yes |
| 4 | Core for Android | `cargo ndk` builds for `arm64-v8a` and `armeabi-v7a`; `.so` size reported on the pull request | Yes |
| 5 | Android | Spotless (ktlint), detekt, Android Lint, unit and Robolectric tests, `assembleRelease` with R8, APK size reported | Yes |
| 6 | Benchmarks | Criterion on every pull request that touches `core/`; Macrobenchmark on the real TV and the QML profiler on desktop before each release | No; numbers posted on the pull request, release runs done by hand |

## Where we depart from common practice

Every departure below is deliberate: each trades a little convenience for start-up speed, memory or a simpler build. Don't switch any of them back to common practice, even when a linter, a template or a tutorial suggests it. Changing one takes an ADR.

| Component | Common practice | Our choice | Why |
| --- | --- | --- | --- |
| Rust core | Clippy defaults | `pedantic` warnings and `unwrap_used` denied | With `panic = "abort"`, every stray `unwrap` is a possible crash |
| Rust core | rustfmt with nightly options for import grouping | Stable rustfmt defaults | No nightly toolchain in the build |
| Android shared layer | Push callbacks for streams over UniFFI | Pulled subscriptions with `async fn next()` | No Rust threads calling into the JVM, and cancellation works like any other call |
| Android shared layer | Hilt for dependency injection (Google's recommendation) | Manual DI with one graph per app | Hilt adds generated code, build time and start-up work for a graph of a dozen objects |
| Android shared layer | Coroutines on `Dispatchers.IO` for network and disk | No API or database work in Kotlin; Coil handles image downloads | The core does API and database I/O on its own runtime |
| Android TV UI | Leanback for Android TV | Plain RecyclerView with our own focus helper | Leanback is deprecated and heavier than a home row needs (architecture doc) |
| Android TV UI | Compose for new Android UI | Views on the TV, Compose only on the phone | Compose lagged on the TV; Views draw with less work per frame (architecture doc) |
| Android TV UI | Material Components themes on Views | Plain AndroidX Views and our own styles | Fewer theme attributes to resolve and a smaller APK on a weak box |
| Desktop glue | Video drawn inside the UI toolkit's own scene (an embedded video item) | mpv draws in its own native layer, and the OS composites the QML UI on top | The same video path as standalone mpv: best renderer, HDR output and no extra copy per frame, at the cost of one compositing module per OS |
| Desktop UI | Qt Quick Controls platform styles | The Basic style, customized | The lightest controls Qt ships, and the same look on all three systems |
| All | Packaging by layer (`ui`, `data`, `domain`) | Packaging by feature in Kotlin and QML | A screen's code sits together; the layers already live in separate modules and crates |
