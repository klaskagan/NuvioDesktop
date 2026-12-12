---
name: nuvio-subagent-build
description: On-demand routine for building a large NuvioDesktop task with subagents. A fresh implementer subagent does each plan task, a reviewer subagent checks it against the spec and for quality, fixes loop until clean, then a whole-branch review. Use ONLY when the user explicitly asks for it ("subagent-driven development", "build this with subagents", "use the subagent loop", /nuvio-subagent-build). Never pick it on your own, not even for a big task. Offer it in one line at most.
---

# Subagent build (on demand)

Adapted from Superpowers' subagent-driven-development (MIT, Jesse Vincent) for this repo.
It runs only when the user asks for it. The default way to build stays in
`.agents/working-method.md`: one session does the work, with an independent spec review
before handoff.

You are the **controller**. You plan, dispatch, read reports, keep the ledger and decide.
Subagents implement and review. You do not write the task code yourself: a fix you make
in the controller skips review.

## When it fits

- A plan of 3 or more tasks that can be built and tested one after another, each with a
  clear check: a perf pass, a refactor across many files, a test-suite fix, a settings
  page with its logic, a data-layer change with UI on top.
- It fits poorly for one visual screen tuned by eye: the loop cannot judge how it looks.
  Say so if the user asks for it there, then do it if they still want it.
- Parallel, independent features still go to separate worktree sessions
  (nuvio-bug-batch, server task runs), not to this loop.

## Setup

1. **Worktree.** Work in the task's app worktree (AGENTS.md, cut from local
   `nuvio-redesign`). Never in the main checkout.
2. **Plan.** It needs a written plan: Global constraints (the design frame's content or
   the bug's acceptance, pasted as text, the strings and ru/lt rule, the reference screen),
   then numbered tasks, each with files, steps and its test or check. Keep it outside the
   repo: the Nuvio Work row's page body, copied into the ledger folder as `plan.md`.
   If there is no plan yet, write one first and show it to the user before Task 1.
3. **Ledger.** `~/Documents/Nuvio/sdd/<branch>/progress.md`, first line
   `# Subagent build ledger: <branch>, plan <link or path>`. It survives compaction: after
   one, trust the ledger and `git log` over memory, and never re-dispatch a task the ledger
   marks complete. Also in that folder: `task-N-brief.md`, `task-N-report.md`,
   `task-N-diff.txt`.
4. **Pre-flight.** Read the plan once against the code. Note conflicts (a file the plan
   misses, two tasks touching the same function, a frame that disagrees with the plan) and
   write a ruling for each in the ledger before Task 1.

## Models

Subagents run on `opus` with effort `medium` (reviewers get it from the
`nuvio-spec-reviewer` agent definition). The whole-branch review and a round-4
fixer run on `opus` with effort `high`. Always pass the model: an omitted one inherits
the controller's.

## Per task

1. **Brief.** Record `BASE=$(git rev-parse HEAD)`. Write `task-N-brief.md`: the Global
   constraints, then the task's full text from the plan, then interfaces and decisions from
   earlier tasks that this one needs. Exact values live only in the brief. No history of
   earlier tasks.
2. **Implementer.** Dispatch one fresh subagent with the implementer prompt below. One
   implementer at a time, never two in parallel (same worktree and shared Gradle lock).
   Save its agent id for the fix loop.
3. **Report.** It returns a status:
   - `DONE`: go to review.
   - `DONE_WITH_CONCERNS`: read the concerns. Rule on them in the ledger, then review.
   - `NEEDS_CONTEXT`: answer, then resume the same implementer.
   - `BLOCKED`: give more context, split the task, or re-dispatch on effort `high`. If the
     plan itself is broken, stop and ask the user.
4. **Review.** Write `git log --oneline BASE..HEAD`, `git diff --stat BASE..HEAD` and
   `git diff -U10 BASE..HEAD` into `task-N-diff.txt`. Dispatch a fresh reviewer
   (`subagent_type: nuvio-spec-reviewer`, which can only read files) with the reviewer prompt
   below. Do not tell it what to ignore.
5. **Fix loop** when the review has spec ❌, a Critical or an Important finding:
   - Rounds 1 to 3: resume the same implementer with the open findings word for word.
   - Round 4: a fresh implementer on effort `high`, told "a prior implementer tried this
     3 times, read the report file for what was tried".
   - Each round ends with a scoped re-review by a fresh `nuvio-spec-reviewer`, given the
     open findings and the fix diff only (`FIX_BASE..HEAD`):
     each finding ADDRESSED or NOT ADDRESSED, plus new breakage in the fix diff.
   - After round 4, stop the loop: rule on each open finding (fix later, accept, or ask
     the user) and park it in the ledger.
   - Minor findings never enter the loop. Ledger them as `Task N: minor (deferred): …`.
   - Ledger line per round: `Task N: fix round R/4 (X addressed, Y open, commits a..b)`.
6. **Complete.** Ledger `Task N: complete (commits a..b, review clean)` or
   `(K parked)`. Then the next task.

Keep going between tasks without asking the user. Record each decision you take for them
as `Ruling: <what> — <why> — <cost if wrong>`.

**Stop and ask only for:** something destructive or irreversible, an account or synced
data change (AGENTS.md backup rules), a merge or push, a visible choice the frame and plan
do not answer and that the user would clearly want to make, or a plan so broken that every
way on is a guess.

## Finish

1. **Whole-branch review.** Diff from `git merge-base nuvio-redesign HEAD` to `HEAD` into a
   file. One `nuvio-spec-reviewer` on effort `high` with the reviewer prompt, the full Global
   constraints, and the ledger's deferred and parked lines to triage.
2. **One fix wave** if it finds anything: a single fixer with the whole list, then one
   scoped re-review. No second wave. What is left is parked with a ruling.
3. **Focused tests** for the changed areas, and full-app UI tests when UI changed, run
   by you through `scripts/gradle-locked.sh`.
4. **Review launch** with the nuvio-review-launch skill when anything visible changed.
5. **Handoff** (AGENTS.md format) plus two lists copied from the ledger: "Rulings I made"
   (every `Ruling:` line, with its cost if wrong) and "Deferred minors". Update the Nuvio
   Work row.
6. Landing is nuvio-land after the user approves. Delete the ledger folder once the
   branch is merged.

## Implementer prompt

```
You are implementing Task N of a NuvioDesktop plan, in the worktree <path>.
Read first, in order:
1. <ledger>/task-N-brief.md: your requirements. Use its exact values word for word.
2. AGENTS.md, .agents/working-method.md, and the parts of
   .agents/skills/nuvio-project-patterns/SKILL.md and .agents/ui-consistency.md
   that cover what you touch.
Context: <one line on where this task fits, interfaces from earlier tasks>.

Rules:
- Ask now if the requirements or approach are unclear. Report NEEDS_CONTEXT
  instead of guessing.
- Build exactly the task. Follow the reference screen and shared components the
  brief names. Every visible word is a string resource with ru and lt values.
- Logic and bug tasks: write the test first, one red run, fix, one green run.
  Run Gradle only through scripts/gradle-locked.sh, focused tests while you work.
- Do not launch the app for review, merge, push, or touch accounts. Do not
  dispatch subagents of any kind.
- Commit your work in this worktree with a clear message ending in
  "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>".
- Read your own diff before reporting: missing requirements, extra scope,
  names, tests that check behaviour rather than mirror code.
Write the full report to <ledger>/task-N-report.md: what you built, files,
commits, test commands with their output, and concerns. Reply only with:
status (DONE, DONE_WITH_CONCERNS, NEEDS_CONTEXT or BLOCKED), commits, a
one-line test summary, and concerns.
```

## Reviewer prompt

```
You review one task of a NuvioDesktop plan (your agent definition has the rules).
Read: the brief <ledger>/task-N-brief.md, the implementer's report
<ledger>/task-N-report.md (claims, not facts), and the diff
<ledger>/task-N-diff.txt (commit list, stat, full diff, read it once).
Look outside the diff only to check a risk you can name, and say what you checked.
Return two verdicts:
1. Spec: ✅ or ❌. List each requirement of the brief and Global constraints that
   the diff misses, gets wrong, or goes beyond. Include states (loading, empty,
   error), ru/lt strings, smooth transitions, Esc and keyboard reach when UI changed.
2. Quality: findings marked Critical (wrong behaviour, crash, data loss), Important
   (likely bug, missing test for changed behaviour, breaks a rule in AGENTS.md or
   .agents/ui-consistency.md) or Minor. Give file:line and why for each.
A rationale in the report never lowers a finding's severity. If test evidence is
missing from the report, that is a finding.
```
