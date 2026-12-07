# HANDOFF — quarkmind

## Last Session

Analysed `mineral-12w-run1.json` — confirmed SC2 has **0% switch rate at 1.5 w/p** (distribution [2,2,2,2,2,1,1]). Root-caused the +32% overshoot: EM's reroute checks fired whenever ANY miner was present, regardless of per-patch saturation. At 2 workers per patch, cycle timing naturally staggers workers and rerouting is unnecessary.

Implemented `REROUTE_MIN_COWORKERS=2` guard using `countHomeWorkers` (not `countAssignedWorkers` — avoids negative feedback). All three reroute paths now only fire at 3+ workers per home patch. Results: 1.5 w/p +31.8%→+0.0%, 2.0 w/p +32.8%→+1.1%, 3.0 w/p +10.1%→+5.6%.

## Immediate Next Step

Remaining gap: 4.5 w/p undershoot (-14.7%). Weighted initial assignment concentrates workers on nearest patches, producing shorter walks than SC2. Investigate 36w distribution and compare to SC2 profiler data. Also consider whether the 3.0 w/p +5.6% overshoot can be tuned further.

## References

- `docs/sc2-physics-constants.md` §15b — full investigation state, experiment results, calibration targets
- `profiler/mineral-{8,12,16,24,36}w-run1.json` — SC2 per-loop data at each saturation
- `profiler/em-traces-24w-torchesaie.json` — EM per-loop traces for comparison
- `profiler/{mineral,nexus}-obstacle-routing-run1.json` — obstacle routing experiments
- `profiler/contention-{2,3}w1p-run1.json` — contention experiments
- `.notes/JOURNAL.md` — session journal with current numbers
- `docs/blog/2026-12-07-mdp01-tracing-what-aggregates-hide.md` — diary entry
