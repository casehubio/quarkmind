---
id: PP-20261224-c31e0b
title: "SC2 recordings reveal the map before killing the opponent"
type: rule
scope: repo
applies_to: "All SC2 recorder tests and QuarkusSC2Transport.removeOpponent"
severity: important
refs:
  - docs/sc2-physics-constants.md
  - docs/sc2-worker-ladder.md
violation_hint: 'A recorder that kills the enemy units it finds in the first observation, or a recording used without checking `opponentRemoved` in the file'
garden_ref: "GE-20261224-092d43"
created: 2026-12-24
---

SC2 lists only the units in sight, so killing what the first observation shows leaves the opponent's base alive in the fog, and our own workers can then take other paths, at any loop: two launches of the 12-worker start parted on loop 47. Use `QuarkusSC2Transport.removeOpponent` (Maven profile `sc2`): it reveals the map and then kills everything but one town hall, since a player without buildings loses and the game ends. One trial per launch. The recorders that write through `ProfilerRecordingWriter` list every enemy unit with its loops and refuse to write a file in which one lives on (`EnemyWatch`). `SustainedMiningOrderTraceProfilerTest` and `PatchToPatchWalkProfilerTest` only copy the option into `opponentRemoved`. `WorkerPhysicsProfilerTest`, `PathingDistanceProfilerTest` and `PlaybookSC2RecorderTest` do not write the field, so their files are no evidence; `profiler/check-recordings.py` checks all files, in the Maven build too (`RecordingScriptsTest`). The files under "No evidence: a live enemy" in `docs/sc2-recordings-index.md` are none, at any loop: never derive, score or reject a rule on them (#899). Check `opponentRemoved` in the file itself. A missing field counts as a live opponent. Hard gate in `CLAUDE.md`, to be repeated in every prompt.
