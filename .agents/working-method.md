# Working method

How agents debug, test, verify, plan and review on Nuvio. It replaces the Superpowers
and Design plugins, which were removed in Dec 2026 because their defaults clashed with
this repo: specs and plans committed to the public repo, a revert-and-rerun test cycle
that tripled Gradle runs, their own worktree and merge flows next to nuvio-land, and a
startup hook that forced a skill on every reply. Ideas below are adapted from
Superpowers (MIT, Jesse Vincent). Project routines still win: worktrees,
nuvio-bug-batch, nuvio-land, nuvio-design-doc, nuvio-review-launch.

## Debugging: root cause before any fix

1. **Reproduce first.** Through the real screen and its click handlers (see AGENTS.md),
   or a failing test. A bug you cannot reproduce is not ready for a fix. Gather more
   evidence (logs, state dumps, a probe at each layer the data crosses) instead.
2. **Trace back to the source.** Follow the wrong value up the call chain (CodeGraph
   call paths help) to where it first goes wrong. Fix it there, not where it shows.
3. **Compare with a working case.** Find the closest screen or flow that behaves
   correctly and list every difference, however small.
4. **One hypothesis at a time.** State it ("X is null because Y runs before Z"),
   change one thing to test it, and keep or drop it on the result. Do not stack fixes.
5. **Stop after three failed fixes.** Three fixes that each move the problem somewhere
   else mean the design is wrong, not the line. Stop, write down what you learned and
   ask the user before a fourth attempt.

Red flags that you skipped this: "quick fix for now", "probably X", a fix you cannot
explain, a timing tweak that makes it pass.

## Tests: wait for conditions, not time

- A full-app UI test waits for the condition it needs (`waitUntil` on a node, a state
  flow value, an idle clock), never a fixed `sleep` or `delay`. A fixed wait passes on
  a fast Mac and fails on the server or under parallel runs. Only tests of a real
  timing behaviour (debounce, idle hide) use a fixed time, with a comment saying why.

## Test first, for logic and bugs

- For a bug or logic change, write the regression test first and run it once red: the
  red run is the reproduction. Then fix and run it once green. That is two runs, not
  more. Do not revert the fix to watch it fail again.
- Pure visual tweaks (spacing, colour, motion tuning) need no test that only mirrors
  the code. They are checked in the review launch and the user's QA.

## Verification before "done"

- No "fixed", "passes" or "works" without a run in this session that shows it, with
  the command and result in the handoff. An earlier run, a build of another change or
  "should work" is not evidence.
- A subagent's or another session's report is a claim. Read its diff and run its
  check before telling the user it is done.

## Plans

- Multi-step work starts with a short plan: files, steps, the test or check for each,
  and what done looks like. Keep it outside the repo (public): in the body of the
  feature's Nuvio Work row, where Codex can read it too, or in the session scratchpad
  for small work.

## Independent spec review before handoff

For a change bigger than a small fix, before the review launch and handoff, spawn one
fresh `nuvio-spec-reviewer` subagent (`.claude/agents/nuvio-spec-reviewer.md`: it can only
read files). Codex, or a tool without that agent, uses a read-only subagent with the same
instructions:

- Write the diff to a file first (`git log --oneline <base>..HEAD`, `git diff --stat` and
  `git diff -U10 <base>...HEAD`, in the scratchpad) and give it that path and the spec
  text: the design frame's content or the bug's description and acceptance. Paste the
  frame content yourself.
  The subagent must not open the design artifact (a session that reads one is woken
  by every new comment on it). Do not give it your own conclusions.
- It runs no Gradle and edits nothing. It lists what the spec asks for that the diff
  does not do: missing controls, states (loading, empty, error), ru/lt strings,
  tests, transitions. Visual fidelity stays with the review launch and the user.
- Check each finding against the code before acting on it, then fix what is real.

The full implement → review loop with a subagent per task (Superpowers'
subagent-driven development) is not a default here. It runs only when the user
explicitly asks for it, through the `nuvio-subagent-build` skill
(`.claude/skills/nuvio-subagent-build/SKILL.md`). Parallel, independent work runs as
separate worktree sessions (nuvio-bug-batch, server task runs).

## Receiving review feedback

- Check a review comment against the code before changing anything, whoever wrote it.
  If it is wrong for this codebase, say why with evidence instead of complying. If it
  is unclear, ask before implementing any part of it.
