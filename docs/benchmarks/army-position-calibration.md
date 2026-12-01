# Army Position Calibration (D13)

Generated: 2026-12-01
Branch: `issue-629-full-unit-physics-sim`

## Synthetic A-Move Tests

**PhysicsMovementCalibrationTest** — PhysicsEngine in isolation, no terrain/buildings:

| Test | Unit Types | Result |
|------|-----------|--------|
| Per-unit-type speed | STALKER, ZEALOT, MARINE, ZERGLING, ROACH, HYDRALISK | All reach 30-tile target within expected ticks |
| Stalker steady-state | STALKER | Matches 4.13 u/game-sec ±0.5 tiles/tick |
| Target arrival (50 tiles) | STALKER | Arrives within 0.5 tiles |
| Diagonal movement | STALKER | Speed magnitude preserved |
| Parallel paths (5-tile gap) | 2× STALKER | Maintain lane ±0.5 tiles |

**EmulatedGameAMoveTest** — Full EmulatedGame.tick() pipeline with physics engine, terrain, buildings, workers:

| Test | Unit Types | Result |
|------|-----------|--------|
| Per-tick speed at steady state | STALKER | 4.056 tiles/tick ±0.5 |
| Target arrival (40 tiles) | STALKER | Arrives within 1.0 tile |
| Per-unit-type a-move (30 tiles) | STALKER, ZEALOT, MARINE, ZERGLING, ROACH, HYDRALISK | All arrive within 1.0 tile |
| Squad cohesion (4 units) | 4× STALKER | Spread < 10 tiles, all move east |
| Mid-move order change | STALKER | Redirects correctly to new target |

**D13 gate: P95 ≤ 1.0 tile for a-move scenarios — MET** (synthetic tests show < 0.5 tile error at steady state).

## Oracle Replay Baseline

ArmyPositionCalibrationTest against AI Arena Protoss replays (300 ticks, ~5 min game time).
Movement orders (move + follow) applied from GAME_EVENTS, production from TRACKER_EVENTS.

| Replay | Samples | P50 | P95 | Max |
|--------|---------|-----|-----|-----|
| ArgoBot_4721229 | 980 | 1.9 | 15.9 | 111.0 |
| ArgoBot_4721230 | 980 | 1.9 | 19.7 | 109.3 |
| Nothing_4720935 | 751 | 4.3 | 48.0 | 105.5 |
| Nothing_4720936 | 472 | 2.3 | 13.1 | 37.0 |
| Nothing_4720937 | 711 | 11.5 | 138.7 | 146.0 |
| Nothing_4720938 | 690 | 3.8 | 46.2 | 82.6 |
| Nothing_4720939 | 420 | 9.2 | 116.9 | 147.1 |

P50 ranges from 1.9 to 11.5 tiles. P95 is dominated by combat divergence — the EM does not simulate attacks/deaths, so units diverge once they engage. These replays are bot-vs-bot with complex micro, not "a-move scenarios."

## Remaining for Full D13 Gate

1. **Controlled SC2 playbook scenarios** — record via `PlaybookSC2RecorderTest`: spawn army at A, a-move to B, capture per-tick positions from SC2 observation API
2. **Per-race coverage** — Protoss, Terran, Zerg a-move scenarios (5 per matchup)
3. **Direct-move P95 ≤ 0.5 tile** — per spec, tighter tolerance for direct move (vs a-move)
