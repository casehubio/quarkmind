<!-- GENERATED FILE — do not edit directly.
     Edit claude-md.yaml in this repo + platform.yaml in parent,
     then run: python3 ../parent/docs/claude-md/generate.py
     Source: docs/claude-md/template.md + platform.yaml + claude-md.yaml -->

# CLAUDE.md

**Name:** casehub-quarkmind

## CaseHub Platform Context

**This repo:** StarCraft II AI coaching and strategy platform — emulation engine, replay analysis, CBR strategy routing, emergent agent behaviour

**CaseHub** is a 31-repo Quarkus/Java platform for accountable multi-agent AI systems.
Four tiers:
- **Foundation:** platform, ledger, work, qhorus, eidos, neocortex, connectors, worker, ras, desiredstate, iot, pages, mosaic
- **Orchestration:** engine
- **Integration:** agency, claudony, workers, openclaw, ops, chat-app, casehub-langchain4j
- **Applications:** aml, clinical, devtown, life, drafthouse, quarkmind, soc, fsitrading, scaffold

This repo sits in the **applications** tier.

**Pre-release discipline:**
- Best design is paramount — APIs can change across repos. No backward compatibility constraints.
- Right work in the right repo. Check platform docs first: does this already exist? Is this the right owner?
- Check decisions against the platform for coherence. Don't reinvent what another repo provides.

**Documentation — read via parent, write locally:**

Read all docs — including this repo's — through parent:
- `../parent/docs/INDEX.md` — start here, links to every repo and topic
- `../parent/docs/brief/PLATFORM-BRIEF.md` — full capability catalog
- `../parent/docs/repos/<name>/` — any repo's guides via submodule
- GitHub fallback: `https://raw.githubusercontent.com/casehubio/parent/main/docs/`

Parent aggregates all 31 repos as submodules under `docs/repos/<name>/`.
That includes this repo — don't follow links back into your own repo
through parent; you're already here.

Parent is READ-ONLY. Never commit or write to parent.

Write guide updates to this repo's local copies:
- `docs/guides/consumer-guide.md`
- `docs/guides/contributor-guide.md`

CI syncs local guides into parent's copies automatically.

---

## Project Type

**Type:** java
**Stack:** Java 21 (on Java 26 JVM), Quarkus 3.39.3

---

## Work Tracking

**Issue tracking:** enabled
**Repository:** casehubio/quarkmind

All commits reference an issue — `Refs #N` or `Closes #N`. Before implementation,
check for an active issue. If none, run issue-workflow Phase 1 first.

---

## Documentation Index

| Topic | Document | Section |
|-------|----------|---------|
| Module structure | `docs/guides/contributor-guide.md` | §Module Structure |
| Agentic harness structure | `docs/guides/contributor-guide.md` | §Agentic Harness Structure |
| Plugin system internals | `docs/guides/contributor-guide.md` | §Plugin System Internals |
| Emulation engine | `docs/guides/contributor-guide.md` | §Emulation Engine |
| Replay infrastructure | `docs/guides/contributor-guide.md` | §Replay Infrastructure |
| Plugin seam interfaces | `docs/guides/consumer-guide.md` | §Plugin Seam Interfaces |
| SC2 engine seam | `docs/guides/consumer-guide.md` | §SC2 Engine Seam |
| CBR strategy routing | `docs/guides/consumer-guide.md` | §CBR Strategy Routing |
| Chat agency system | `docs/guides/consumer-guide.md` | §Chat Agency System |
| Visualizer | `docs/guides/contributor-guide.md` | §Visualizer |
| Enemy strategy classifier | `docs/guides/contributor-guide.md` | §Enemy Strategy Classifier |
| Coach mode pipeline | `docs/guides/contributor-guide.md` | §Coach Mode Pipeline |
| QA REST API | `docs/guides/consumer-guide.md` | §QA REST API |
| Quarkus profiles | `docs/guides/consumer-guide.md` | §Quarkus Profiles |
| SC2 worker physics and economy: what to work on, in which order, use cases, decisions, open questions — **start every session here** | `docs/sc2-worker-ladder.md` | whole document |
| Project rules (one walking rule, clean SC2 recordings, plugin seams, ...) — check the index before changing an area | `docs/protocols/INDEX.md` | whole document |
| EmulatedGame physics rules, hard gates, SC2 baseline recording | `docs/sc2-physics-constants.md` | §0 Standing Rules, Hard Gates and SC2 Recording |
| Economy accuracy — resolved issues and constants | `docs/sc2-physics-constants.md` | §Resolved Issues — Quick Scan |
| Worker contention — when a worker stays or leaves and which patch it takes, SC2 and the EM | `docs/sc2-physics-constants.md` | §0 Auto-mining contention |
| How SC2 finds a worker's way: corner points, path finder, distance to footprints | `docs/sc2-path-finder.md` | whole document |
| Calibration of unit production against replays | `docs/guides/emulator-calibration-process.md` | whole document |
| What is calibrated, against which data, with which numbers | `docs/calibration-catalogue.md` | whole document |
| Ideas for the walking path that failed, with numbers — **look an idea up here before trying it** | `docs/sc2-dead-ends.md` | What does not work |
| Every other idea that failed (one step, braking, phases, choice of patch, gas, economy) — **look here before trying one** | `docs/sc2-dead-ends.md` | Dead ends outside the path finder |
| How the path finder and the choice of patch were found: history, no rules, no evidence | `docs/benchmarks/` | `sc2-path-finder-log.md`, `sc2-patch-choice-evidence.md`; what the audit of 2026-12-29 took out: `sc2-physics-history-2026-12-29.md` |
| Which test proves which rule, and on which recordings | `docs/sc2-physics-constants.md` | §0 Settled rules and the tests that hold them |
| Which SC2 per-loop recordings exist, what each holds, how to look up single walks — read before recording more | `docs/sc2-recordings-index.md` | whole document |
| Which tests exist, what they measure, how to run the SC2 recorders | `docs/guides/test-catalog.md` | whole document |
| SC2 fixed-point arithmetic, proven constants, sin/cos LUT | `docs/sc2-physics-constants.md` | §20 Fixed-Point Arithmetic (20.12) |
| SC2's random generator: how it works, where the method comes from, how our table was worked out of our own games | `docs/sc2-random-generator.md` | whole document |

---

## Build & Test

```bash
mvn install -DskipTests -q              # install all modules
mvn test                                 # default suite (see docs/guides/test-catalog.md)
mvn verify -DskipITs=false               # plus the *IT classes, which are skipped otherwise; they can make paid Claude calls (#921): ask first
```

**GitHub Packages:** `server-id: github` at `https://maven.pkg.github.com/casehubio/*`

**Use `mvn` not `./mvnw`** — wrapper not configured.

**Versions:** Quarkus `3.39.3`, casehub `0.4-SNAPSHOT`. Bump together across all repos.

---

## Application Layer Rule

This is an application, not a framework. QuarkMind is a StarCraft II AI coaching
and strategy analysis platform. Domain-specific strategy classification, emulation,
and CBR belong here. Foundation primitives stay in the foundation.


---

## Critical Gotchas

These cause silent failures — read before making changes in the relevant area.

- **HARD GATE: an SC2 recording with a live enemy is NO evidence — MANDATORY.** Not at any loop, not "only as a hint", not when nothing else is recorded. An enemy changes our workers' ways: two launches went opposite ways from one place, and 56 walks were hunted as faults that exist only in such recordings (#916, 2026-12-28). Before using a recording, open the file and check `"opponentRemoved": true`; a missing field counts as a live enemy, whatever the file name, the loop number or an older document says. Never derive, score, confirm or reject a rule on such a recording, and never count its walks. All old files with a live enemy lie in `profiler/live-enemy/` and `calibration/live-enemy/`; no script or test reads them, and none may. Is a question covered by such recordings only: it is undecided; stop and ask for a new recording (Maven profile `sc2` removes the enemy, every recorder but `PatchToPatchWalkProfilerTest` refuses to write a file in which one lives on, see `docs/guides/test-catalog.md`; and `profiler/check-recordings.py` checks all files). A number or a failed idea in the documents that was counted with them is to be counted again before anything is built on it. Do not delete the old files. **Repeat this gate in every prompt: work notes, handoffs, and the prompt of every subagent, which does not see this file.** Protocol: `docs/protocols/sc2-recordings-reveal-map-before-killing-opponent.md`.
- **Look for the universal rule first — MANDATORY.** SC2 is simple: one rule usually explains many differences, and universal rules make the next pattern visible. Before adding any rule, ask whether an existing one already covers the case, and whether one rule can replace several. Different rules for two directions, bases, sides or footprints, or a limit that one walk needs, are a sign that an effect is described and not the mechanism: do not add them; leave the walk open and say so. Differences that look like noise (1 fp, one loop) are a pattern not yet sorted: sort them by edge, side, base and direction before explaining them, and check that our own reading of the recording is right. Work in small chunks: a few walks with one fault, solved alone, then checked against all recorded walks. Keep a rule only if it is simpler or explains more, and report every exact walk it loses. After each chunk, look for rules that can now be merged. Example (#916, 2026-12-26): one way of rounding replaced two and made 122 walks exact; the push that keeps a worker off a footprint also places the corner points.
- **SC2Fixed for ALL movement/position math — MANDATORY.** SC2 uses 20.12 fixed-point (1 sign, 19 integer, 12 fractional bits). Every position, velocity, radius, and angle in the emulator must use `SC2Fixed` arithmetic. Use `SC2Fixed.fromString()` for constants (never `fromDouble` — IEEE 754 introduces off-by-one). Use `SC2Fixed.mul`/`div` (truncation toward zero via `/`, not `>>`). Use `SC2Math.sqrt` (integer binary, no FPU). Use `SC2SinLUT` for sin/cos (91 exact values extracted from SC2, linear interpolation for sub-degree). Never use sin, cos or atan2 for a step: SC2 normalises the vector (`VelocityBlend.normalise`). Exact sizes: PATCH_HW/HH_FP=4096/2048, NEXUS_HW/HH_FP=10240, ARRIVAL_OUTLINE_RADIUS_FP=1536, WORKER_DEPOSIT_RADIUS_FP=1536, NEXUS_CHAMFER_FP=6144. Sizes and phase lengths are in `application.properties` under `starcraft.physics.*`; speed and acceleration of a worker (720 and 40 fp per loop) are in `VelocityBlend`. Which properties do nothing: physics doc §19.
- **Walks to minerals follow §0 of the physics doc, nothing else.** The target is the CENTRE of the patch or nexus; the walk ends on the first loop inside the footprint grown by 0.375 tiles with round corners (`setOutline`). There is no dock point, no snap and no circular ability range (`PATCH_GATHER_RADIUS_FP` and `HARVEST_RANGE_FP` belong to that older model and do nothing). The step is `VelocityBlend` (40 fp per loop faster or slower, at most 720). `RecordedWalkReplayTest` compares every recorded loop: a change may never add a line to `profiler/walk-differences-noenemy.txt`; only a new recording may. Round corners workers go by one path finder, SC2's own (#916, `docs/sc2-path-finder.md`). It stands twice: `PathFinder.java` in the game and `profiler/path-finder.py`, where ideas are tried first. Change both in one commit; `PathFinderTest` compares them on every recorded loop. Add no rule for a single walk, not even to close an open one. A replay test lets the game set the worker off (`WorkerSimulation.setOff`) and holds no copy of where a walk leads or ends: with a copy a patch out of place in the game turned nothing red (#914). **After every change of `path-finder.py` run `python3 quarkmind-sc2/src/test/resources/profiler/compare-walks.py --check`**: it holds the exact walks and every finding about SC2's path finder (`path-finder-facts.py`); `PathFinderScriptTest` runs it in the Maven build. What it holds is settled: do not work it out again. **A new finding becomes a check there in the same commit, a failed idea becomes code in `path-finder-ideas.py` (`compare-walks.py --ideas` runs them all; the gate fails without it), and every wrong walk has a named fault.** What SC2 decides at a taken dock is held the same way by `profiler/decision-facts.py` (`RecordingScriptsTest`). How far we are: `compare-walks.py --progress`; no document gives a score of its own.
- **Check every walk change in all set-ups.** Workers walk by `SimulatedWorker.moveOneLoop` everywhere; `PhysicsEngine` moves army units only, and mining at the own base never uses the NavMesh (#897). Most walk tests run `WorkerSimulation` alone, so run `OneWorkerEverySetUpTest` and `GameStartTest` too: they add map terrain, the physics engine and both. See physics doc §0 "In which set-ups the walk is exact".
- **Emulation engine is compute-intensive.** `EmulatedSC2Server` runs full game simulation. Tests must set appropriate timeouts.
- **Plugin seams are open CDI interfaces** (`StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask` in `io.quarkmind.agent.plugin`): a new plugin is a new bean, nothing else changes. Sealed is `Intent` (`io.quarkmind.sc2.intent`): a new intent goes into its `permits` list and into every switch over it.
- **Read `docs/sc2-physics-constants.md` §0 before any EmulatedGame physics or economy-accuracy work.** It holds the permanent rules (no approximations, no compensation constants, SC2 profiler data before geometry changes) and four hard gates: SC2's data before geometry changes, no exact loop lost, no regression at any saturation level, path before timing. Many issues are already root-caused there.
- **Check the external sources before working out how SC2 does something.** The full table, with what each one gave us and what nobody has looked at yet, is in physics doc §0 "External sources". SC2: https://sc2math.wordpress.com, https://github.com/sc2-arcade-watcher/sc2-file-format-docs, https://walnut356.github.io/posts/simulating-starcraft-p1/, https://github.com/liyihai-official/cis5603, https://github.com/SC2Mapster/SC2GameData, https://mapster.talv.space/galaxy/reference, https://s2editor-guides.readthedocs.io, https://github.com/Blizzard/s2client-proto. Path finding: https://gdcvault.com/play/1014514 (Blizzard's talk), https://gamedev.stackexchange.com/questions/191954, https://www.jdxdev.com/blog/author/jdtec/, Demyen's thesis. Brood War, ideas only: https://github.com/OpenBW/openbw, https://marianogappa.github.io/inside-brood-war/. Add every new source to that table. The recordings decide, not the source.
- **Never re-derive established findings.** If the physics doc or a commit message documents a value as "measured" or "verified," accept it as the starting point. A measured value can be challenged, but only with evidence of superior or more correct physics — never with magic numbers or tuning. Multiple sessions re-investigated the dock arrival check, the 24+22+8 constants, the sort order — all already proven. Re-derivation wastes time and sometimes reaches wrong conclusions with less context than the original investigation.
- **Never trust data labels — always count.** Before using any SC2 recording: count unique worker tags, check the loop range, verify the count matches the filename. `sustained-order-16w` has 23 workers, not 16 — the "12% switch rate at 2.0 w/p" was actually 2.875 w/p. Print raw data rows (loop, tag, patch, state) before constructing any theory. If a theory requires "variance" or "jitter," that's a red flag — SC2 physics is usually simple and deterministic. A script that reads recordings counts what it leaves out, with a reason for each: `docs/protocols/count-what-is-left-out.md`.
- **Never infer a worker's mineral patch from positions.** Record SC2 order targets with `HarvestGatherOrderTraceProfilerTest` / `SustainedMiningOrderTraceProfilerTest`. See physics doc §0 "Auto-mining contention".
- **`-Pdiagnostic` runs only `@Tag("diagnostic")` tests.** An untagged test named in `-Dtest` under that profile is silently skipped and the build is green. Run untagged tests in a separate invocation without the profile.
- **SC2's start base varies between launches, and the two TorchesAIE bases are not behavioural mirror images.** Check `thPosition` in each recording and compare runs from the same base only. `HarvestInterruptProfilerTest` records a single probe pulled off mid-harvest.
- **Every SC2 recording needs a known random seed:** `-Dstarcraft.sc2.random-seed=N`; a recorder does not start without. The same seed gives the same game, loop by loop; one scenario may have many seeds. Seeds of the recordings made before 2026-12-29: `docs/sc2-recording-seeds.tsv`. Protocol: `docs/protocols/sc2-recordings-need-a-known-seed.md`.
- **SC2 remembers earlier trials inside one launch.** A patch mined up to 93 loops ago ranks behind one that was not; how much longer it is remembered is not known (#854). That a probe pulled off with a MOVE order changes later decisions was seen with a live enemy only, so it is undecided. Use one trial per launch for stay-or-leave recordings (`-Dtrace.trials=1`).
- **Real SC2 on macOS needs the sideloaded Base96883 engine** at `~/.quarkmind/sc2-96883/`. Run recorders with `-Psc2`; rebuild steps are in physics doc §0 Recording SC2 Baselines.

---

## IntelliJ MCP Tools

Two servers available: `mcp__intellij__*` and `mcp__intellij-index__*`. Prefer IntelliJ over Bash for all code navigation. Check availability at session start.


---

## Writing Style Guide

Blog and diary entries: load `~/claude-workspace/writing-styles/blog-technical.md` before drafting.
