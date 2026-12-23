# Direction Investigation Notes — #885

> **Superseded on 2026-12-23 (#895).** These notes are the history. The exact step, with its rounding, is in `docs/sc2-physics-constants.md` §0, "How SC2 takes one step". The bias of 7/16, `unit()` rounded to nearest and `round(|v|)` below are not what SC2 does.

**Date:** 2026-12-22
**Branch:** issue-841-cached-vs-per-loop-direction

## Confirmed

1. **Speed model: N × 40 fp/loop.** Verified at 0° and 42° headings. SC2Math blog
   confirms accel step = 40 fp at normal speed (velocity × dt = 0.15625 × 1/16 = 40 fp).

2. **Direction method D — cached.** `dir = div(dx, dist)`, computed once at trip start.
   dir_x = 2970 is perfectly constant across all 18 accel steps at 42.3° heading.

3. **DDA sub-pixel accumulation.** Same speed gives different dy during accel vs decel
   (p1 at 0°: speed 320 → dy=1 accel, dy=2 decel). Impossible under simple `mul(dir, speed)`.

## BW Architecture (from OpenBW source)

- **Direction table:** 256-entry LUT with pre-computed (cos, sin) × 256 in fp8 (8.8 format)
- **Velocity:** `direction_table[angle] × speed` (fp8 mul, truncated)
- **Position:** `exact_position += velocity` (sub-pixel accumulation in fp8)
- **Displacement:** change in `(exact_position >> 8)` — DDA effect from sub-pixel carry
- **xy_length:** NOT Euclidean — alpha-max-beta-min:
  `x - x/16 + y*3/8 - x/64 + y*3/256` (≈ x×0.922 + y×0.387)
- **Halt distance:** `speed² / (2 × acceleration)` in fixed-point

SC2 differs: 20.12 fp (not 8.8), 91-entry sin LUT (not 256-direction table),
direction from div(dx,dist) not table lookup. But position accumulation may be similar.

## Models Tested

| Model | Formula | P4 y (42°) | P1 y (0°) | P0 y (85°) |
|-------|---------|------------|-----------|------------|
| A: Simple mul | `disp = mul(dir, speed)` | 7/18 best | 11/25 | 5/16 |
| B: Cumulative | `pos += dir*speed; disp = diff(pos>>12)` | 6/18 best | 12/25 | 5/16 |
| Bresenham DDA | `accum += dir*speed; disp = accum>>12` | 6/18 | 12/25 | — |
| DDA + offset | Same with starting sub-pixel S | 4/18 | 12/25 | — |
| Single division | `disp = floor(comp*speed/dist)` | 6/18 | 13/25 | — |
| BW xy_length | AMBM distance for normalization | 18/18 | 25/25 | — |
| Various AMBM | Different alpha/beta coefficients | Worse | Worse | — |

## Why No Model Matches

Mathematical proof: for P4 y-axis, the cumulative position constraints at different steps
yield dir_y ranges that DON'T INTERSECT. Steps 8-9 require dir_y ≥ 2704.5, step 10
requires dir_y ≤ 2704.3. No single dir_y satisfies both.

This means the displacement is NOT `floor(dir_y × cum_speed / 4096)` for any constant
dir_y. The actual computation involves some operation that modifies the truncation pattern.

## Possible Explanations (untested)

1. **Internal precision wider than 20.12.** If SC2 tracks position at 20.N where N > 12,
   the truncation pattern changes. The DDA effect frequency depends on N.
2. **Different mul variant.** SC2 might use rounding mul ((a*b+2048)>>12) for some
   operations, or a widening mul that keeps intermediate precision.
3. **Velocity decomposed differently.** Not `vel = dir × speed` but perhaps
   `vel = comp × speed / dist` (single division, higher intermediate precision).
4. **Initial sub-pixel state.** The starting position's fractional bits (from previous
   trip arrival) affect the DDA pattern. We don't know the exact internal position.

## External Sources Consulted

- OpenBW source (github.com/OpenBW/openbw) — full movement pipeline code
- SC2Math blog (sc2math.wordpress.com) — per-tick SCV position data
- "Inside Brood War" (marianogappa.github.io) — BW engine overview
- "Making Computer Do Things" blog — BW movement mechanics
- SC2 Galaxy API — confirms fixed-point atan2 exists
- SC2Mapster wiki — Q19.12 fixed-point type details
- Liquipedia — movement speed/acceleration values

Added 2026-12-23 from the page extracts of the earlier research (#895). They were read through a page summariser, so check the source before relying on a detail:

- **Brood War heading** (`bwgame.h`, `xy_direction`, `atan`, `tan_table`): the ratio y/x is cut to 8 fractional bits, then looked up with `std::lower_bound` in a 64-entry tangent table, which gives one of 256 directions. The heading is rounded up to the next table entry, not to the nearest. An idea only: SC2's steps are far finer than 256 directions.
- **SC2 speed on a level walk** (sc2math.wordpress.com/2010/09/10/scv-acceleration, an SCV over 4 tiles, 1/16 s ticks): top step 0.1758 tiles = 720 fp, change per tick about 40 fp. Both agree with the emulator. Positions are given to 4 decimals only, about 0.4 fp, on one axis, so they say nothing about the 1 fp rounding.
- Neither OpenBW's movement integration nor its fixed-point multiply was in the extracts, and the tl.net thread gave no content. Nothing found explains the 7/16.

### Live web search, 2026-12-23 (rung 1d-1: how is 1/length rounded?)

No source that could be read says how SC2 rounds a length, a square root or a normalised vector.

- **OpenBW** (`bwgame.h`, `util.h`, https://github.com/OpenBW/openbw): Brood War keeps the speed and a 256-step direction and takes the velocity from a table (`direction_xy`, `set_current_speed`). It has no normalise step and no inverse length, and `xy_length` is a shift-and-add estimate. So its movement step does not carry over. One detail agrees with our lead: its fixed-point multiply shifts right and "rounds towards negative infinity", as the dropped blend bits do. Its divide rounds towards 0.
- **liyihai-official/cis5603** (https://github.com/liyihai-official/cis5603, `docs/en/fixed-point.rst`): SC2 measured through its API. 13,920 coordinates and per-loop moves were all multiples of 1/4096. It treats acceleration as negligible, and its rounding (half away from zero, exact square root) is the author's choice, not measured from SC2.
- **SC2GameData** `UnitData.xml`, Probe: Speed 2.8125, Acceleration 2.5, LateralAcceleration 46. https://mapster.talv.space/data/class_c_unit.html describes the last one as side-to-side speed gained up to the maximum speed (seen as a search extract only).
- **Galaxy `SquareRoot`** (https://mapster.talv.space/galaxy/reference/square-root): `native fixed SquareRoot(fixed x)`. Nothing on precision or rounding.
- **sc2math**, SCV acceleration and game tick: measured distances only, no formula.
- **TL.net thread 258268** (both pages, read in a browser): trips timed in the map editor, no formula and no rounding. One poster guesses at a variable with too few decimals; the author ends with an "arrival" steering guess and says speeds of 16, far above any real unit, upset the tests.
- **SC2Mapster chat log, 2013-03-02** (https://infobot.rikers.org/%23sc2mapster/20130302.html.gz): only that script reals are fixed point in steps of 1/4096.
- **SC2Mapster forum thread 232596, "Starcraft 2 - Square Root Function Behaviour"** (archived copy: https://web.archive.org/web/20190720204110/https://www.sc2mapster.com/forums/general/general-chat/232596-starcraft-2-square-root-function-behaviour). This is the `sc2_sqrt` code. The search result had pointed at the wrong thread (239332, about avatars), because its address ended in "next". The script function `SquareRoot` cuts its input down to 1/4096, takes the exact square root, and cuts the result down to 1/4096: `to_fixed(to_fixed(x)**0.5)`. Example: `SquareRoot(10.5)` is 13272/4096 = 3.240234375. The poster says it gives the same results as SC2. So the script square root is exact and rounded down, not an approximation. The thread says nothing about unit movement or normalising a vector.

- **SC2 editor guide, Math Functions** (https://s2editor-guides.readthedocs.io/New_Tutorials/03_Trigger_Editor/045_Math_Functions/): for script reals, Round and Convert Real to Integer go to the nearest whole number and ".5 are rounded downwards"; Trunc drops the fraction. Square Root is listed without a method or a precision. This is about script functions, not unit movement. Tested on the one-worker steps: no exact .5 occurs, so it decides nothing for the final rounding, and it is worse for the blend's dropped bits.

### Waiting for rung 1d-2 (P3's corner), not for 1d-1

https://gamedev.stackexchange.com/questions/191954 (question and answers read through the Stack Exchange API) sums up the GDC talk "AI Navigation: It's Not a Solved Problem - Yet" (https://gdcvault.com/play/1014514, not watched): SC2 plans with A* and a funnel on a constrained Delaunay triangulation, then steers, then resolves collisions between circles. A unit stores only the next two steps of its path. It has no formula, number or rounding, and does not discuss how a corner is rounded.

To check in the recordings when 1d-2 starts: is the corner point a mesh corner moved outward by the worker's radius (0.375 = 1536 fp), and when does the aim switch from the corner to the next point? The outward offset is general funnel practice, not something this page says about SC2.

## Recordings Available

| File | Heading | Steps | Major axis |
|------|---------|-------|------------|
| debug-create-1w-p0-run1 | -85.5° | 26 | y |
| debug-create-1w-p1-run1 | 0.3° | 25 | x |
| debug-create-1w-p4-run1 | 42.3° | 36 | x |
| p2 (-17°), p3 (-78°), p5 (-53°), p6 (-8°), p7 (-32°) | — | Not recorded |

## Gemini Analysis (pasted by user)

Two key hypotheses:

**Hypothesis A: Speed is ~39.22 fp/loop, not 40.** If direction comes from
SC2's sin/cos LUT (dir at 42.29° ≈ (3030, 2756), |dir|=4096), and speed
is slightly less than 40, both components shrink by ~2%. RULED OUT:
at 0° heading, displacement = 40 exactly (not 39).

**Hypothesis B: Distance approximation overestimates by ~2%.** If speed
is 40, the normalization distance is ~2% larger than Euclidean. This reduces
both dir components. At 0°, dist = dx (exact). At 42°, dist > Euclidean.

**Key observation from Gemini:** `|dir| = sqrt(2970² + 2704²) = 4017`
(vs 4096). The ratio 4017/4096 = 0.9807 — both axes are scaled down
by ~1.9% relative to the unit circle.

**Community evidence (from Gemini search):** Players measured ~2% speed
difference depending on movement angle in SC2, attributing it to
fixed-point truncation toward zero.

## Narrowed Conclusion

The direction is NOT constant during the trip. The effective dir_y drifts
from ~2714 (step 2) to ~2699 (step 17), a monotonic decrease of ~15 fp.
This is consistent with per-loop recomputation from remaining displacement
to target, BUT:

- Euclidean distance gives dir_y ≈ 2814 (too high by ~100 fp, ~4%)
- No AMBM formula with constant coefficients matches at both 0° and 42°
- No sin/cos LUT angle produces (2970, ~2700) — Pythagorean identity
  forces sin at 2970-related angles to ~2820, not 2700

The ~2% magnitude shortfall (|dir| = 4017 vs 4096) is angle-dependent:
0% at 0°, ~1.6% at 85.5°, ~1.9% at 42°. This signature matches an
integer distance approximation that overestimates near diagonal.

## SOLVED — Velocity-blend model (cloud session)

**P4: 0/36 mismatches. P0: 0/26 mismatches. Zero fitted parameters.**

The displacement model is NOT dir × speed. It's a velocity-feedback loop:

```
speed = min(720, round(|v|) ± 40)     // |v| from last loop's TRUNCATED v
d     = unit(patchCentre - pos)        // re-aimed every loop
w     = unit(unit(v) + d)              // blend old heading with target
v     = trunc(w * speed / 4096)        // v IS this loop's displacement
pos  += v
```

### Why all prior models failed:

1. **"Speed = N × 40" is wrong off-axis.** Truncation shortens v each loop, and
   the next loop's speed derives from |truncated_v|. P4 step 17 speed is 705,
   not 720.

2. **"dir_x = 2970 is cached" is wrong.** Direction is re-aimed every loop via
   heading blend. The real per-loop dir_x ≈ 3030 (Euclidean toward patch center).
   The apparent 2970 came from dividing dx by overstated speed (N×40 instead of
   round(|v|)+40).

3. **The 26/27 "DDA pattern" is truncation feedback**, not an accumulator. Each
   loop's displacement truncation changes the next loop's speed, which changes
   the next loop's displacement — a feedback loop, not a carry register.

4. **The impossibility proof was valid** — no constant dir_y satisfies all steps —
   because the model doesn't USE a constant direction.

### Key implementation details:

- `unit(c, n)` = round(c × 4096 / sqrt(n)) — rounded, not truncated
- `len(x, y)` = round(sqrt(x² + y²)) — rounded
- Loops 0-1 skip the heading blend (w = d) when |v|² < 4096
- Target = PATCH CENTER for mining walk, not the mining target point
- Keep R_gather = 0.85 for arrival/braking only

### Refined: 15/16 blend + bias 7 (cloud session follow-up)

The blend is NOT 50/50. It's 16×d + 15×unit(v):
```
w = unit(16*d + 15*unit(v))   // old heading decayed by 15/16
```

Final rounding of w: floor to 1/65536, add 7/16 of fp LSB, floor to 1/4096.

15/16 is well-supported (1,358 corner ticks: 19.6% → 95.4%).
7/16 is empirical — fitted, no known mechanism.

**Blind validation on 8 recordings (front-row patches):**
- B7 one-step: 182/186 = 97.8% exact steps
- Remaining 4 misses: all ±1 on single axis (last-bit rounding)

### Open:

1. **Last-bit rounding:** 4/186 front-row steps miss by ±1 fp.
   P5 step 30, P7 steps 5+18. SC2's normalise rounds slightly differently.
2. **Back-row patches:** P3 (126,166.5) and P6 (132,47.5) need waypoint
   fitting — the aim point is NOT the patch center for these.
3. **Brake onset:** Verify discreteStopDistFp triggers correctly when speed
   = round(|v|).

## Next Steps

1. **Test SC2Math.atan2 → LUT direction** in Java: use the exact SC2 atan2
   implementation to compute the angle, then look up direction from the
   sin/cos LUT. The LUT interpolation might produce different values than
   manual cos/sin computation.

2. **Test SC2Fixed-based Euclidean with ceiling**: `isqrt(sq) + 1` or
   `(isqrt(sq * 16) + 2) >> 2` — rounding variants of integer sqrt.

3. **Test per-loop recomputation in Java**: write a test in
   SC2PhysicsVerificationTest that recomputes direction each loop from
   remaining displacement, using SC2Math.sqrt for distance. Compare against
   the recorded SC2 deltas.

4. **Record p2-p7 headings**: add `recordDebugCreateByIndex(1, ...)` tests
   for all 8 patch indices. Run against live SC2.

5. **Check SC2 turn rate**: record whether the probe's facing angle changes
   during the first few loops of the walk trip. The facing may differ from
   the movement direction.
