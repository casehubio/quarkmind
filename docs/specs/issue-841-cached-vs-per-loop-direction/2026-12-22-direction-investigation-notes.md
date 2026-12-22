# Direction Investigation Notes — #885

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

## Recordings Available

| File | Heading | Steps | Major axis |
|------|---------|-------|------------|
| debug-create-1w-p0-run1 | -85.5° | 26 | y |
| debug-create-1w-p1-run1 | 0.3° | 25 | x |
| debug-create-1w-p4-run1 | 42.3° | 36 | x |
| p2 (-17°), p3 (-78°), p5 (-53°), p6 (-8°), p7 (-32°) | — | Not recorded |

## Next Steps

- Record p2-p7 for more heading constraints
- Check if s2client-proto has internal position format clues
- Test model with rounding mul ((a*b+2048)>>12)
- Test model where accel components are truncated once and velocity accumulates linearly
