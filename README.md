# StarCraft II Quarkus Agent

[![Build](https://github.com/casehubio/quarkmind/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/casehubio/quarkmind/actions/workflows/ci.yml) [![Open PRs](https://img.shields.io/github/issues-pr/casehubio/quarkmind)](https://github.com/casehubio/quarkmind/pulls)

> **Legal:** This is an independent fan research project. StarCraft II® is a trademark of Blizzard Entertainment, Inc. See [LEGAL.md](LEGAL.md) for full notices.

A Quarkus application that plays StarCraft II (Protoss) as a **plugin platform**.

The agent provides scaffolding, SC2 connection, and a [CaseHub](https://github.com/casehubio) blackboard control loop. Intelligence is provided by swappable plugins behind CDI seams — swap a plugin by dropping in a new `@ApplicationScoped` bean, no wiring changes needed.

Primary purpose is R&D: a living testbed for [Drools](https://www.drools.org/), Quarkus Flow, and CaseHub (a Blackboard/CMMN framework).

---

## Quick Start

### Prerequisites

- Java 21+, Maven 3.9+
- The CaseHub artifacts (`io.casehub`, `0.4-SNAPSHOT`). Maven takes them from GitHub Packages, which needs a GitHub token for the server `github` in `~/.m2/settings.xml`. Without one, run `mvn install -DskipTests` in each [casehubio](https://github.com/casehubio) repo that is needed

### Run (no SC2 needed — mock mode)

```bash
mvn install -DskipTests             # once
mvn quarkus:dev -pl quarkmind-sc2
# Game loop starts automatically — no manual POST needed
```

### Run against a real replay (no SC2 needed)

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=replay
# Defaults to replays/aiarena_protoss/Nothing_4720936.SC2Replay
# Override: add -Dstarcraft.replay.file=replays/aiarena_protoss/ArgoBot_4721229.SC2Replay
```

The agent auto-starts and ticks every 500ms through the replay. Query it while it runs — see [Observe the Agent](#observe-the-agent) below.

### Run against real StarCraft II

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=sc2
```

---

## Observe the Agent

While running, query the agent state via the QA REST API (available in all non-prod profiles). The port is 8080, except 8091 for `replay` and 8092 for `sc2`:

```bash
# Current game state — minerals, supply, units, buildings
curl http://localhost:8080/sc2/casefile

# The last 100 intents sent to the game
curl http://localhost:8080/sc2/intents/dispatched

# Pending intents in the queue
curl http://localhost:8080/sc2/intents/pending

# Frame counter and connection status
curl http://localhost:8080/sc2/frame

# Trigger a named test scenario (mock and sc2 mode)
curl -X POST http://localhost:8080/sc2/debug/scenario/spawn-enemy-attack
curl -X POST http://localhost:8080/sc2/debug/scenario/set-resources-500
curl -X POST http://localhost:8080/sc2/debug/scenario/supply-almost-capped
```

---

## How Plugins Work

Each concern is a CDI interface extending QuarkMind's `TaskDefinition`:

| Seam | Interface | Current implementation |
|---|---|---|
| Economics | `EconomicsTask` | `FlowEconomicsTask` — Quarkus Flow (currently broken, #865) |
| Strategy | `StrategyTask` | `DroolsStrategyTask` — Drools Rule Units, posture-driven strategy assessment |
| Tactics | `TacticsTask` | `DroolsTacticsTask` — Drools + custom GOAP planner |
| Scouting | `ScoutingTask` | `DroolsScoutingTask` — Drools CEP + Java-managed buffers, enemy strategy classifier |

To replace a plugin, implement the interface and annotate it — the platform picks it up automatically:

```java
@ApplicationScoped
@CaseType("starcraft-game")
public class MyStrategyTask implements StrategyTask {
    @Override public String getId() { return "strategy.mine"; }
    // read from CaseFile, write intents to IntentQueue
}
```

See **[docs/plugin-guide.md](docs/plugin-guide.md)** for the full plugin developer guide.

---

## Build and Test

```bash
mvn compile     # build
mvn test        # default suite; reports, benchmarks, SC2 recorders: docs/guides/test-catalog.md
```

---

## Running Modes

| Mode | Command | SC2 needed | Notes |
|---|---|---|---|
| Mock | `mvn quarkus:dev -pl quarkmind-sc2` | No | Hand-crafted simulation |
| Emulated | add `-Dquarkus.profile=emulated` | No | Physics simulation and 3D visualizer |
| Emulated SC2 server | add `-Dquarkus.profile=emulated-sc2` | No | The same simulation behind the real SC2 protocol |
| Replay | add `-Dquarkus.profile=replay` | No | Real replay data; intents recorded, not applied |
| Real SC2 | add `-Dquarkus.profile=sc2` | Yes | Full closed loop via `QuarkusSC2Transport` |

All modes start the game by themselves.

---

## Documentation

| Document | Purpose |
|---|---|
| [docs/DESIGN.md](docs/DESIGN.md) | Architecture, domain model, component structure |
| [docs/plugin-guide.md](docs/plugin-guide.md) | Writing and deploying plugins |
| [docs/running.md](docs/running.md) | All run modes, REST API reference, scenarios |
| [docs/roadmap-sc2-engine.md](docs/roadmap-sc2-engine.md) | Engine roadmap (replay, network bridge, emulation) |
| [quarkmind-sc2/replays/replay-index.md](quarkmind-sc2/replays/replay-index.md) | Available replay datasets |
| [docs/guides/consumer-guide.md](docs/guides/consumer-guide.md), [contributor-guide.md](docs/guides/contributor-guide.md) | Using QuarkMind; working on it |
| [docs/sc2-physics-constants.md](docs/sc2-physics-constants.md) | How SC2 movement and mining work, emulator rules, current accuracy |
| [docs/calibration-catalogue.md](docs/calibration-catalogue.md) | What is calibrated, against which data |
| [docs/guides/test-catalog.md](docs/guides/test-catalog.md) | Tests and SC2 recorders |
| [MODULES.md](MODULES.md), [NATIVE.md](NATIVE.md) | Modules; native-image status |
