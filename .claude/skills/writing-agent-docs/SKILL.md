---
name: writing-agent-docs
description: Rules for writing and editing this repo's agent-facing docs. Use whenever you create, edit, review, move or delete content in any file under docs/, in CLAUDE.md or in any .claude/skills/*/SKILL.md, including one-line fixes and the doc updates that come with a code change.
---

# Writing agent docs

The readers are coding agents. They load a file to decide or check something, and every line costs context each time it loads. A line earns its place only if deleting it would change what an agent does.

## One home per fact

Each fact lives in exactly one file. Everywhere else, link to it. If you find the same fact twice, keep the copy in the file that owns it (table below) and replace the other with a link.

| File | Holds | Never holds |
| --- | --- | --- |
| `docs/structure.md` | Components with a line or two each, how they depend on each other, contracts between components (calls, errors, playback, secrets), app-wide budgets, cross-component decisions, terms, the top-level repo tree (top folders and each component's root folder) | Anything inside one component, files or subfolders inside a component, rules, sequencing |
| `docs/<component>/structure.md` | That component's files and folders, modules, public interfaces, data flow, threads, performance constraints and budgets, how it talks to its neighbours, how it is measured | Coding rules, other components' internals, open questions, history |
| `docs/common/conventions.md` | Rules for every component (SH-n), what MUST and SHOULD mean, when to stop and ask, done checklist, repo-wide rules, CI checks, deliberate departures | Component rules, architecture beyond a link |
| `docs/<component>/conventions.md` | Rules for that component only | Anything already in common conventions, architecture beyond a link |
| `docs/plan.md` | Status, what waits on the owner, scope, build order, CI setup order, test environments, provisional values, open questions | How things are built, rules |
| `docs/adr/NNNN-*.md` | One decision: status, context, options, decision, consequences, sources | Implementation detail, plans |

- An open question or "decide later" item goes in `docs/plan.md` only.
- A provisional value stays where it is used, marked "provisional" with a link to `docs/plan.md`.
- Docs never say where skills live or how they are built, and never describe agent workflow. That belongs in `CLAUDE.md` and the skills.

## Every file in docs/

1. Title: `# <Component name>: structure` or `# <Component name>: conventions`.
2. Then three lines, in this order:
   - `**Read when:**` the task that should make an agent open this file. Put the trigger first.
   - `**Covers:**` what is in the file.
   - `**Not here:**` what a reader might expect but is elsewhere, each with a link.
3. Statements an agent can check against code: names, paths, numbers, thread names, limits. Not "fast" but "< 16.7 ms per frame on the TV".
4. No dates, no history ("this replaces the earlier plan"), no first person, no "we discussed", no explanation of things a capable engineer already knows.
5. Use the component names exactly: Rust core, Android shared layer, Android TV UI, Android phone UI, Desktop bridge, Desktop glue, Desktop UI. Folder slugs: `rust-core`, `android-shared-layer`, `android-tv-ui`, `android-phone-ui`, `desktop-bridge`, `desktop-glue`, `desktop-ui`. One term per concept; define shared terms once in `docs/structure.md` under Terms, component terms in that component's `structure.md`.
6. Relative links only, and every link and anchor must resolve. Link straight to the owning file; avoid chains of links.

## Rules in conventions files

Format each rule as:

```markdown
**XX-n (MUST) Imperative statement of the rule.** One or two sentences of detail. *Why:* the reason. *Check:* what catches a break (CI job, test, or review).
```

- MUST is required; SHOULD is the default with a written reason to depart.
- Add a short Good/Bad code example only when the rule is easy to misread.
- New rules take the next free id; never reuse or renumber an id, since commits and reviews cite them.
- A component rule never restates an SH rule. Write "(SH-10 applies)" instead.

## CLAUDE.md and SKILL.md

- `CLAUDE.md` is the agent entry point: what the repo is, which docs to read in which order, the workflow, the skills table. Only what an agent cannot work out from the code or the docs. Under 200 lines.
- A `SKILL.md` has frontmatter `name` (lowercase letters, digits and hyphens, at most 64 characters) and `description` (third person, what it does and when to use it, at most 1,024 characters). The body points to the docs and does not restate them.
- A rule that must hold every time belongs in a CI check, not in stronger wording.

## Before you finish

1. Delete test: for each sentence you added or kept, would an agent act differently without it? If not, delete the sentence.
2. Duplicate test: search the other docs for each fact you added (`grep -rn "<key phrase>" docs CLAUDE.md`). If it exists elsewhere, keep one copy and link.
3. Run the checker from the repo root and fix every finding:

   ```bash
   python3 .claude/skills/writing-agent-docs/check_docs.py
   ```

   It checks relative links, anchors, backticked `docs/` paths, the three header lines, and forbidden content in `docs/` (dates, skills locations, open-question sections outside `plan.md`).
