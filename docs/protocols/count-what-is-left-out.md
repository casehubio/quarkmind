---
id: PP-20261229-888b30
title: "A script that reads recordings counts what it leaves out, with a reason for each"
type: rule
scope: repo
applies_to: "Every script and test that picks cases out of recordings: quarkmind-sc2/src/test/resources/profiler/*.py, RecordedWalks and the tests that read by it"
severity: important
refs:
  - quarkmind-sc2/src/test/resources/profiler/compare-walks.py
  - quarkmind-sc2/src/test/resources/profiler/path-finder-open.txt
violation_hint: 'A bare `continue` or filter in a reader; a score "N of M" where nothing says what is not in M; two readers that may both take the same stretch'
garden_ref: "GE-20261229-237a66"
created: 2026-12-29
---

A score says nothing about cases that never reached it. Every case a reader does not take gets a reason, each reason its count, and the counts are pinned: when one changes, the check fails and somebody looks. A case two readers can find counts once.

`compare-walks.py --check` does this for the walks: the lines "left out" in `path-finder-open.txt` hold the reasons and their numbers. **Not followed yet:** `decision-facts.py` does not say which arrivals it passes over.

Why: until #931 walks home after SC2 had sent a worker on, ways out before a new order and walks cut off by the end of a recording were not compared, and no output said so. When they were added, 26 stretches were counted twice at first, because nothing added up what was read.
