# SC2 Engine Architecture — Roadmap

**Created:** 2026-04-06  
**Updated:** 2026-12-13  
**Status:** Living document — update as phases complete. Calibration status and numbers: `docs/sc2-physics-constants.md`

---

## Vision

The platform evolves from "one hard-wired SC2 connection" to a **pluggable engine
system** where the same agent and plugin stack can run against any backend:
a hand-crafted simulation, a real replay, a Quarkus-native emulator, a local SC2
process, or a remote SC2 process over a network bridge. Swapping engines requires
no changes to plugins or the agent orchestrator.

---

## Architecture Invariant

**The agent orchestrator and all plugins are engine-agnostic.** They read
`GameState` and emit `Intent` objects. The engine is the only thing that knows
how to produce one and consume the other. Changing engines is a one-bean swap.

---

## Phase 0 + 1 — Bootstrap ✅ Complete

Established the three-seam model (`SC2Client` / `GameObserver` / `CommandDispatcher`)
and two working engine stacks: `MockEngine` → `SimulatedGame` and `RealSC2Engine`
→ ocraft-s2client (ocraft transport replaced by `QuarkusSC2Transport` in #185).

---

## Phase 2 — Engine Abstraction ✅ Complete

Introduced `SC2Engine` as a single CDI interface encapsulating all three concerns
(`connect`, `observe`, `dispatch`, `tick`). Profile selection now controls one
bean instead of three. All tests pass unchanged.

---

## Phase 3 — ReplayEngine ✅ Complete

`ReplayEngine` wires `ReplaySimulatedGame` into the engine system. The full agent
loop fires against real `.SC2Replay` data; `dispatch()` records what the agent
*would have done* without applying intents back. The `%replay` Quarkus profile
selects it. Replay terrain extracted from `.SC2Map` MPQ files; playback
pause/seek/speed controls exposed via `/qa/replay/*`.

**Current limitation:** observe-only. Intents are logged but not applied — no
closed-loop play against replay data yet (see Phase 6).

---

## Phase 4 — Network Bridge / HttpSC2Engine (future)

Decouple the SC2 machine from the orchestrator machine over HTTP/gRPC. Deferred
until the local emulation path is accurate enough to reduce SC2 dependency.

---

## Phase 5 — EmulatedEngine ✅ Substantially complete

`EmulatedEngine` / `EmulatedGame` provides closed-loop play without SC2. The
`%emulated` profile selects it; a Three.js visualizer renders live state over
WebSocket.

**Implemented so far (E1–E6):**

| Stage | What | Status |
|---|---|---|
| E1 | Unit movement, mineral harvest, build times, core infrastructure | ✅ |
| E2 | Vector movement, scripted enemy wave, full intent handling, `EmulatedConfig` | ✅ |
| E3 | Shields, two-pass simultaneous combat, unit death | ✅ |
| E4 | Symmetric `PlayerState`×2, `EnemyBehavior`, 9 strategies + `ReactiveStrategy`, `TechTree` | ✅ |
| E5 | A* pathfinding, terrain-aware edge costs, sub-tile LOS path smoothing | ✅ |
| E6 | Building collision — circular footprint radii, entry-only semantics | ✅ |

**Since then:** minerals and gas come from simulated worker trips (`WorkerSimulation`),
movement uses a NavMesh (#805), footprints are rectangular (#733), and
`EmulatedSC2Server` serves the same game over the SC2 protocol.

Workers mine with the physics engine on too, which is how the `%emulated` and
`%emulated-sc2` profiles run, and walk by the same rules as without it (#859, #897).

**Open:** army units do not follow SC2's exact walking rules yet (#913).

---

## Phase 6 — Replay-Accurate Forward Simulation (in progress)

**Goal:** feed real player commands from a replay into `EmulatedGame`, compare
resulting state to `ReplaySimulatedGame` (the ground truth), and assert within
defined tolerances. This validates the engine incrementally and enables
replay-driven plugin evaluation.

**Design decision:** Approach 1 — incremental, economic first:

| Layer | Validation | Tolerance |
|---|---|---|
| Economic (build, train, resources) | Deterministic — exact match | Exact |
| Movement | Near-deterministic | Within 0.5 tiles per unit |
| Combat | Approximately deterministic (control RNG) | Within 10% HP |

**What already exists:**
- `ReplaySimulatedGame` — ground truth, plays back real state tick-by-tick
- `GameEventStream` — extracts move/attack `CmdEvent`s from replay MPQ
- `UnitOrderTracker` — applies movement orders to unit positions using real SC2 speeds
- `ReplayEngine` — wires the above as an `SC2Engine`
- `AbilityMapping`, `ReplayCommandExtractor`, `TrackerIntentExtractor` — build,
  train, research and morph commands from the replay's command and tracker events
- `ReplayValidationHarness` — runs `ReplaySimulatedGame` and `EmulatedGame` side
  by side and records the difference at each tick
- Playbooks (`sc2/playbook/`) — the same build order in real SC2 and in
  `EmulatedGame`, compared checkpoint by checkpoint

**What's missing:**
- Matching SC2 worker behaviour, the main source of economy error (#896, `docs/sc2-worker-ladder.md`)
- Replays the baseline cannot run: 37 of 236 player runs, the NavMesh triangulation throws
- Plugin evaluation layer (B): compare agent intents against human player decisions

---

## Engine Selection Summary

| Engine | Closed loop | Real data | SC2 needed | Status |
|---|---|---|---|---|
| `MockEngine` | ✅ | ❌ hand-crafted | ❌ | ✅ Done |
| `ReplayEngine` | ❌ observe only | ✅ | ❌ | ✅ Done |
| `RealSC2Engine` | ✅ | ✅ | ✅ | ✅ Done |
| `EmulatedEngine` | ✅ | ❌ simulated | ❌ | 🔄 E1–E6 done; worker economy not equal to SC2 yet (#896) |
| `HttpSC2Engine` | ✅ | ✅ | remote | ⏳ Future |
| Replay-accurate fwd sim | ✅ | ✅ | ❌ | 🔄 Phase 6 in progress |

---

## Open Questions

- `SC2Engine.tick()` ownership — who owns the tick loop when real SC2 is
  connected? Scheduler-driven vs engine-driven. Open since Phase 0.
- `HttpSC2Engine` protocol: REST vs gRPC? Streaming game state suggests gRPC,
  but REST is sufficient at 500ms tick rates. Deferred.
- Phase 6 tolerance thresholds — what's "close enough" for movement and combat?
  Depends on the use case (plugin evaluation vs physics correctness).
