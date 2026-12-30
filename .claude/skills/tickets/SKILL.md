---
name: tickets
description: Ephyra's tickets on Linear. Use for any work with a ticket (EPH-…), from creating one to closing it, for choosing what to do next, and when something stays open after your task.
---

The tickets are in the project Ephyra on Linear, team `EPH`. A ticket says what is still to do. How Ephyra works is in `docs/`, and the ticket points there.

## When a ticket gets its plan

A ticket gets its **plan** when it moves to In Progress, which is when its work starts, so the plan fits the code of that day. In Backlog and Todo a ticket describes the problem and waits. What to do next is in Todo.

## What a ticket says

The title is what the user gets, or what is wrong. The description has these parts, in this order:

````markdown
How it is now, what should be different, and the doc that describes it: "Section" in `docs/…`.

**Design:** [Home, loading, TV](https://claude.ai/artifact/6iXDsSYSCwKi5azox8eq2p#artboard-Home-Loading-TV), …

**Needs first:** EPH-6, because …

## To decide
- The question? **Recommendation:** the answer, because …

## Plan
1. **Docs:** …
2. **Core:** …
3. **Android shared:** …
   ```kotlin
   …
   ```
4. **TV:** …
5. **Check:** …
````

Every ticket has the first part. A ticket that changes the UI has "Design", in any status: a link to each artboard in the UI design that shows the change, for every device it is for. The link ends in `#artboard-` and the artboard's file name without `.dc.html`. When no artboard shows the change yet, "Design" says so. "Needs first" and "To decide" are there when they have something to say, in any status. Work that is only measuring or trying also has a checklist, with one box for each result.

Write for someone who knows Ephyra but not the conversation the ticket came from, and name files by their path in the repo.

## Create one

1. Search the project, also among the closed tickets. If one covers it already, add to that one.
2. Write the description, without a plan.
3. Give it the project, a milestone and labels. Each label's description on Linear says when it fits. What they leave out:
   - A ticket has one kind: Bug, Feature, Improvement, Performance or Clean code. One that is only a decision has none.
   - It has every Part whose code the work changes. Docs, tests and the mock server count only when they are the work itself.
   - **Polish** is for something that already works and gets smoother or nicer.
   - **Needs a decision** stays on for as long as "To decide" has a point.
4. Put it in Backlog, or in Todo when the user asks for that. The user also sets the priority, and decides what is canceled or deleted.

## Write its plan

1. Read the docs the work needs, as step 1 of the skill `working-on-ephyra` says, and then the code: every file that will change, what calls it, and [how similar problems are solved now](../../../docs/code-guide.md#before-writing-something-new). For a change in the UI, also open the source of each artboard under "Design", which has its layout, sizes, colors, texts and states.
2. Write one step for each component, in the order they can be built: the docs, the core, the shared layer, the apps. A step says in words what changes, and in which file or type. The design follows the [code guide](../../../docs/code-guide.md): a step that adds a type with behaviour names its one job, and the existing code it is built like, or says that there is nothing like it.
3. Add a short code snippet to each step where code settles something words leave open: the signature of a new type or function, the shape of new data, a call that changes, or the few lines that are easy to get wrong. The rest of the step stays in words.

   A snippet shows the code as it will be after the work, so much of it can be new. It is based on the code of today: it fits where it will go, follows the guide for that code, and builds on the types, functions and components that are there. What it uses and does not add is real, with the name and parameters it has in the repo, or in the version of the library the repo uses. Layout and values are those of the artboard. The step names what is new. What you could not find out, it says in words.
4. Put every point that no doc answers under "To decide", with your recommendation.
5. End with **Check**: the tests to add, and what to try where, so that anyone can tell whether the work is done.
6. Hold every snippet against what it builds on: find each name the work does not add in the repo or the library, compare each call to it with its definition, and compare layout and values with the artboard. Then go through each guide you read, rule by rule, and compare the plan with it. Correct what differs.

Done when every file, type, function, doc section and artboard in the ticket exists or is named as new, every snippet fits the code and the artboards it builds on, every rule of those guides is followed or its exception is under "To decide", and every point the steps depend on is either in the docs or under "To decide".

## Start the work of one

1. Read the whole ticket, with its comments and related tickets. When "Needs first" names one that is not done, tell the user before you go on.
2. Move the ticket to In Progress, and [write its plan](#write-its-plan). If it has one, compare it with the code and the docs as they are today, and correct it.
3. Create the ticket's branch from `main`, before the first change. Every ticket has its own, also when only the docs change, and its work reaches `main` through the pull request of that branch. Take the name from the ticket's `gitBranchName`: Linear links a branch to its ticket by the `eph-…` in the name.
4. Settle every point under "To decide" with the user. Write each answer into the doc and into the step that needs it, and take the point off the list.
5. Work as the skill `working-on-ephyra` says. When the work leaves the plan, change the plan in the ticket too.

## Finish one

It is In Review while its pull request is open, and Done once the work is on `main` and every point under **Check** has passed. Until then it stays open, and says which points are left.

Create a ticket for everything you found and did not do. Then correct each ticket that names this one under "Needs first".

## Change one

Read the description right before you change it, and keep what the user wrote. Afterwards read the ticket back from Linear, and tell the user what changed, with a link.
