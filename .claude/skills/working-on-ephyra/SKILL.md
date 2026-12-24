---
name: working-on-ephyra
description: Ephyra's structure docs and guides, and how to work from them. Use before designing, writing or reviewing anything in this repo, and before answering a question about how it is built.
---

The docs in `docs/` are the design. Code follows them, and they are agreed with the user before the code is written.

## 1. Read the docs the task needs

List every doc with the case it is for:

```bash
grep -rn "Read when" docs
```

Read `docs/structure.md`, then each doc whose case matches the task. Structure docs say what a component does and how it connects to others. Guides say how its code is written.

Trace the change from the screen to the server to find the components it reaches: a new button often needs something new in the core. For anything the user sees, also open the design that the UI guide links to. If you cannot open it, ask the user for a picture of that screen.

Done when, for every component on that path, you have read in full its `structure.md`, each doc next to it whose case matches the task, and each guide that covers its code. If the work later reaches another component, read that one's docs before continuing there.

## 2. Settle what is open

A point is open when a doc lists it under "Not decided yet" or "To settle", and also when the task needs an answer that no doc gives. For each open point the task depends on, give the user your recommendation and let them decide. Write the answer into the doc before writing the code that depends on it.

## 3. Work from the docs

When the code shows that a doc is wrong, or that it leaves out something another component relies on, stop and propose the change to the doc. Once the user agrees, commit the doc and the code together.

## 4. Check the result against the docs

Go through each guide you read, rule by rule, and compare your changes with it. Done when every rule is either followed or named to the user as an exception, with the reason. Say what was tested, where, and what was not.
