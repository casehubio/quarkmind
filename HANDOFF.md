# HANDOFF — quarkmind

## Last Session

Shifted from aggregate statistics tuning to **1-probe first principles**. Traced a single SC2 worker per-loop and compared side by side with the EM until every phase matched. This revealed and fixed 9 physics bugs — all found by looking at 1 probe, not by running multi-worker tests.

**Fixes this session:**
1. Reroute suppression at ≤2 workers/patch (#838/#839 created and closed)
2. Return target direction (dock point, not patch center)
3. Residual speed at deposit (0.219 u/s, not zero)
4. Post-move arrival check (speed was stuck at 1.75 during mining — moveOneLoop bug)
5. Minkowski base boundary (rectEdgePoint 2.875u, not circle 2.75u)
6. Natural deceleration stop (no position snap to Minkowski boundary)
7. Mining constants (approach+mine=45, post-pickup=8 — was 42+7, measured σ=0 across all 8 workers)
8. Rally spawn position (Minkowski rect, not circle)
9. ARRIVAL_THRESHOLD (0.07u speed-gated, not 0.17u always-on)

**1-probe result:** EM 103 loops vs SC2 105 loops per cycle. Speed profiles match within ±0.003 u/loop. Headings within 0.2°. Mining phase exact (53 loops). Remaining 2-loop gap: 1 from turn rate, 1 from 20.12 fixed-point arithmetic drift.

**Research captured in §20-§21 of `docs/sc2-physics-constants.md`:**
- SC2 uses 20.12 fixed-point (1/4096), not IEEE 754 double
- Dual-radius collision (pathing radius vs separation radius)
- Per-tick order of operations (path eval → boids → turn rate → integration)
- Worker-specific deceleration smoothing (outlier vs standard infantry)
- 4-stage verification gauntlet methodology
- Fixed-point prototype in SimulatedWorker (behind `useFixedPoint` flag)

## Immediate Next Step

1. **Fixed-point arithmetic**: Get SC2's exact truncation convention (floor vs truncate-toward-zero) and implement properly. The prototype shows the effect direction but needs the right convention. Extract exact UnitData.xml values via SC2 Editor or CASC extractors.
2. **Turn rate**: Model facing angle rotation at deposit→walk transition. Check Probe's TurnRate in SC2 data editor — the 1-loop AT_BASE pause is likely a ~180° turn.
3. After closing the 2-loop gap for 1 probe, proceed to 2 probes on the same patch and verify contention physics.

## References

- `docs/sc2-physics-constants.md` §20 — SC2 engine architecture (fixed-point, Minkowski, dual-radius, order of ops)
- `docs/sc2-physics-constants.md` §21 — per-unit trace comparison (Probe mining, full cycle decomposition)
- `docs/sc2-physics-constants.md` §15b — walk distance investigation state
- `profiler/mineral-8w-run1.json` — SC2 per-loop data (1.0 w/p, all 8 workers traced)
- `/tmp/side_by_side.py` — side-by-side SC2 vs EM trace comparison script

## References

- `docs/sc2-physics-constants.md` §15b — full investigation state, experiment results, calibration targets
- `profiler/mineral-{8,12,16,24,36}w-run1.json` — SC2 per-loop data at each saturation
- `profiler/em-traces-24w-torchesaie.json` — EM per-loop traces for comparison
- `profiler/{mineral,nexus}-obstacle-routing-run1.json` — obstacle routing experiments
- `profiler/contention-{2,3}w1p-run1.json` — contention experiments
- `.notes/JOURNAL.md` — session journal with current numbers
- `docs/blog/2026-12-07-mdp01-tracing-what-aggregates-hide.md` — diary entry
