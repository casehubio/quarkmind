# QuarkMind Blog Index

| Entry | Date | Summary |
|-------|------|---------|
| [2026-06-07-mdp01-layer3-qhorus-intel.md](2026-06-07-mdp01-layer3-qhorus-intel.md) | 2026-06-07 | Layer 3 qhorus integration — four CDI/API surprises discovered during typed inter-plugin messaging implementation |
| [2026-11-03-mdp01-every-mineral-patch-is-not-the-same.md](2026-11-03-mdp01-every-mineral-patch-is-not-the-same.md) | 2026-11-03 | Why uniform mineral patches are wrong and how map-specific calibration improves economy simulation accuracy |
| [2026-11-05-mdp01-measuring-the-right-thing-at-the-wrong-time.md](2026-11-05-mdp01-measuring-the-right-thing-at-the-wrong-time.md) | 2026-11-05 | 62% spending error traced to timing mismatch — SC2 Current counts completed items, we recorded at start |
| [2026-11-05-mdp02-the-floor-you-cant-fix.md](2026-11-05-mdp02-the-floor-you-cant-fix.md) | 2026-11-05 | Why SC2 technology spending MAPE has a 24% structural floor from eventual consistency in PlayerStatsEvent counters |
| [2026-11-09-mdp03-what-the-real-game-taught-back.md](2026-11-09-mdp03-what-the-real-game-taught-back.md) | 2026-11-09 | Calibration baselines found two production bugs (snapshot timing, false Reactor detection). Gas adapter fixed. 0.3% mineral accuracy at 12 workers, 8% gas. What accuracy means for training. |
| [2026-11-10-mdp01-the-quantum-that-blocked-zero.md](2026-11-10-mdp01-the-quantum-that-blocked-zero.md) | 2026-11-10 | Why deterministic simulations quantise delivery counts, and how per-entity parameter heterogeneity breaks the quantum to reach exact SC2 accuracy |
| [2026-11-15-mdp01-where-the-gas-workers-walk.md](2026-11-15-mdp01-where-the-gas-workers-walk.md) | 2026-11-15 | Gas workers walked to building centers; SC2 API measurement, per-loop profiling, and the remaining gap is data coverage not physics |
| [2026-11-16-mdp01-sixty-six-was-doing-two-jobs.md](2026-11-16-mdp01-sixty-six-was-doing-two-jobs.md) | 2026-11-16 | GAS_HARVEST_DURATION_LOOPS=66 absorbed walk compensation and real harvest into one constant; decomposing to 32+11.5 drops gas rate MAPE from 29.9% to 15.3%; SC2 rate quantisation at 28 minerals/min discovered |
| [2026-11-27-mdp02-where-does-the-gas-worker-go.md](2026-11-27-mdp02-where-does-the-gas-worker-go.md) | 2026-11-27 | Gas walk model investigation: rectangular footprint fix, outside-approach architecture, and the shape mismatch that remains |
| [2026-11-29-mdp02-the-collision-that-cant-happen.md](2026-11-29-mdp02-the-collision-that-cant-happen.md) | 2026-11-29 | Surveyed 51 maps for gas worker walk collision feasibility — geometry makes it impossible on every ladder map |
| [2026-11-30-mdp01-splitting-the-monolith.md](2026-11-30-mdp01-splitting-the-monolith.md) | 2026-11-30 | Split SC2Data monolith into PhysicsConfig (calibrated simulation) and BalanceData (Blizzard values with per-patch JSON overlays) |
| [2026-11-30-MP01-the-gap-is-not-where-we-thought.md](2026-11-30-MP01-the-gap-is-not-where-we-thought.md) | 2026-11-30 | Tournament accuracy baseline: physics is sound (~100% tracker-driven), gap is CmdEvent input coverage (~50-70% at 5-min) |
| [2026-11-30-mdp02-one-physics-loop.md](2026-11-30-mdp02-one-physics-loop.md) | 2026-11-30 | PhysicsEngine Phase 1 — unified per-loop kinematic movement for army units with spatial collision grid |
| [2026-12-01-mdp01-the-speed-is-right.md](2026-12-01-mdp01-the-speed-is-right.md) | 2026-12-01 | D13 calibration: physics speed matches SC2, pathfinding route diverges — P50=1.0 post-arrival |
| [2026-12-02-mdp01-the-gap-that-wasnt.md](2026-12-02-mdp01-the-gap-that-wasnt.md) | 2026-12-02 | P95 gap was spawn offset not path quality — aligned spawn shows 0.869 arrival accuracy |
| [2026-12-03-mdp01-the-authority-problem.md](2026-12-03-mdp01-the-authority-problem.md) | 2026-12-03 | NavMesh polygon inset reveals that tile-truncated wall collision is the real approximation needing replacement |
| [2026-12-03-mdp02-the-wrong-question.md](2026-12-03-mdp02-the-wrong-question.md) | 2026-12-03 | NavMesh pathfinder has negligible economy impact (<0.3%), but the 11% EM economy error means training data produces build timings that don't transfer to real SC2 |
| [2026-12-04-mdp01-seven-meshes.md](2026-12-04-mdp01-seven-meshes.md) | 2026-12-04 | Per-radius clearance meshes, spatial index for locate(), dynamic rebuild on building placement |
