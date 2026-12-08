# HANDOFF — quarkmind

## Last Session

Continued 1-probe physics alignment. **Major finding: facing angle is cosmetic — decoupled from velocity for all standard ground units.** Recorded per-loop SC2 facing data with a new profiler test, analyzed the turn mechanism, and corrected the gap analysis from 2 loops to 5 loops.

**What we proved:**
1. SC2 Probe TurnRate = 999.84°/s (62.5°/loop) — matches standard infantry. A 180° turn takes 3 loops but happens CONCURRENTLY with acceleration. Probe moves in target direction from loop 1 regardless of facing.
2. Turn rate does NOT cause any mining cycle time difference — the path extension from facing rotation is 0.00% outbound, 0.58% return.
3. Fixed-point truncation during acceleration is ZERO — ACCEL × dt = 0.21875, exactly representable in 20.12. Only MAX_SPEED truncation exists (0.004u over 30 loops — negligible).
4. The ACTUAL gap is 5 loops (EM=100 vs SC2=105), not 2.

**Root causes of the 5-loop gap:**
1. **Dock/deposit geometry (4 loops):** EM's walk distance is 2.22u vs SC2's 2.29u per leg. SC2's worker-to-patch interaction distance = 0.853u (PATCH_HH + 0.353), EM uses 0.875u (PATCH_HH + 0.375). The EM's natural deceleration also stops 0.038u short of its target. Combined: EM starts 0.060u further from patch when walking back.
2. **AT_BASE pause (1 loop):** SC2 spends 1 loop at base between arrival and first walk step. EM processes deposit and walk in same loop.

**SC2 game data extracted** from SC2Mapster/SC2GameData repo:
- Probe: Speed=2.8125, Acceleration=2.5, TurnRate=999.8437, Radius=0.375, SeparationRadius=0.375, InnerRadius=0.375
- Nexus: Footprint5x5Contour — 8-point **octagonal** collision hull (not rectangular), Radius=2.0
- MineralPatch: FootprintMineralsRounded — 2×1 collision rectangle, same as EM's PATCH_HW/HH
- All facing/movement archetypes: Group A (decoupled, ground) vs Group B (coupled, air/vehicles)
- UnitData.xml and MoverData.xml are the authoritative sources — extracted at github.com/SC2Mapster/SC2GameData

**Docs updated:** §20 (corrected EM gaps note), §21 (corrected cycle from 103→100, gap from 2→5, identified geometry as root cause), §22 (new section: facing decoupled from velocity, turn rate data, Group A/B classification).

## Immediate Next Step

1. **Fix dock distance.** SC2's worker-to-patch interaction uses ~0.353u offset from footprint edge, not 0.375u (pathing radius). But all three radii (Radius, SeparationRadius, InnerRadius) in UnitData.xml are 0.375. The 0.022u difference needs investigation — could be:
   - Fixed-point truncation of the Minkowski boundary computation
   - A different interaction radius for resource gathering (not documented in UnitData.xml)
   - Deceleration overshooting the boundary slightly (SC2's discrete stopping lands closer)
   Run a targeted SC2 test: 1 probe, debug-kill others, record exact dock position on the nearest patch with higher precision. Compare deceleration profiles.

2. **Fix AT_BASE pause.** Add `DEPOSIT_DURATION_LOOPS = 1` so the EM spends 1 loop at base between arrival and walk initiation. Currently 0 (instant deposit+walk).

3. **After closing the gap:** proceed to 2 probes on the same patch and verify contention physics.

## References

- `docs/sc2-physics-constants.md` §20–§22 — SC2 engine architecture, per-unit traces, facing analysis
- `profiler/mineral-1w-facing-run1.json` — 1-probe SC2 per-loop data with facing (1100 observations)
- `profiler/mineral-8w-run1.json` — 8-probe SC2 per-loop data (no facing)
- `/tmp/side_by_side.py` — side-by-side SC2 vs EM trace comparison script
- `github.com/SC2Mapster/SC2GameData` — extracted SC2 UnitData.xml, MoverData.xml, FootprintData.xml
- `.notes/JOURNAL.md` — session journal
