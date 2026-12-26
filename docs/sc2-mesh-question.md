# How exactly does StarCraft II turn its navigation mesh into the points a unit steers for?

## The goal

I am writing an emulator that must put a worker (Probe) where StarCraft II puts it, on every game loop, to the last digit. SC2 positions are whole multiples of 1/4096 tile ("fp" below: 4096 fp = 1 tile). No tolerance and no fitted constants: a rule counts only if it gives SC2's position exactly.

The single step is solved. Given the point the worker steers for (the "aim"), my rule gives the next position exactly. So I can work backwards: for each recorded loop I can list every aim that would give SC2's step. **What is missing is the rule that chooses the aim.**

Today I use hand-made corner rules. They are exact on 4740 of 4744 recorded walks (2026-12-25; all walks of a worker alone on the map among them), but they are about ten separate rules, some needed by only 1 to 4 walks, and different on the way out and home. The other 4, and why the rules are what they are, are what this is about.

## What I believe SC2 does

- The ground is a **constrained Delaunay triangulation** whose corners are the corners of all footprints. Blizzard said so in a GDC talk (James Anhalt, 2011, second-hand from a written summary): A* over the triangles, then a funnel, and **a unit stores only the next two steps of its path**.
- Each triangle edge is shortened at a footprint corner by **1280 fp (0.3125 tiles, the Probe's inner radius)**, and the worker steers for the ends of the shortened edges.

Rebuilt from the footprints alone, with nothing fitted, this mesh contains every corner point I had measured. Steering for the points on its edges, with the rules of point 2 below, made 24 of the 31 walks exact that differed when this text was first written. One more was a mistake in reading the recording.

## The ground (tiles, x to the right, y up)

- Mineral patches, 2 wide and 1 high, centres: P0 (125, 165.5), P1 (131, 159.5), P2 (131, 161.5), P3 (126, 166.5), P4 (130, 164.5), P5 (129, 165.5), P6 (132, 160.5), P7 (131, 163.5)
- Nexus, centre (124.5, 159.5), an octagon: (+-1, +-2.5) and (+-2.5, +-1)
- Geysers, centres (121.5, 166.5) and (131.5, 156.5), 16 corners each: (+-0.5, +-1), (+-0.75, +-1.25), (+-1.25, +-0.75), (+-1, +-0.5) (from SC2's FootprintData.xml, layer void; until 2026-12-26 this said squares of 2 x 2, the shape of the older layer liberty)
- The patch or nexus a worker is sent to does not block it, but its corners are still corners of the mesh
- There is a mirrored base, y becomes 208 - y

## Measured points (offset in fp from the footprint corner)

| Corner | Point | Mesh edge leads to | Certainty |
|---|---|---|---|
| P0 lower right (126, 165) | (1280, 0) | P5 (128, 165) | the only possible value, 119 walks |
| P0 upper right (126, 166) | (1280, 0) | along the lower side of P3 | the only value, 16 walks |
| P2 lower left (130, 161) | (0, -1280) | P1 (130, 160) | the only value, 15 walks |
| P4 upper left (129, 165) | (-1280, 0) | along the lower side of P5 | the only value, 14 walks |
| P7 upper left (130, 164) | (-1280, 0) | along the lower side of P4 | the only value, 8 walks, mirrored base |
| P2 upper left (130, 162) | (-1280, -572) | the nexus | the only value that fits all 51 runs |
| P2 lower left (130, 161) | (-1263, -211) from above, (-1263, -210) from below | the nexus | 170 of 177 and 27 of 27 runs |
| P4 lower left (129, 164) | (-635, -1112) and (-1112, -635) | the two upper right corners of the nexus | 63 of 65 and 196 of 202 runs |
| P0 upper right, on the way to P3 | (906, 906), not 905 | P3's far corner (127, 167) | exact |
| Nexus right side, upper end (127, 160.5) | (1280, -210); y from -204 to -214 fits | P1 (130, 160) | walks A, B, C below |

## What does not fit

1. **The nexus corner.** Found since, by measuring. An edge that leaves the corner between the two sides gives SC2's unit vector times 1280, rounded up and moved out until it is 1280 from the corner; that is also why the diagonal is 906. An edge that runs back along a side gives a point 1280 from that *side*, and along the side the unit vector's part, cut: (1280, -210) here, (-1280, -572) at P2's upper left corner.

   *Still open:* at P2's lower left corner workers from below head for (1263, 210), workers from above for (1263, 211).
2. **When SC2 goes on to the next point.** Found since, by measuring: it goes on when
   - the point is nearer than the last step was long (846 recorded switches, none against it), or
   - it is the last point and the line to the target's centre is clear, the test of point 3; on the way home the line to the centre must be clear of the patches, and the line to the nearest point of the nexus must not cut a mesh edge between a patch's corner and its point (76 let go, 232 held on, none against it), or
   - on the way out, it is the last point and nearer than 1024 fp (kept at 1040, let go at 977). Then comes the point on the next mesh edge round the same corner, one only, then the target.

   *Still open:* which single rule gives all three, and why only one more point. The three walks that showed it, offsets from the nexus corner:
   - Walk B, order P0: steers for (1280, -210) up to loop 7. From loop 8, at (1172, -1184), it fits the edge from the same corner to P2 (130, 161), point (1263, 210). From loop 10, at (1220, -434), it goes straight for P0's centre.
   - Walk A, the same start, order P3: keeps (1280, -210) up to loop 9, and at loop 10, at (1254, -439), changes to P0's upper right point.
   - Walk C, starts further back, order P0: keeps (1280, -210) up to loop 14, changes at loop 15, at (1241, -980), and goes straight for P0 from loop 16.
   - Is this a new path search at certain moments, the "two steps" rule, or a test on crossing a triangle edge?
3. **Going straight.** From the start a worker walks straight when its line to the target's *centre* passes every footprint at more than 1024 fp (0.25 tiles). That holds for 555 of 556 starts, and lines between 1024 and 1280 go straight as well. How does that fit with edges shortened by 1280?
4. **Round the nexus (walks D and E).** On walk D the first aim lies on a line that passes the nexus corner (123.5, 46), in the coordinates of that walk, at 1266 fp, less than 1280. If the point is 1280 from the corner, it lies 21.2 degrees from the vertical. No mesh edge I know leaves the corner in that direction. On walk E, round the open side at corner (125.5, 51), it would be 2.9 to 3.0 degrees.
5. **A tie.** Where four corners lie on one circle the square can be cut either way. At P4, between P7 and P5, the cut runs from upper left to lower right in game coordinates on both bases. What decides it?

## What I tried

- Expanding each corner by the radius at right angles to the average of the two neighbouring edges of the tunnel (jdxdev, "RTS Pathfinding 3"): gives (1276, -106) at P0, where SC2 has exactly (1280, 0).
- Shortening every edge along itself (Mononen's funnel with shortened edges): right at every patch, wrong at the nexus.
- Eight points round each corner: wrong at P2, where nine starts would take a point SC2 does not use.
- Other workers do not seem to matter: of 1377 starting places recorded more than once, only 12 gave two different walks, and those had another cause.

## The step rule, to test an idea against the positions

All whole numbers. `normalise` returns length 4096, `cut` rounds towards zero.

```
speed = clamp(length(v) + 40, or - 40 when braking; 40 .. 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    normalise(v)      otherwise
v = cut(normalise(16*d + 15*u) * speed / 4096)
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

Walks A to C are on the base described above and start from rest beside the nexus.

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

1. Why is the point at P2's lower left corner (1263, 210) from below and (1263, 211) from above? (The rule for the points themselves is found, see 1 above.)
2. When does SC2 move on to the next point?
3. Which mesh corner or rule gives the first aim of walks D and E?
4. Do you know a source that describes SC2's own handling of the radius in the funnel?

Please say clearly what you know and what you are guessing.
