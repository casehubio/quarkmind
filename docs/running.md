# Running the Agent

This document covers all run modes, configuration options, the QA REST API, and available test scenarios.

---

## Prerequisites

Maven takes the CaseHub artifacts (`io.casehub`, `0.4-SNAPSHOT`) from GitHub Packages, which needs a GitHub token for the server `github` in `~/.m2/settings.xml`. Without one, run `mvn install -DskipTests` in each casehubio repo that is needed.

Before running for the first time:

```bash
cd /path/to/quarkmind && mvn install -DskipTests
```

Run every command below from the repo root. `quarkus:dev` needs `-pl quarkmind-sc2`, because the root is a multi-module build.

---

## Run Modes

### Mock mode (default — no SC2 needed)

Drives the agent against a hand-crafted `SimulatedGame`. The game loop starts automatically on boot (`MockStartupBean`). The agent ticks every 500ms against `SimulatedGame`. Use [scenarios](#scenarios) to inject interesting situations.

```bash
mvn quarkus:dev -pl quarkmind-sc2
```

To stop:

```bash
curl -X POST http://localhost:8080/sc2/stop
```

### Replay mode (no SC2 needed)

Drives the agent against real `.SC2Replay` tracker events. The game auto-starts on boot. The agent observes, runs plugins, and records intents — but intents are **not** applied back to the replay (the replay is immutable).

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=replay
# HTTP port 8091
```

**Default replay:** `replays/aiarena_protoss/Nothing_4720936.SC2Replay` (8m21s PvZ, Protoss wins)

**Override:**

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=replay \
  -Dstarcraft.replay.file=replays/aiarena_protoss/ArgoBot_4721229.SC2Replay \
  -Dstarcraft.replay.player=1
```

`starcraft.replay.player` is the 1-indexed player ID to track as "our" player (default: 1).

Replay paths are relative to `quarkmind-sc2/`. See [replay-index.md](../quarkmind-sc2/replays/replay-index.md) for all available replays.

### Emulated mode (no SC2 needed)

Physics-based game simulation with a live Three.js visualizer. Units move, combat resolves with real damage tables, and the enemy AI runs full strategy selection and retreat logic — no real SC2 binary required.

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=emulated
# Opens visualizer at http://localhost:8080/visualizer.html
# Logs to /tmp/quarkmind-emulated.log (rotation configured — max 20M, 3 backups)
```

By default the enemy is Protoss and plays a strategy chosen at random for its race. Set `emulated.enemy.race`, `emulated.enemy.strategy` (for example `REACTIVE`) or `emulated.player.race` to change this, or use the live config panel in the visualizer UI. Race and strategy take effect at the next start of the game.

To stop cleanly (kill Java before deleting log files):

```bash
pkill -f 'quarkus:dev' && sleep 2 && rm -f /tmp/quarkmind-emulated.log*
```

### Emulated SC2 server mode (no SC2 needed)

The same simulation behind the real SC2 protocol: `EmulatedSC2Server` plays the part of the game process and the agent connects to it as it would to SC2.

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=emulated-sc2
```

### Coach mode

Not a separate engine. Add `-Dquarkmind.game.mode=coach` to any mode above or below: the strategy, tactics and economics plugins stay quiet and the coaching pipeline advises. The `%coach` profile only makes the learned detector data mandatory; it does not switch coach mode on.

### Real SC2 mode

Starts StarCraft II and connects to it with `QuarkusSC2Transport`. On macOS it needs the sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/`; the retail build no longer accepts API connections. How to build it: [sc2-physics-constants.md](sc2-physics-constants.md) §0, Recording SC2 Baselines.

```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=sc2
# HTTP port 8092
```

SC2 connection config in `application.properties`:

```properties
%sc2.starcraft.sc2.port=8168
%sc2.starcraft.sc2.map=TorchesAIE_v4
%sc2.starcraft.sc2.difficulty=VERY_EASY
```

The game auto-starts on boot. If the connection fails, retry with:

```bash
curl -X POST http://localhost:8092/sc2/start
```

---

## Configuration Reference

| Property | Default | Description |
|---|---|---|
| `starcraft.tick.interval` | `500ms` | How often the agent observes and decides |
| `starcraft.replay.file` | `replays/aiarena_protoss/Nothing_4720936.SC2Replay` in `%replay` | Path to `.SC2Replay` file |
| `starcraft.replay.player` | `1` | 1-indexed player to track as "our" player |
| `starcraft.sc2.port` | `8168` | SC2 API port |
| `starcraft.sc2.map` | `TorchesAIE_v4` | Map name for SC2 games |
| `starcraft.sc2.difficulty` | `VERY_EASY` | AI opponent difficulty |
| `quarkus.http.port` | `8080`; `8091` in `%replay`; `8092` in `%sc2` | HTTP and WebSocket port |
| `quarkmind.game.mode` | `ai` | `coach` switches to coach mode |
| `emulated.player.race` | `PROTOSS` | Our race in emulated mode |
| `emulated.enemy.race` | `PROTOSS` | Enemy race in emulated mode |
| `emulated.enemy.strategy` | empty | Name of the enemy strategy; empty means one chosen at random for its race |
| `starcraft.sc2.race` | `PROTOSS` | Our race in SC2 games |
| `starcraft.sc2.ai.race` | `RANDOM` | Race of SC2's AI opponent |
| `starcraft.sc2.random-seed` | – | Seed of the game: the same seed gives the same game. Every SC2 recording needs one |
| `starcraft.sc2.game-count` | `1` | Games played one after the other |
| `starcraft.sc2.executable-path` | – | SC2 engine to start, when not the one in `ExecuteInfo.txt` |
| `quarkmind.commentary.enabled` | `false`; `true` in `%replay` | LLM commentary |
| `quarkmind.tactics.kite.strategy` | `direct`; `terrain-aware` in `%emulated` and `%emulated-sc2` | How ranged units step back |

`application.properties` sets `starcraft.sc2.*` for the `%sc2` profile. Two entries there are read by nothing: `starcraft.sc2.host` (the connection always goes to `127.0.0.1`) and `starcraft.sc2.opponent-race` (use `starcraft.sc2.ai.race`).

---

## QA REST API

All endpoints are available in every profile except prod. The examples use port 8080; use 8091 for replay and 8092 for sc2.

### Game state

#### `GET /sc2/casefile`

Returns the current observed `GameState` as JSON.

```bash
curl http://localhost:8080/sc2/casefile
```

```json
{
  "minerals": 350,
  "vespene": 0,
  "supply": 23,
  "supplyUsed": 18,
  "myUnits": [
    { "tag": "r-226-1", "type": "PROBE", "position": {"x": 127.0, "y": 45.0}, "health": 45, "maxHealth": 45 }
  ],
  "myBuildings": [
    { "tag": "r-225-1", "type": "NEXUS", "position": {"x": 124.0, "y": 48.0}, "health": 1500, "maxHealth": 1500, "isComplete": true }
  ],
  "enemyUnits": [],
  "gameFrame": 42
}
```

#### `GET /sc2/frame`

Returns frame count, connection status, and pending intent count.

```bash
curl http://localhost:8080/sc2/frame
```

```json
{ "gameFrame": 42, "connected": true, "pendingIntents": 0 }
```

### Intents

#### `GET /sc2/intents/pending`

Returns intents queued this tick (not yet dispatched).

```bash
curl http://localhost:8080/sc2/intents/pending
```

#### `GET /sc2/intents/dispatched`

Returns the last 100 dispatched intents (rolling buffer).

```bash
curl http://localhost:8080/sc2/intents/dispatched
```

### Lifecycle

#### `POST /sc2/start`

Connects and starts the game. Every mode does this by itself on boot; use it after a stop or a failed connection.

```bash
curl -X POST http://localhost:8080/sc2/start
```

#### `POST /sc2/stop`

Disconnects and stops the game.

```bash
curl -X POST http://localhost:8080/sc2/stop
```

### Other endpoints

| Group | Endpoints |
|---|---|
| Replay | `GET /qa/replay/status`, `GET /qa/replay/snapshot`, `POST /qa/replay/{pause,resume,seek,reset,speed}`, `GET` and `POST /qa/replay/sync` |
| Emulated config | `GET` and `PUT /qa/emulated/config`, `PUT /qa/emulated/config/enemy-race`, `PUT /qa/emulated/config/enemy-strategy` |
| Map and units | `GET /qa/terrain`, `/qa/emulated/terrain`, `/qa/current-map`, `/qa/unit/{tag}`, `/qa/building/{tag}`, `/qa/sprites/{name}` |
| Scouting | `POST /qa/scouting/subscriptions/reload`, `POST /qa/scouting/thresholds/reload` |
| CBR | `GET /qa/cbr/learning-curve`, `/qa/cbr/strategy-evolution`, `/qa/cbr/case-stats` |
| Showcase | `POST /sc2/showcase` (not in prod or sc2) |
| WebSockets | `/ws/gamestate`, `/ws/workbench` |

---

## Scenarios

Named scenarios inject a specific game situation. They work in mock mode and in sc2 mode. In emulated and replay mode the call is accepted but changes nothing in the running game. In mock mode they mutate `SimulatedGame` directly; in sc2 mode they use the SC2 Debug API.

#### `POST /sc2/debug/scenario/{name}`

```bash
# Spawn enemy Zealots and a Stalker near your base
curl -X POST http://localhost:8080/sc2/debug/scenario/spawn-enemy-attack

# Set minerals to 500
curl -X POST http://localhost:8080/sc2/debug/scenario/set-resources-500

# Push supply close to the cap
curl -X POST http://localhost:8080/sc2/debug/scenario/supply-almost-capped

# Spawn an enemy Probe at the expansion location
curl -X POST http://localhost:8080/sc2/debug/scenario/enemy-expands
```

Returns `204 No Content` on success, `400 Bad Request` for unknown scenario names.

Available scenarios:

| Name | Effect |
|---|---|
| `spawn-enemy-attack` | 2× Zealot + 1× Stalker spawned near player base |
| `set-resources-500` | Mock: minerals set to 500, vespene to 200. SC2: both set to the maximum, because the Debug API takes no exact value |
| `supply-almost-capped` | Mock: used supply set to one below the cap. SC2: 8 Probes spawned |
| `enemy-expands` | Enemy Probe spawned at expansion position |

---

## Testing

```bash
# Default suite
mvn test

# Single test class
mvn test -pl quarkmind-sc2 -Dtest=BasicEconomicsTaskTest -q

# One integration test (boots Quarkus — slower)
mvn test -pl quarkmind-sc2 -Dtest=FullMockPipelineIT

# All integration tests; without this flag every *IT class is skipped
mvn verify -DskipITs=false
```

Reports, benchmarks, diagnostics and the real-SC2 recorders have their own Maven profiles: [guides/test-catalog.md](guides/test-catalog.md).

Tests run against the `%test` profile — same as mock but with the scheduler disabled. Integration tests call `orchestrator.gameTick()` directly.

---

## Profiles Summary

| Profile | Command flag | Auto-start | Intents applied | QA endpoints |
|---|---|---|---|---|
| `%mock` | *(default)* | Yes | Yes (SimulatedGame) | Yes |
| `%emulated` | `-Dquarkus.profile=emulated` | Yes | Yes (EmulatedGame + physics) | Yes |
| `%emulated-sc2` | `-Dquarkus.profile=emulated-sc2` | Yes | Yes (EmulatedGame over the SC2 protocol) | Yes |
| `%coach` | `-Dquarkus.profile=coach` | Yes | Yes (SimulatedGame); none with `quarkmind.game.mode=coach` | Yes |
| `%replay` | `-Dquarkus.profile=replay` | Yes | No (recorded only) | Yes |
| `%sc2` | `-Dquarkus.profile=sc2` | Yes | Yes (real SC2) | Yes |
| `%test` | *(auto in `mvn test`)* | No | Yes (SimulatedGame) | Yes |
| `%prod` | `-Dquarkus.profile=prod` | — | — | No |
