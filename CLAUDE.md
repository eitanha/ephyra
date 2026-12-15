# CLAUDE.md

Instructions for coding agents working in this repo. `jf` is a placeholder for the app's name.

## What this repo is

A Jellyfin client: three native apps (Android TV, Android phone, desktop) over one shared Rust core. Speed, low CPU and low RAM come first; the low-end Android TV is the main performance target. Start with [docs/structure.md](docs/structure.md).

## Read before you work

1. [docs/structure.md](docs/structure.md): the components, which way dependencies point, the contracts between components, app-wide budgets and the top-level repo layout.
2. [docs/common/conventions.md](docs/common/conventions.md): rules for every component (SH-n), what MUST and SHOULD mean, and when to stop and ask.
3. Your component's folder, `docs/<component>/`: its design in `structure.md` and its rules in `conventions.md`.

## Skills

Each component has a skill in `.claude/skills/<component>/SKILL.md`. Load the skill for the component you are changing before you plan the change. If a change crosses a boundary, load both skills. Before editing anything in `docs/`, this file or a `SKILL.md`, load `writing-agent-docs`.

| Component | Skill | Structure | Rules |
| --- | --- | --- | --- |
| Rust core | `rust-core` | [docs/rust-core/structure.md](docs/rust-core/structure.md) | [docs/rust-core/conventions.md](docs/rust-core/conventions.md) |
| Android shared layer | `android-shared-layer` | [docs/android-shared-layer/structure.md](docs/android-shared-layer/structure.md) | [docs/android-shared-layer/conventions.md](docs/android-shared-layer/conventions.md) |
| Desktop bridge | `desktop-bridge` | [docs/desktop-bridge/structure.md](docs/desktop-bridge/structure.md) | [docs/desktop-bridge/conventions.md](docs/desktop-bridge/conventions.md) |
| Desktop glue | `desktop-glue` | [docs/desktop-glue/structure.md](docs/desktop-glue/structure.md) | [docs/desktop-glue/conventions.md](docs/desktop-glue/conventions.md) |
| Android TV UI | `android-tv-ui` | [docs/android-tv-ui/structure.md](docs/android-tv-ui/structure.md) | [docs/android-tv-ui/conventions.md](docs/android-tv-ui/conventions.md) |
| Android phone UI | `android-phone-ui` | [docs/android-phone-ui/structure.md](docs/android-phone-ui/structure.md) | [docs/android-phone-ui/conventions.md](docs/android-phone-ui/conventions.md) |
| Desktop UI | `desktop-ui` | [docs/desktop-ui/structure.md](docs/desktop-ui/structure.md) | [docs/desktop-ui/conventions.md](docs/desktop-ui/conventions.md) |

## Workflow (MUST)

1. **Design review first.** Hold the planned change against `docs/structure.md`, the component's `structure.md` and the conventions before writing code.
2. **Document before code.** Before writing a component, or a new module, screen or FFI call inside one, document it in `docs/<component>/structure.md` and get it reviewed.
3. **Small subtasks.** Never take on one huge task. Split the work into small subtasks and do each one separately, following the design and the conventions.
4. **Code, then revise the doc.** Write the code to match the doc. If the code ended up differing, revise the doc in the same pull request so it always matches the code.

Stop and ask instead of guessing in the cases listed under "When to stop and ask" in [docs/common/conventions.md](docs/common/conventions.md).

## Other docs

- [docs/plan.md](docs/plan.md): build order, what is pending and open questions.
- [docs/adr/](docs/adr/): decision records, starting with the desktop framework choice.
