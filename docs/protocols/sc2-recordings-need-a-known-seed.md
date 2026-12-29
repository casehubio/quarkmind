---
id: PP-20261229-5eed01
title: "Every SC2 recording is made with a known random seed"
type: rule
scope: repo
applies_to: "All SC2 recorder tests, scripts that launch them, and QuarkusSC2Transport.createGame"
severity: important
refs:
  - docs/sc2-recording-seeds.tsv
  - docs/sc2-physics-constants.md
  - docs/guides/test-catalog.md
violation_hint: 'A recorder launched without `-Dstarcraft.sc2.random-seed`, or a recording whose seed is not in the file'
created: 2026-12-29
---

The seed decides the start base, the enemy's race and the order of SC2's unit list on every loop, and with it who is handled first. The same launch with the same seed is the same game: three launches with seed 1 were equal in every position, order and list on all 3411 loops, one with seed 2 parted on loop 0 (#857).

**How to record.** `-Dstarcraft.sc2.random-seed=1`. With the Maven profile `sc2` a launch without a seed fails before the game is created. The file holds the seed under `options`, `starcraft.sc2.random-seed`; the baselines in `calibration/` hold it as `randomSeed`. **Not yet:** `PatchToPatchWalkProfilerTest` writes its own file, without options and without the seed. One scenario may have any number of recordings, one per seed; the same seed twice gives nothing new, except to show that it repeats. To get the other base, take another seed.

**The recordings made before 2026-12-29** hold no seed. They are as good as evidence as before and need not be made again. Their seeds were read out of the replays SC2 saves of every launch (`~/Library/Application Support/Blizzard/StarCraft II/Replays/Multiplayer`): `docs/sc2-recording-seeds.tsv`, 857 of 864 known, `?` for the other 7. An old recording comes out again with its seed: 4 of 4 made once more on 2026-12-29 (`fix-p0-q25-top-a`, `-top-b`, `-bot-a`, `aband-chain-q12-bot-a`) are equal in every row and every list. Give the recorder the seed and the `options` the file holds.
