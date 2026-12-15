# CLAUDE.md

Instructions for coding agents working in this repo. `jf` is a placeholder for the app's name.

## What this repo is

A Jellyfin client: three native apps (Android TV, Android phone, desktop) over one shared Rust core. Speed, low CPU and low RAM come first; the low-end Android TV is the main performance target. Start with [docs/architecture.md](docs/architecture.md).

## Read before you work

1. [docs/architecture.md](docs/architecture.md): the overall design, performance budgets and the component table.
2. [docs/code-structure.md](docs/code-structure.md): repo layout, module boundaries and which way dependencies point.
3. [docs/conventions/shared.md](docs/conventions/shared.md): rules for every component (SH-n), what MUST and SHOULD mean, and when to stop and ask.
4. Your component's doc in `docs/components/` and its rules in `docs/conventions/` (same file name).

## Skills

Each component has a skill in `.claude/skills/<component>/SKILL.md`. Load the skill for the component you are changing before you plan the change. If a change crosses a boundary, load both skills.

| Component | Skill | Structure | Rules |
| --- | --- | --- | --- |
| Rust core | `rust-core` | [docs/components/rust-core.md](docs/components/rust-core.md) | [docs/conventions/rust-core.md](docs/conventions/rust-core.md) |
| Android shared layer | `android-shared-layer` | [docs/components/android-shared-layer.md](docs/components/android-shared-layer.md) | [docs/conventions/android-shared-layer.md](docs/conventions/android-shared-layer.md) |
| Desktop bridge | `desktop-bridge` | [docs/components/desktop-bridge.md](docs/components/desktop-bridge.md) | [docs/conventions/desktop-bridge.md](docs/conventions/desktop-bridge.md) |
| Desktop glue | `desktop-glue` | [docs/components/desktop-glue.md](docs/components/desktop-glue.md) | [docs/conventions/desktop-glue.md](docs/conventions/desktop-glue.md) |
| Android TV UI | `android-tv-ui` | [docs/components/android-tv-ui.md](docs/components/android-tv-ui.md) | [docs/conventions/android-tv-ui.md](docs/conventions/android-tv-ui.md) |
| Android phone UI | `android-phone-ui` | [docs/components/android-phone-ui.md](docs/components/android-phone-ui.md) | [docs/conventions/android-phone-ui.md](docs/conventions/android-phone-ui.md) |
| Desktop UI | `desktop-ui` | [docs/components/desktop-ui.md](docs/components/desktop-ui.md) | [docs/conventions/desktop-ui.md](docs/conventions/desktop-ui.md) |

## Workflow (MUST)

1. **Design review first.** Hold the planned change against the architecture doc, the component doc and the conventions before writing code.
2. **Document before code.** Before writing a component, or a new module, screen or FFI call inside one, write or update its doc in `docs/components/` and get it reviewed.
3. **Small subtasks.** Never take on one huge task. Split the work into small subtasks and do each one separately, following the design and the conventions.
4. **Code, then revise the doc.** Write the code to match the doc. If the code ended up differing, revise the doc in the same pull request so it always matches the code.

Stop and ask instead of guessing in the cases listed under "When to stop and ask" in [docs/conventions/shared.md](docs/conventions/shared.md).

## Other docs

- [docs/skills.md](docs/skills.md): how the component skills are built.
- [docs/adr/](docs/adr/): decision records, starting with the desktop framework choice.
