# HANDOFF — quarkmind

## Last Session

Ran SC2 experiments (#835, #836, #837) and analysed the auto-mining mechanism from per-loop profiler data. Discovered SC2 uses per-trip patch selection with three reroute types: 70% at-patch arrival, 17% mid-walk, 13% from-base direct. Implemented `homePatch` + arrival-time reroute + timing-aware from-base check. Walk distance at 3.0 w/p went from -33.4% to +10.1%. Trace comparison methodology revealed that matching aggregate statistics (rate, mean) can hide geometric routing differences (V-shape vs direct paths).

## Immediate Next Step

Analyse `mineral-12w-run1.json` — SC2 distribution and reroute rate at 1.5 w/p. The 1.5-2.0 w/p range still overshoots (+32%). Record EM traces at 12w, compare path geometry to SC2 traces, identify whether the gap is from initial distribution or reroute mechanism.

## References

- `docs/sc2-physics-constants.md` §15b — full investigation state, experiment results, calibration targets
- `profiler/mineral-{8,12,16,24,36}w-run1.json` — SC2 per-loop data at each saturation
- `profiler/em-traces-24w-torchesaie.json` — EM per-loop traces for comparison
- `profiler/{mineral,nexus}-obstacle-routing-run1.json` — obstacle routing experiments
- `profiler/contention-{2,3}w1p-run1.json` — contention experiments
- `.notes/JOURNAL.md` — session journal with current numbers
- `docs/blog/2026-12-07-mdp01-tracing-what-aggregates-hide.md` — diary entry
