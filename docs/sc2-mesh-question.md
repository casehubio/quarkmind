# How exactly does StarCraft II turn its navigation mesh into the points a unit steers for?

## The goal

I am writing an emulator that must put a worker (Probe) where StarCraft II puts it, on every game loop, to the last digit. SC2 positions are whole multiples of 1/4096 tile ("fp" below: 4096 fp = 1 tile). No tolerance and no fitted constants: a rule counts only if it gives SC2's position exactly.

The single step is solved. Given the point the worker steers for (the "aim"), my rule gives the next position exactly. So I can work backwards: for each recorded loop I can list every aim that would give SC2's step. **The question is the rule that chooses the aim.** Most of it is known: a constrained Delaunay mesh, an ordinary A\*, a funnel, and leaving out points by line of sight. What is left are the questions at the end.

As a script this is exact on every loop of nearly all recorded walks. Those that are wrong are nearly all from one mineral patch to another. Only games without a live opponent count.

## What I believe SC2 does

- The ground is a **constrained Delaunay triangulation** whose corners are the corners of all footprints. Blizzard said so in a GDC talk (James Anhalt, 2011, second-hand from a written summary): A* over the triangles, then a funnel, and **a unit stores only the next two steps of its path**.
- Each triangle edge is shortened at a footprint corner by **1280 fp (0.3125 tiles, the Probe's inner radius)**, and the worker steers for the ends of the shortened edges.

Rebuilt from the footprints alone, with nothing fitted, this mesh contains every corner point I had measured. The rules that work, in whole fp:

1. A\* goes from edge to edge by the nearest point of the next shortened edge and adds the straight distance to the target's centre; a triangle is done when the first way to it comes up, as usual. The target's own edges are shortened too, so the place where the target is entered can be a point of the path. It is a point like any other. The search ends in the triangle that holds the target's centre; where the centre lies on an upright edge (P4, P6), in the one to its right.
2. The path is pulled tight (funnel). Each point is 1280 fp along its edge, rounded down on the axes of the map (not away from the corner: it gives 210 on one base where the mirrored one has 211), and is then pushed out until it is 1280 fp from the footprints.
3. Points nearer than 1024 fp to the worker or to the point before are left out (not the one the worker is already on its way to, unless it is the last), and then every point whose neighbours see each other (line farther than 1024 fp from every footprint, the target's own corners included).
4. The worker keeps a point until it is nearer than its last step was long; then it takes the next one, for one loop also when the target is in sight already. Only the last one is let go earlier: when the target is in sight, or nearer than 1024 fp (two exceptions: question 6). When the line to a point is blocked, the path is searched again; if the new path only leaves this point out, the worker stays on the old one.

## The ground (tiles, x to the right, y up)

- Mineral patches, 2 wide and 1 high, centres: P0 (125, 165.5), P1 (131, 159.5), P2 (131, 161.5), P3 (126, 166.5), P4 (130, 164.5), P5 (129, 165.5), P6 (132, 160.5), P7 (131, 163.5)
- Nexus, centre (124.5, 159.5), an octagon: (+-1, +-2.5) and (+-2.5, +-1)
- Geysers, centres (121.5, 166.5) and (131.5, 156.5), 16 corners each: (+-0.5, +-1), (+-0.75, +-1.25), (+-1.25, +-0.75), (+-1, +-0.5) (from SC2's FootprintData.xml, layer void, which replaces the plain square of the older layer liberty)
- The edge of the walkable ground follows the tiles of the pathing grid, but every inner corner is cut at 45 degrees, one tile along each wall
- The patch or nexus a worker is sent to does not block it, but its corners are still corners of the mesh. Except: a corner of the target patch on the side of a patch that was created earlier is left out, and a triangle whose middle (mean of its corners) lies exactly on the target's side is shut. This is right everywhere but at P0 ("What does not fit", 1)
- There is a mirrored base, y becomes 208 - y

## Measured points (offset in fp from the footprint corner)

The rules above give all of these.

| Corner | Point | Mesh edge leads to |
|---|---|---|
| P0 lower right (126, 165) | (1280, 0) | P5 (128, 165) |
| P0 upper right (126, 166) | (1280, 0) | along the lower side of P3 |
| P2 lower left (130, 161) | (0, -1280) | P1 (130, 160) |
| P4 upper left (129, 165) | (-1280, 0) | along the lower side of P5 |
| P7 upper left (130, 164) | (-1280, 0) | along the lower side of P4 |
| P2 upper left (130, 162) | (-1280, -572) | the nexus |
| P2 lower left (130, 161) | (-1263, -211) from above, (-1263, -210) from below | the nexus |
| P4 lower left (129, 164) | (-635, -1112) and (-1112, -635) | the two upper right corners of the nexus |
| P0 upper right, on the way to P3 | (906, 906), not 905 | P3's far corner (127, 167) |
| Nexus right side, upper end (127, 160.5) | (1280, -210); y from -204 to -214 fits | P1 (130, 160), walks A, B, C below |

One point is off by 1 fp, not explained: beside P2 on the mirrored base SC2 has 906 where the rules give 905, as SC2 has at the other corners of this kind.

## What does not fit

1. **Which side of the target is open.** SC2 never enters P7 by its left side, nor P5 by its right one, though that is shorter; it does enter P4 and P6 by such sides. The two rules under "The ground" give all of this. They are wrong at P0: from the right of P3 SC2 goes in by P0's right side, from all 66 recorded starts on both bases, where the same triangle should be shut.
2. **Ties: solved.** Where four or more corners lie on one circle, SC2's cuts are those of a mesh built corner by corner, where a new corner exactly on the circle of a triangle leaves it alone. Footprints come in the order of their unit numbers (this base P3 P2 P4 P1 geyser P6 P7 P5 geyser P0 nexus, mirrored base P3 P1 P0 P4 geyser P5 P2 P6 geyser P7 nexus), corners in the order of `Shape/Offsets` in SC2's FootprintData.xml, then the edge of the ground, clockwise. This gives every cut that a point tells.
3. **A step that is too long.** The push that keeps a worker 1024 fp away from a footprint can make a step longer than the top speed of 720 fp. (A step that is longer by rounding alone, without a push, is always cut back.) After a push SC2 does one of two things, both exact in whole fp: it cuts the step back to 720 along its direction (63 steps), or takes the middle between start and pushed end (106 steps), and then pushes once more. A step that follows a pushed one is always halved (95 of 95). After a step without a push 11 are halved and 63 cut, and what parts these is how far from the corner the step starts. This base: halved up to 1025.7 fp, cut from 1028.2 on. Mirrored base: halved up to 1028.4, cut from 1037.3 on.
4. **Round the main building (walks D and E), move orders to a point.** On walk D the first aim lies on a line that passes the corner (123.5, 46), in the coordinates of that walk, at 1266 fp, less than 1280. If the point is 1280 from the corner, it lies 21.2 degrees from the vertical. No mesh edge I know leaves the corner in that direction. On walk E, round the open side at corner (125.5, 51), it would be 2.9 to 3.0 degrees. Not tried with the rules above.

## What I tried

- Expanding each corner by the radius at right angles to the average of the two neighbouring edges of the tunnel (jdxdev, "RTS Pathfinding 3"): gives (1276, -106) at P0, where SC2 has exactly (1280, 0).
- Shortening every edge along itself (Mononen's funnel with shortened edges) and stopping there: right where an edge leaves between the two sides of a corner, wrong where it runs back along a side. With the push out to 1280 fp afterwards it is right everywhere.
- For the way into P7: eleven measures of length, searching from the target, a surcharge for such sides, closing them all, Demyen's lower bound, the order of building.
- Eight points round each corner: wrong at P2, where nine starts would take a point SC2 does not use.
- Other workers do not seem to matter: from one place, with one speed, to one patch, SC2 went the same way each time, at 948 of 948 places recorded more than once.

## The step rule, to test an idea against the positions

All whole numbers. `normalise` returns length 4096, `cut` rounds towards zero.

```
speed = clamp(min(length(v), 720) + 40, or - 40 when braking; 40 .. 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    0                 otherwise, when x*x + y*y of v < 4096
    normalise(v)      otherwise
v = cut(normalise(16*d + 15*u) * speed / 4096)
if x*x + y*y of v > 720*720:   v = normalise(v) * 720 >> 12       (5, 720) becomes (4, 720)
position = position + v
```

`normalise` itself, needed for the last digit (`>>` rounds towards minus infinity):

```
n = x*x + y*y;  s = bits(floor(sqrt(n))) - 15;  q = floor(2^(31+s) / sqrt(n))
t = x >> s   (x << -s when s < 0)
p = sum over the bits b of q that are 1:  (t >> k) << (k + b),  k = floor((16 - b) / 2), and 0 for b > 16
result = (p + 2^18) >> 19        the same for y
```

## Raw positions, one per game loop, in fp

These five walks go round the corner of the main building. The rules above give A, B and C exactly; D and E go to a point on open ground and have not been tried with them. Walks A to C are on the base described above and start from rest beside the nexus.

Walk A, order harvest P3:
521216,654814 521220,654853 521228,654931 521240,655048 521256,655205 521276,655401 521300,655636 521330,655910 521364,656224 521403,656577 521446,656969 521430,657402 521379,657872 521305,658379 521216,658923 521115,659505 521005,660126 520887,660786 520761,661484 520632,662192 520503,662900 520374,663608 520245,664316 520116,665024

Walk B, order harvest P0:
521216,654814 521220,654853 521228,654931 521240,655048 521256,655205 521276,655401 521300,655636 521330,655910 521364,656224 521387,656579 521412,656974 521331,657402 521186,657855 520999,658335 520782,658845 520541,659387 520280,659963 520001,660573 519704,661218 519403,661871 519102,662524 518801,663177 518500,663830 518199,664483

Walk C, order harvest P0:
521216,651742 521217,651781 521220,651859 521225,651976 521232,652132 521241,652327 521251,652561 521263,652834 521277,653146 521293,653497 521311,653887 521331,654316 521353,654784 521377,655292 521404,655840 521433,656428 521444,657056 521304,657709 521078,658379 520810,659046 520523,659706 520227,660362 519926,661015 519623,661667

Walks D and E are on the mirrored base. The nexus centre is (509952, 198656) there and the minerals are below it.

Walk D, move order to (534528, 198656), start (485376, 198656):
485376,198656 485410,198637 485478,198598 485580,198540 485716,198463 485886,198367 486090,198251 486328,198115 486600,197960 486906,197786 487246,197592 487620,197379 488028,197147 488470,196895 488946,196623 489456,196332 490000,196021 490579,195690 491192,195340 491817,194983 492442,194626 493067,194269 493692,193912 494317,193555 494942,193198 495567,192841 496192,192484 496817,192127 497442,191770 498067,191413 498692,191056 499317,190699 499942,190342 500567,189985 501191,189628 501815,189271 502439,188914 503063,188557 503687,188200 504311,187843 504935,187486 505596,187202 506301,187060 507018,186996 507737,186974 508457,186974 509176,186985 509895,187002 510614,187023 511333,187046 512052,187070 512771,187095 513490,187121 514209,187149 514903,187338 515571,187605 516223,187909 516866,188232 517504,188564 518139,188901 518773,189241 519406,189582 520039,189924 520672,190266 521305,190608 521938,190950 522571,191292 523204,191634 523837,191976 524470,192318 525103,192660 525736,193002

Walk E, move order to (485376, 198656), start (531456, 198656):
531456,198656 531423,198678 531357,198722 531258,198787 531127,198874 530963,198982 530767,199112 530538,199264 530276,199438 529981,199634 529653,199851 529293,200090 528900,200351 528474,200634 528016,200938 527525,201264 527002,201611 526446,201980 525858,202371 525259,202769 524660,203167 524061,203565 523462,203963 522863,204361 522264,204759 521665,205157 521066,205555 520467,205953 519868,206351 519269,206749 518670,207147 518071,207545 517472,207943 516873,208341 516274,208739 515675,209137 515076,209535 514477,209933 513789,210144 513077,210248 512359,210294 511640,210309 510920,210307 510200,210296 509481,210281 508762,210263 508043,210243 507324,210222 506605,210200 505896,210079 505204,209882 504541,209602 503897,209282 503263,208942 502634,208593 502008,208239 501383,207882 500759,207524 500135,207166 499511,206808 498887,206450 498263,206091 497640,205732 497017,205373 496394,205014 495771,204655 495148,204296 494525,203937 493902,203578 493279,203219 492656,202860 492033,202501

## Questions

1. Is it known that an engine leaves out a corner that lies on an edge already in the mesh, and decides by a triangle's middle whose it is? That gives the shut sides of P7 and P5 and the open ones of P4 and P6, but P0's right side is open and should be shut.
2. Which length does the A\* compare? The mesh is known now, but SC2 still goes the other way round a patch than an A\* that measures to the nearest point of each edge: on the ways to P6, from P0 to P3 and from P3 to P4. Measuring to where the straight line to the target meets the edge is worse on the whole. The two whole lengths alone cannot decide: from the left side of P3 to P6 and to P1 (mirrored base) the two ways differ by the same length, and SC2 turns at another start.
3. When would an engine halve a step that is too long, and when cut it back to the top speed?
4. Which mesh corner gives the first aim of walks D and E?
5. Do you know a source that describes SC2's own handling of the radius in the funnel?
6. What makes a worker let go of a point long before it is there? At P4's corner points, on the ways to P0, P1 and P3, SC2 does so about 1150 to 1220 fp away from P4; on the ways to P5 and P7 never. At P2's upper left point, on the ways to P1 and P6, it does so up to 670 fp from the point and keeps it from 684 on. At other points it waits until the worker arrives.

Please say clearly what you know and what you are guessing.
