# Jellyfin client: component skills

*Dec 15, 2026*

These are the seven agent skills, one per component, in `.claude/skills/<component>/SKILL.md`. An agent working on a component loads that component's skill, which sends it to the right docs and the workflow to follow.

## How the skills are built

- **They point, they don't copy.** Each skill tells the agent to read the component's structure doc in `docs/components/` and its rules in `docs/conventions/`, so there is one place to keep current. The only rules a skill repeats are the workflow and the checks to run.
- **Names match everywhere.** The skill folder, the component doc and the conventions file share one name: `rust-core`, `android-shared-layer`, `desktop-bridge`, `desktop-glue`, `android-tv-ui`, `android-phone-ui`, `desktop-ui`.
- **The description decides when a skill loads.** It names the folders and the kinds of work that should trigger it, because agents pick skills from the description alone.
- **Every skill carries the same workflow:** document the structure in `docs/components/` first and get it reviewed, then split the work into small subtasks, then write the code, then revise the doc so it matches the code (rules SH-5 and SH-8 in the shared conventions).

## Where the skills point

The skills live in `.claude/skills/<component>/SKILL.md` and point to [the architecture](architecture.md), the seven component docs in [`docs/components/`](components/), and the [coding conventions](conventions/shared.md) in `docs/conventions/`. The root `CLAUDE.md` points agents to both. The gradle and CMake commands in the skills assume the setup the conventions describe; if the build root's `README.md` names different tasks, the README wins.