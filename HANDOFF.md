# Handoff — quarkmind

## Status

**Single-worker geometry:** DONE. Gates A and B confirmed within 0.013u.
**Multi-worker rerouting:** SC2 mechanism now VERIFIED from SC2's own unit orders (session 2026-12-12, verification only — no EM code changed). The EM does not yet implement it.

**Read first:** `docs/sc2-physics-constants.md` §15b, subsection "VERIFIED — patch retargeting mechanism". It is the authority; older §15b passages that disagree are marked SUPERSEDED / NOT REPRODUCED / UNVERIFIED in place.

## What SC2 does (verified, order-tag recordings)

1. A worker's patch only ever changes at the dock of the patch it is currently targeting. 76/76 retargets (49 production-flow, 27 explicit-command) at gap 0.000u. None at source, none at the deposit point, none mid-walk.
2. A retarget only happens on arrival at a dock where another worker is already standing, within 1–3 loops of arrival. Otherwise the worker queues and is never retargeted later. 197 occupied arrivals in the production-flow run: 49 retargeted, 148 stayed.
3. Retargets chain dock to dock (up to 6 hops in one trip) and can revisit a patch.
4. No sticky home patch. The next trip targets the patch last mined (179/179 trips).
5. Workers sharing a patch use the same dock point (≤0.035u apart, same face). No per-worker dock slots. The "1.33u apart on p0" finding was p0's worker and p3's worker — p3's dock lies inside p0's Minkowski rectangle at that corner.
6. N probes sent to p0: the first to arrive keeps it, all others are retargeted at p0's dock. 8 probes → one per patch on all 8 patches (the old `[2,1,1,1,1,1,1,0]` table was not reproduced).

## What is NOT known — isolate in SC2 before any code change

- What decides stay vs retarget on arrival at an occupied dock. Both happen with the occupant at similar points in its harvest.
- How the new target patch is chosen during sustained mining.
- The exact rule for choosing the new patch. Best candidate so far, NOT verified: **nearest untargeted patch by Manhattan distance (|dx|+|dy|) between patch centres, measured from the patch the worker was sent to.** Scored over the first redirect of every probe in the `side-{3,5,7,8}w-p*` and `gate1-{3,5,8}w-p0` recordings (ties counted as explained): 141 of 156. Other rules on the same data: Manhattan from worker position 125, Euclidean from worker position 116, Euclidean between patch centres 114, shortest measured walked path 117 of 163. In most of the 15 misses p7 is passed over for a farther patch, so the rule is incomplete — find what is different about p7 before implementing. Tie-break order among equal distances is also unknown.
- The 24w and 36w scenarios have not been re-recorded with order tags.

## Where the EM differs from verified SC2

| EM | SC2 |
|---|---|
| ~~`homePatch` sticky across trips~~ — removed in WIP `18c2164b` | Next trip targets the patch last mined |
| ~~Reroute only from home~~ — condition removed in WIP `18c2164b`, but no chain occurs in any run | Dock-to-dock chains |
| Reroute pick accepts only a patch with no miner and no lock | 42 of 93 retargets go to a dock that already has a worker at it |
| ~~Secondary reroute after 30 loops waiting~~ — removed 2026-12-12 (`DockRetargetTest`) | Retarget within 1–3 loops of arrival or never |
| `REROUTE_MIN_COWORKERS` gate | Rule not determined |

## State of the branch (2026-12-12) — WIP, four tests red

`18c2164b` (WIP, not accepted) removes `homePatch`: the next trip targets the patch last mined, a retarget may happen at any occupied dock, the `REROUTE_MIN_COWORKERS` gate counts workers currently targeting the patch (UNVERIFIED), initial assignment uses `assignedPatch`. Hard gates hold (105 cycle; 1.0 = 2.9009u / 0 reroutes; 1.5 = 2.9542u / 0 reroutes). Informational: 2.0 = 2.9044u / 4 reroutes `[2,2,2,2,2,2,2,2]`; 3.0 = 2.9115u / 4 `[3,4,3,2,4,3,2,3]`; 4.5 = 2.9116u / 4 `[6,6,5,4,5,3,3,4]`.

**Red tests — left red on purpose, do not disable or tune:**

| Test | Why it is red |
|---|---|
| `DockRetargetTest#retargetedWorker_canBeRetargetedAgainAtTheNextDock` | No worker is retargeted twice in one trip at any worker count from 9 to 48. SC2 chains up to 6 hops |
| `WalkDistanceInstrumentationTest#walkDistance_increasesWithSaturation` | 2.0 w/p no longer walks further than 1.0 — the EM has almost stopped retargeting |
| `WalkDistanceInstrumentationTest#walkDistance_matchesSC2ProfilerAt1_5and2_0wp` | Same, 2.0 w/p assertion |
| `WalkDistanceInstrumentationTest#perTripPatchSelection_walkDistanceIncreasesAtModerateSaturation` | Same, 3.0 vs 1.0 = 1.00x |

**Why the EM under-retargets:** the reroute pick only accepts a patch with no miner and no lock. Once workers stop returning to a sticky home the distribution evens out and no such patch exists, so arrivals at a dock already holding two workers stay (hundreds per run at 23–24 workers). SC2 always retargets those (30 of 30) and sends 42 of 93 retargets to a dock that already has a worker at it — see §15b "Stay vs retarget by how many workers are already at the dock". Replacing the gate alone changes nothing; the missing piece is how SC2 chooses among occupied patches, which is not determined.

**Stay vs leave with one worker at the dock (new, §15b):** driven mainly by how long the occupant has been at the dock. Occupant there 45+ loops → the arrival stays (153 of 157). Occupant there under 30 loops and a patch with at least 2 fewer workers exists → it leaves (188 of 208). Exact threshold not determined. Retargets never go to a busier patch (374 of 374). With 2+ at the dock: leaves in 130 of 135 across all recordings; the 5 stays are unexamined.

**Target selection is still open.** Scored against all 260 recorded retargets (§15b "Target selection — candidate rules scored"): the chosen patch has the fewest workers at its dock in 254, the fewest targeting it in 243; the best count-then-distance rule explains 187. No rule is verified, and identical setups have given different choices between runs. The 2+-at-dock gate (30 of 30 in SC2) was NOT implemented: with the current free-patch-only pick it changes nothing, and it cannot be tested until the pick exists. Repeatability tested (`repeat-8w-p0-{a..e}`, §15b "Repeatability test"): the patches handed out on each loop repeat exactly across runs; only which of two same-loop probes gets which patch varies. The selection is deterministic, not random among equal candidates — the rule is still to be found. Note the start base is not fixed between SC2 launches (2 of 5 runs spawned at the bottom base).

Misses read one worker at a time (§15b "What the misses show"): on the 114 cleanest retargets, nearest-untargeted by Manhattan between centres explains 106; the 8 misses all pass over the nearest patch (p7 in 6) for the second-nearest. The rule is not mirror-symmetric between the bases (same mirrored worker position, same candidates: bottom picks p4, top picks p6) and depends on the worker's position, not only the origin patch. That experiment is recorded: 68 `pick-*` files, one retargeting probe each (§15b "Single-probe pick experiment"). Where one patch is clearly nearest it is always picked (p0→p3, p3→p0, p5→p4). Where two or more are about equally near, the pick depends on the worker's dock position and on the base, not as a mirror image. Best lead, NOT verified: straight-line distance from the worker to the patch centre rounded down, ties to the lower real y — 65 of 68, all 3 misses from p2. Next: a dense sweep of dock positions on p2, p4 and p7 at both bases (recorder option `-Dtrace.spawnDx/-Dtrace.spawnDy`), read as raw picks, to pin the tie-break.

## Next session — implement the three verified items only

In this order, test-first, one at a time, re-running the §0 walk-distance hard gates after each. Stop and revert if 1.0 w/p moves (it has no reroutes).

1. No sticky home patch — next trip targets the patch last mined.
2. Retarget only at the dock — remove reroute-from-home and the 30-loop secondary reroute.
3. Dock point — straight line from worker to patch centre meeting the Minkowski outline; stop on the first loop inside it (verified for straight approaches only).

Then back to SC2: why p7 is passed over in the Manhattan misses, then stay-vs-retarget.

## Current accuracy

**The "EM (STALE)" column is not what the branch produces.** It was carried over from the post-#831 table. The "EM 2026-12-12" column is `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE` (`-Pdiagnostic`) run on this branch before any reroute change; it is the "before" baseline for the gates.

| w/p | EM workers | SC2 (test target) | EM (STALE) | EM 2026-12-12 | Reroutes 2026-12-12 |
|-----|-----|-----|-----|-----|-----|
| 1.0 | 8 | 2.92u | 2.90u | 2.9009u | 0 |
| 1.5 | 12 | 2.99u | 2.96u | 2.9542u | 0 |
| 2.0 | 16 | 3.48u | 3.56u | 3.6735u | 175 |
| 3.0 | 24 | 4.43u | 3.84u | 2.9129u | 5 |
| 4.5 | 36 | 3.39u | 2.92u | 2.9120u | 5 |

After deleting the 30-loop secondary reroute (2026-12-12): 1.0 = 2.9009u / 0 reroutes, 1.5 = 2.9542u / 0, 2.0 = 3.5851u / 160, 3.0 = 2.9129u / 4, 4.5 = 2.9120u / 4; 1-probe cycle 105.

1-probe cycle (`#singleWorker_torchesAIE_perLoopTrace`, read from output — the test asserts nothing): 105.

**Two sets of SC2 targets exist and have not been reconciled.** Physics doc §0: 2.919 / 2.955 / 3.482 / 4.300 / ~2.98. The test and this table: 2.92 / 2.99 / 3.48 / 4.43 / 3.39.

**Gates in use for #840:** 1-probe cycle = 105; 1.0 row unchanged to four decimals with 0 reroutes; 1.5 row walk distance unchanged to four decimals (reroutes appearing at 1.5 is a stop-and-report, not pass or fail — 12 probes have not been recorded with order tags). 2.0 / 3.0 / 4.5 are reported before and after as information only: the EM runs 16 / 24 / 36 workers spawned at once, the SC2 windows held 23 / 30 probes in production flow.

**Labelling caveat:** the `mineral-16w` window holds 23 probes (2.9 w/p) and `mineral-24w` holds 30. The "2.0" and "3.0 w/p" rows are playbook names, not measured worker counts. Check that the EM side of each comparison runs the same worker count before trusting these errors.

## Recorders and data added

- `HarvestGatherOrderTraceProfilerTest` — N probes to one patch, per-loop order target. `-Dtrace.workers=N -Dtrace.patch=I -Dtrace.loops=L -Dtrace.name=NAME`
- `SustainedMiningOrderTraceProfilerTest` — playbook production flow, per-loop order target. `-Dtrace.playbook=... -Dtrace.workers=N -Dtrace.stabTicks=T -Dtrace.measureTicks=T -Dtrace.name=NAME`
- Run: `mvn test -Psc2 -pl quarkmind-sc2 -Dtest=<class> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2` (about 30 s each)
- Data: `profiler/gate1-{2,3,4,5,8,9,12,16}w-p0-run1.json`, `gate1-8w-p0-long-run1.json`, `sustained-order-16w-run1.json`, `group-{5,8}w-p0-run1.json`, `side-{3,5,7,8}w-p{0..7}-run1.json` (8w has p1–p7 only; p0 is `gate1-8w-p0`)
- `GroupHarvestGatherOrderTraceProfilerTest` — same as the first recorder but one command carrying all unit tags

## What NOT to do

- Do NOT infer a worker's patch from position, heading or walk distance. Record the order target. Position-only attribution near the p0/p3 corner is wrong.
- Do NOT add from-base or mid-walk rerouting. SC2 has neither.
- Do NOT add mineral patches as NavMesh obstacles for worker movement (#846, confirmed regression).
- Do NOT invent a stay-vs-retarget rule; leave the EM's existing gate until SC2 gives one. For target selection the Manhattan candidate above may be used only as a placeholder marked UNVERIFIED.

## Key files

- `docs/sc2-physics-constants.md` §15b
- `quarkmind-sc2/src/test/resources/profiler/`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — the two order-trace recorders, `WorkerPhysicsProfilerTest`
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — EM reroute logic
