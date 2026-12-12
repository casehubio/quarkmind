# EmulatedGame Physics — Rules, Gates and SC2 Recording

These sections lived in `CLAUDE.md` until it became a generated file (`claude-md.yaml`). They are kept here verbatim from the #840 branch so the rules, hard gates and SC2 recording instructions are not lost. Read this before any EmulatedGame physics or economy-accuracy work, together with `docs/sc2-physics-constants.md`.

---

## EmulatedGame Design Rules

These rules are permanent — they apply to all EmulatedGame physics work, regardless of the current priority.

**Before any economy accuracy investigation, read `docs/sc2-physics-constants.md` first.** It documents all resolved issues, starting conditions, calibration results, and known gaps. Many problems have been investigated and fixed in prior sessions — check the resolved-issues index at the top of the doc before re-investigating.

- **No approximations. Replicate SC2's actual mechanisms.** If SC2 uses rectangular tile footprints, use rectangular tile footprints. If SC2 uses per-loop simulation, simulate per-loop. If SC2 uses a flow-field pathfinder, don't substitute a formula. Every approximation — a radius for a rectangle, a formula for a simulation, a constant for a dynamic system — is a compensation by another name. It can never be exactly correct and it creates a treadmill of re-calibration. When you don't know how SC2 does something, investigate first. If investigation is infeasible, document the approximation explicitly as a known gap with an issue to replace it.
- **SC2 profiler data before geometry changes.** Never change dock, deposit, or interaction geometry based on documentation alone ("§3 says circular"). Record per-loop SC2 positions at the affected heading angles and verify the actual geometry. Use `mineral-8w-run1.json` (8 workers at different headings) or record new data. See `docs/sc2-physics-constants.md` §20 "Validation Gates".
- Never use compensation constants. If the EM doesn't match SC2, fix the root cause.
- Always use `double` arithmetic. No integer truncation in the income path.
- **Real SC2 is available.** The SC2 client is installed and `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate.
- **Calibrate from controlled SC2 dual-run baselines only.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds — they confound physics with player behaviour and cannot isolate economy accuracy. Create isolated playbooks (economy-only, specific scenarios) and record SC2 baselines for them.
- **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
- **Use real maps and real terrain.** The TorchesAIE 160×208 pathing grid is recorded at `terrain/Torches AIE.pathgrid` and loaded via `MapTerrainCache`. The EM must run on the same map terrain as SC2 — flat grids, synthetic maps, or coordinate offsets create noise that masks real physics errors. If a comparison runs the EM on different terrain from SC2, the results are not valid for calibration.
- **Empirical over Liquipedia.** Liquipedia values are reference points for sanity-checking, not calibration targets. Liquipedia rates assume idealised conditions (close distances, no contention) that diverge 5-30%+ from real SC2 at standard map distances. When empirical SC2 data conflicts with Liquipedia, record both values and the delta in `docs/sc2-physics-constants.md`, but always use the empirical value.
- Per-tick delivery deltas must be exact multiples of 5 (mineral cargo). Non-5-multiples indicate a compensation factor artifact.
- SC2 randomises event processing order per game loop ([PySC2 docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)). The EM shuffles worker processing order per loop via `Random(42)` in `WorkerSimulation` (#634) — three shuffle points: mineral worker step, patch acquisition, collision resolution. See `docs/sc2-physics-constants.md` §1b.
- **Rectangular footprints, not radii.** SC2 buildings and resources have rectangular tile footprints on the pathing grid — never radii. Use radii only where SC2 genuinely uses radii (unit-unit collision). For pathing grid obstacles, building collision (`enforceWall`), and edge-point calculations, use rectangular tile footprints from `SC2Data.buildingFootprint()`. See #733.
- **Mining workers do NOT collide with other workers.** SC2 per-loop recording (#826) confirmed: workers walk straight through other workers (0.131u closest approach vs 0.75u collision diameter, 10 consecutive cycles, both gather and return legs). Walk extension at moderate saturation (2.0-3.0 w/p) is from SC2 auto-mining patch selection — workers that arrive at occupied patches wait then switch to less-saturated patches, adding walk distance. Workers route around terrain obstacles (buildings, mineral patches, walls) only. All steering code (`applyApproachSteering`, `empiricalShape`, `returnShape`, K/R constants) has been removed (#826). See §15 in `docs/sc2-physics-constants.md`.
- **Isolate to minimum data before calibrating.** Always start physics debugging from one worker, no obstacles, per-loop trace. Add complexity incrementally: one obstacle, then two workers, then full saturation. Never calibrate aggregate statistics (mean walk distance across 36 workers) without first understanding single-worker behavior. Shape-function calibration from aggregate data wasted weeks — a single-worker-plus-obstacle trace revealed the fundamental model gap in minutes.
- **For non-determinism: incremental feature isolation, then collection ordering check.** Test progressively more complex scenarios (economy only → +training → +buildings → +expansion) until the divergence appears — the first failing scenario identifies the trigger. Run three instances, not two (the three-run pattern reveals whether it's a static leak, JIT, or identity-hash ordering). Then search for `IdentityHashMap`, `HashMap`/`HashSet` keyed by objects without `hashCode()` override, and `.values()`/`.keySet()` iteration on them. See `docs/sc2-physics-constants.md` §23 for the full methodology.

---

## Walk Distance Accuracy (TorchesAIE)

**1-probe cycle: EM=105 = SC2=105.** Fixed-point direction decomposition + speed-gated arrival. Physics layer validated.

**SC2 walk targets (from profiler data extraction):**

| w/p | SC2 | Source |
|-----|-----|--------|
| 1.0 | 2.919u | mineral-8w-run1.json per-worker extraction |
| 1.5 | 2.955u | mineral-12w-run1.json |
| 2.0 | 3.482u | mineral-16w-run1.json |
| 3.0 | 4.300u | mineral-24w-run1.json |
| 4.5 | ~2.98u | mineral-36w-run1.json (sparse — only 16 trips) |

### Walk physics — implemented and validated

- **Fixed-point direction decomposition** — movement deltas truncated to 20.12 fixed-point per component, matching SC2's vector decomposition. 1-probe cycle: 103→105 (exact SC2 match)
- **Circular deposit model** — `returnTarget` uses `edgePoint(basePos, dockPos, DEPOSIT_DISTANCE)` where `DEPOSIT_DISTANCE=2.874`. SC2 deposit distance varies ±6% with heading (2.845–3.034u). Circular RMSE=0.076u. Heading-dependent variation not yet modelled — see §15b in physics MD
- **Return target uses dock direction** (#838) — deposit toward docking point (via `miningTarget`), not toward patch center. Confirmed by SC2 profiler: deposit heading matches dock heading at all 8 measured angles
- **Residual speed at deposit** (#839) — workers preserve 1 acceleration step of speed through deposit→walk transition. Applied after both DEPOSIT_DURATION_LOOPS=0 (immediate) and DEPOSIT_DURATION_LOOPS>0 (phased) transitions
- **Total-path deceleration** — `moveOneLoop` computes `totalRemainingDist` through all NavMesh waypoints for the stopping distance check. Workers decelerate based on distance to final destination, not to intermediate triangle-boundary waypoints
- **Speed-gated arrival threshold** — arrival requires speed ≤ 2×decelStep, matching SC2's "docking snap"

### Auto-mining contention — arrival-time model (#831 closed, #840 in progress)

SC2 uses **lazy redistribution**: workers always walk to their targeted patch first, contention is resolved on arrival only. No assignment-time slot checking.

**SC2-verified from unit order tags (2026-12-12) — see `docs/sc2-physics-constants.md` §15b "VERIFIED" before touching reroute code:** a worker's patch changes only at the dock of the patch it is targeting, only when another worker is already there, within 1–3 loops of arrival; retargets chain dock to dock; there is no sticky home — the next trip targets the patch last mined; workers sharing a patch use the same dock point. What decides stay-vs-retarget and how the new patch is chosen are NOT determined. The bullets below describe the **EM as built**, which differs (sticky `homePatch`, reroute only from home, 30-loop secondary reroute). Always record order targets (`HarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`) — never infer a worker's patch from positions.

- **`homePatch`** on `SimulatedWorker` — stable home assignment, **sticky** across trips (reroute is a temporary detour, home doesn't change)
- **No from-base reroute** (#840) — `returnToPatchOrReassign` always walks to home. SC2 workers don't check occupancy before walking
- **Arrival-time reroute** — on arrival at occupied home, reroute to nearest available by **walk distance** (NavMesh pathfinder via `rerouteDistance`). `homePatch` unchanged. Only reroute FROM home (not alternatives), preventing cascade
- **Secondary wait reroute** — after `REROUTE_THRESHOLD_LOOPS` (30) of waiting at home, re-check for alternatives via walk distance; `homePatch` unchanged
- **Saturation-based reroute suppression** — `REROUTE_MIN_COWORKERS=2`: reroute paths gated by `countHomeWorkers >= 2`. At ≤2 workers per patch, workers wait (SC2: 0% switch at 1.5 w/p)
- **Balanced-first initial assignment** — `assignToNearestPatch` for first `patchCount` workers (all patches, 1 per patch); `assignWeightedPatch` for excess (worker-to-dock distance scoring from rally position)
- **8w distribution: `[1,1,1,1,1,1,1,1]`** — SC2 profiler confirmed, all patches used. No dead-patch detection (removed — SC2 assigns evenly at 1.0 w/p)
- **12w distribution: `[1,1,2,1,2,2,1,2]`** — SC2 profiler confirmed. Doubles the 4 patches nearest to rally point
- **Rally-position spawn** (#840) — `onWorkerProducedAtBase` spawns at `rallySpawnPos` (Nexus edge), not base center

### Hard Gates — Violation = Stop and Revert

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction distance geometry without SC2 profiler data at the affected heading angles. Record per-loop SC2 positions and verify the actual geometry matches the proposed model.

**Gate 2 — 1.0 w/p ≤5% after any walk change.** At 1.0 w/p there are 0 reroutes — walk distance is pure geometry.

**Gate 3 — No regression at any validated saturation level.** A regression at ANY level is a hard stop — diagnose before committing.

**Gate 4 — 1-probe cycle must still be 105 after any walk change.** The most fundamental invariant.

**Gate 5 — Path first, timing second.** Verify spatial paths match SC2 (deposit/dock positions, walk trajectory) before comparing walk distances or timing. A walk distance match from wrong endpoints is coincidence, not correctness.

### Remaining fix path

| # | Issue | Scale | What |
|---|-------|-------|------|
| 1 | **#840** | M/Med | Heading-dependent deposit distance — SC2 varies 2.845–3.034u, EM uses fixed 2.874u. Two outlier headings at ~17° and ~73° show +0.13-0.16u. Simple geometric models tested and rejected. Next: investigate SC2 arrival/stopping mechanics |
| 2 | **#840** | S/Med | Per-loop path tracing at 2.0+ w/p — verify reroute paths match SC2 profiler (walk-distance selection done, needs path comparison) |
| 3 | **#841** | S/Low | 2.0 w/p reroute timing — assess after path matching complete |
| 4 | **#844** | S/Low | 3.0 w/p reroute rate — assess after path matching complete |
| 5 | **#834** | S/Low | Validate interaction distance rules on other building types (CC, Hatchery) |
| 6 | **#845** | S/Med | Return-leg 2wp residual gap after shape fix |
| 7 | **#782** | M/Med | Record gas walk at multiple distances (gas 3w +22.5%) |

**Closed:** #847 (dead-patch detection — removed, SC2 assigns evenly), #846 (NavMesh mineral patch obstacles), #843 (NavMeshBuilder IdentityHashMap non-determinism), #842 (NavMesh hole boundaries), #831 (walk distance contention), #826 (reroute cascade), #830 (return-leg residual), #832 (approach animation stationary), #833 (patch facing 0° not 270°), #835 (mineral routing), #836 (Nexus routing), #837 (patch contention), #810 (NavMesh wall-graze DP), #813 (NavMesh spatial index), #815 (economy path comparison), #620 (delivery timing)

---

## Recording SC2 Baselines

**Record SC2 profiler data (per-loop worker positions for calibration):**
```bash
# SC2 profiler tests are tagged @Tag("sc2") — excluded from default surefire.
# Use the -Psc2 Maven profile to include them.
mvn test -Psc2 -pl quarkmind-sc2 -Dtest=WorkerPhysicsProfilerTest#profileDebugCreate1w
```
SC2 is launched automatically by `QuarkusSC2Transport.connect()` — it reads the executable path from `~/Library/Application Support/Blizzard/StarCraft II/ExecuteInfo.txt`, launches with `-listen 127.0.0.1 -port 8168 -displayMode 0`, and connects via WebSocket. **Do NOT launch Battle.net** — the test drives SC2 directly via the binary, not through the launcher. Maps must be in `~/.quarkmind/maps/` (e.g. `TorchesAIE_v4.SC2Map`). The SC2 binary is x86_64; Rosetta 2 is required on Apple Silicon. Output JSON files land in `src/test/resources/profiler/`.

**Known issue (2026-12-09):** SC2 retail builds Base98310+ broke API mode on macOS (s2client-proto#214). The binary exits with code 1 immediately from CLI. **Workaround:** A sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/` restores API mode. The `%sc2` profile config points `starcraft.sc2.executable-path` at this engine automatically. Profiler tests accept `-Dstarcraft.sc2.executable-path=...` to override.

**If the sideloaded engine is missing (`~/.quarkmind/sc2-96883/` does not exist), rebuild it:**

```bash
# 1. Install mpsc2 in a temporary venv
python3 -m venv /tmp/mpsc2-env
/tmp/mpsc2-env/bin/pip install https://github.com/devindeng94/mpsc2/releases/download/v0.3.4a1/mpsc2-0.3.4a1-py3-none-any.whl

# 2. Patch compat_engine.py for the current retail build (mpsc2 was written for Base98310)
#    In /tmp/mpsc2-env/lib/python3.*/site-packages/mpsc2/compat_engine.py:
#    - Change SOURCE_BUILD to match your Versions/BaseXXXXX directory number
#    - Update SOURCE_SHA256 to: python3 -c "import hashlib; from pathlib import Path; print(hashlib.sha256(Path('/Applications/StarCraft II/Versions/BaseXXXXX/SC2.app/Contents/MacOS/SC2').read_bytes()).hexdigest())"
#    - Line ~174: change `!= '5.0.17.98310'` to `.startswith('5.0.17.')` (or match your .build.info version)
#    - In the verify() function (~line 213): add `if 'download' in item: return` as the first line

# 3. Prepare the compatibility engine
/tmp/mpsc2-env/bin/python -m mpsc2 prepare-macos-compat \
  --installation "/Applications/StarCraft II" \
  --destination ~/.quarkmind/sc2-96883
```

