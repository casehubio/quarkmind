# HANDOFF — quarkmind

## Status

**#831 closed.** Walk distance contention mechanism implemented and validated. Physics layer matches SC2.

Branch: `issue-831-auto-mining-patch-selection` — ready for work-end.

## What Was Done (this session)

1. **Validated circular deposit model against SC2 profiler data (Gate 1).** Extracted per-worker deposit positions from `mineral-8w-run1.json` at 8 heading angles. Circular RMSE=0.071u vs rectangular RMSE=0.471u — circular is 6.6× more accurate. Rectangular model catastrophically wrong at diagonal headings (up to +1.03u error at 42°).

2. **Corrected WORKER_DEPOSIT_RADIUS from 0.364 to 0.374.** The original 0.364 was derived from the y-component of the deposit vector (2.864), missing the x-component (0.242). Actual distance from center = sqrt(0.242² + 2.864²) = 2.874. This 0.01u error pushed the 1-probe cycle from 105 to 107 — the walk distance was at the exact decel-loop boundary.

3. **Closed #831.** Physics layer validated (1-probe = 105, circular deposit confirmed, reroute suppression correct). Filed residuals as separate issues:
   - #840 — 4.5 w/p assignment distribution (-14%)
   - #841 — 2.0 w/p reroute timing (+4%)

## Final walk distance profile

| w/p | SC2 | EM | Delta | Reroutes |
|-----|-----|-----|-------|----------|
| 1.0 | 2.92u | 2.90u | -0.7% | 0 |
| 1.5 | 2.99u | 2.96u | -1.0% | 0 |
| 2.0 | 3.48u | 3.62u | +4.0% | 202 |
| 3.0 | 4.43u | 4.26u | -3.8% | 551 |
| 4.5 | 3.39u | 2.92u | -13.9% | 10 |

## What to Do Next

Run `work end` to close this branch and land on main.
