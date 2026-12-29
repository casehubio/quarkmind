---
id: PP-20260517-72f3c9
title: "Journal entries must include §Section anchors for epic-close DESIGN.md merge"
type: rule
scope: repo
applies_to: JOURNAL.md in the workspace (.notes/), entries written during any active epic
severity: important
refs:
  - docs/DESIGN.md
violation_hint: "grep '§' .notes/JOURNAL.md returns empty — journal has prose but no §SectionName anchors"
created: 2026-05-17
---

Every entry added to `JOURNAL.md` in the workspace (`.notes/`) during an epic must include a `§Section` anchor in its header — `### YYYY-MM-DD · §SectionName` — where `SectionName` matches a section in `docs/DESIGN.md`. The `work-end` skill only merges anchored entries into DESIGN.md; plain prose is silently skipped with no warning, causing DESIGN.md to drift from the journal. Use `update-design` (invoked from `git-commit`) to generate correctly anchored entries automatically; if committing via other means, add the anchor manually.

**Not followed today (2026-12-29):** the entries in `.notes/JOURNAL.md` have no anchor. `update-design` writes to `ARC42STORIES.MD`, which this repo has, and no step of `work-end` was found that merges the journal. Whether the rule is still needed is open.
