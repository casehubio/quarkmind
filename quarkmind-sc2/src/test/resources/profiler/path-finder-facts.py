#!/usr/bin/env python3
"""
What was found out about SC2's path finder, as checks (#916). compare-walks.py --check runs them all; a finding that only stands in a
document is worked out again some day, so add it here in the same commit.

  order      the order in which SC2 made patches, geysers and nexus, read from the unit numbers in the recordings
  mesh       SC2's cuts, the corners left out, the open and shut sides
  same way   from one place, with one speed, to one patch, SC2 always walks the same way
  sides      where SC2 changes from one way round a patch to the other
  over P5    from the right side of P3 to P4 SC2 goes over P5, though the way below it is shorter by the script's measure (fault K)
  out of P3  from the left side of P3: down round P0 or over P3 (fault S)
  last leg   the way so far is wrong too: two families with the same last legs change over at other places (rules out row 45)
  let go     how near to P4 a worker is when SC2 lets go of P4's point before it is there (fault P)
  P2 point   SC2 lets go of P2's upper left point early too, up to 670 fp from it (fault P2 point)
  points     the points beside a corner on a slanted edge: 905 fp, but 906 at P2 on the bottom base (fault 1 fp)
  from rest  a worker SC2 sends on at a taken dock starts from rest, however fast it came
  equal      a point exactly as far away as the last step was long counts as reached
  too long   a step made longer than 720 fp by a push: when SC2 halves it and when it cuts it back (fault G2c)

FAULTS names the fault behind every walk that is still wrong; compare-walks.py --progress counts them.
Places are in tiles as on the top base; the bottom one is mirrored, y becomes 208 - y.
"""
import collections, json, math, os

PATHS = {}   # what the script steers for on each loop, by id of the walk: compare-walks.py works them out side by side, which is much faster


def path(pf, w): return PATHS.get(id(w)) or pf.follow(w)


# ---- order ----


def order(pf, files):
    """The unit number is in the tag: tag >> 18, less 16384. A number used again later is far higher than those of the map."""
    seen, kinds = collections.defaultdict(lambda: collections.defaultdict(set)), {'GEYSER': 'G', 'NEXUS': 'N'}
    centre = {(121.5, 166.5): 'G0', (131.5, 156.5): 'G1', (124.5, 159.5): 'N'}
    counted = 0
    for path in files:
        with open(path) as f: root = json.load(f)
        if not isinstance(root, dict) or not root.get('opponentRemoved'): continue
        rows = []
        for tag, v in (root.get('patchPositions') or {}).items():
            x, y = (v[0], v[1]) if isinstance(v, list) else (v['x'], v['y'])
            rows.append((int(tag), x, y))
        counted += bool(rows)
        for r in root.get('others') or []:
            part = r.split('|')
            if any(k in part[2] for k in kinds): rows.append((int(part[1]), *[float(v) for v in part[3:] if v.replace('.', '', 1).isdigit()][:2]))
        for tag, x, y in rows:
            bottom = y < 104
            at = x, 208 - y if bottom else y
            name = 'P%d' % pf.PATCHES.index(at) if at in pf.PATCHES else centre.get(at)
            number = (tag >> 18) - 16384
            if name and 0 <= number < 1000: seen[bottom][name].add(number)
    wrong = []
    for bottom, made in pf.MADE.items():
        base, numbers = 'bottom' if bottom else 'top', seen[bottom]
        for name in made:
            if len(numbers[name]) != 1: wrong.append('%s base: %s has the unit numbers %s' % (base, name, sorted(numbers[name])))
        if not wrong and sorted(made, key=lambda k: min(numbers[k])) != made: wrong.append('%s base: made in the order %s, the script has %s' % (base, sorted(made, key=lambda k: min(numbers[k])), made))
    if counted < 400: wrong.append('only %d recordings name the patches' % counted)
    return wrong, 'order: the same in %d recordings' % counted


# ---- mesh ----

# How SC2 cuts the mesh where four corners lie on one circle: what, target, an edge SC2's mesh has: top, bottom, the walks that show it
CUTS = [('P2 and P7', 7, ((130, 163), (132, 162)), ((130, 163), (132, 162)), '45 and 67 walks'),
        ('inside P4', 4, ((129, 165), (130, 164)), ((129, 164), (130, 165)), '4 and 4 walks'),
        ('nexus and P1', 6, ((127, 160.5), (130, 159)), ((127, 158.5), (130, 160)), '4 and 2 walks'),
        ('P3 and the edge of the ground', 6, ((122, 173), (127, 167)), ((125, 167), (130, 173)), '9 and 9 walks')]
# corners of the target that are not in the mesh, because they lie on the side of a patch made earlier; the same on both bases.
# P0's (126, 166) is not settled: the rule leaves it out, and all 72 starts that can tell speak against that (p3-right-*, fault P0 side)
LEFT_OUT = {5: [(130, 165)], 6: [(131, 160), (131, 161)], 7: [(130, 164)]}
# sides of a patch: can a worker sent to that patch walk in there?
SIDES = [(7, (130, 163), (130, 164), False), (5, (130, 165), (130, 166), False), (4, (129, 164), (129, 165), True)]

# patches whose centre lies on an upright edge: the triangle right of it holds it, on both bases. Walks won and lost by that, top and bottom
HOLDS = {4: '3 / 0 and 6 / 0 walks', 6: '13 / 0 and 14 / 2 walks'}


def mesh(pf):
    wrong, f = [], lambda p: tuple(pf.fp(v) for v in p)
    for bottom in (False, True):
        base = 'bottom' if bottom else 'top'
        edges = lambda patch: {e for c in pf.net(bottom, False, patch).cells for e in pf.ring(c)}
        for what, patch, top, low, shown in CUTS:
            a, b = map(f, low if bottom else top)
            if not {(a, b), (b, a)} & edges(patch): wrong.append('%s, %s base, on the way to P%d: no edge %s to %s; %s show it' % (what, base, patch, *(low if bottom else top), shown))
        a, b = f((124, 166)), f((122.5, 166))
        if bool({(a, b), (b, a)} & edges(3)) != bottom: wrong.append('P0 and the upper geyser, %s base: the edge (124, 166) to (122.5, 166) belongs to the bottom base only; 9 and 6 walks show it' % base)
        for patch, corners in LEFT_OUT.items():
            if set(map(f, corners)) & {p for e in edges(patch) for p in e}: wrong.append('P%d, %s base: %s must not be corners of the mesh' % (patch, base, corners))
        for patch, a, b, is_open in SIDES:
            (ax, ay), (bx, by) = f(a), f(b)
            through = any(pf.Net.inside(c, ((ax + bx) // 2, (ay + by) // 2)) for c in pf.net(bottom, False, patch).cells)
            if through != is_open: wrong.append('P%d, %s base: the side %s to %s is %s, but SC2 %s' % (patch, base, a, b, 'open' if through else 'shut', 'goes in there' if is_open else 'never goes in there'))
        for patch, shown in HOLDS.items():   # the centre lies on an upright edge of the mesh
            n = pf.net(bottom, False, patch)
            if len(n.goals) != 1 or any(min(p[0] for p in n.cells[i]) < n.target[0] for i in n.goals): wrong.append('P%d, %s base: the triangle right of the centre must be the only goal; %s show it' % (patch, base, shown))
    return wrong, 'mesh: 5 cuts, 3 sides, 4 corners and 2 goal triangles on both bases'


# ---- same way ----

def same_way(sent_on):
    """All walks SC2 or we sent on, none left out as a double: two from one place in two recordings, step by step."""
    places = collections.defaultdict(list)
    for s in sent_on: places[s.walk.bottom, s.source, s.walk.patch, s.velocity, s.walk.at[0]].append(s.walk)
    wrong, twice = [], 0
    for (bottom, source, patch, *_), g in places.items():
        if len({w.file for w in g}) < 2: continue
        twice += 1
        for w in g[1:]:
            apart = max(max(abs(p[0] - q[0]), abs(p[1] - q[1])) for p, q in zip(g[0].at, w.at))
            if apart > 2: wrong.append('P%s to P%d: %s %d and %s %d start alike and are %d fp apart' % (source, patch, g[0].file, g[0].loop, w.file, w.loop, apart))
    if twice < 400: wrong.append('only %d places are recorded twice' % twice)
    return wrong, 'same way: %d of %d places recorded more than once' % (twice - len(wrong), twice)


# ---- sides ----

def crossing(line, cx, cy):
    """On which side of a patch a line passes the height of its centre."""
    for a, b in zip(line, line[1:]):
        if min(a[1], b[1]) <= cy <= max(a[1], b[1]) and a[1] != b[1]: return 'left' if a[0] + (cy - a[1]) * (b[0] - a[0]) / (b[1] - a[1]) < cx else 'right'


def left_less_right(pf, n, pos, cx, cy):
    """How much longer the best way left round a patch is than the best one right round it."""
    best = lengths(pf, n, pos, lambda line: crossing(line, cx, cy))
    return best.get('left', 9e9) - best.get('right', 9e9)


def nearest_exact(p, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    t = max(0, min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / (dx * dx + dy * dy)))
    return a[0] + t * dx, a[1] + t * dy


def lengths(pf, n, pos, side_of, with_last=False):
    """The length of the best way on each side, by the nearest point of each shortened edge and the target's centre. That is the script's
    measure of 2026-12-28, kept here on its own, so that the finding stays when the script changes. with_last: (length, its last leg)."""
    best, limit = {}, math.dist(pos, n.target) + 16000
    stack = [(i, (), (i,), pos, 0.) for i, c in enumerate(n.cells) if n.inside(c, pos)]
    while stack:
        i, gates, seen, at, gone = stack.pop()
        if i in n.goals:
            side = side_of([pos] + [((l[0] + r[0]) / 2, (l[1] + r[1]) / 2) for l, r in gates] + [n.target])
            best[side] = min(best.get(side, (9e9, 0)), (gone + math.dist(at, n.target), math.dist(at, n.target)))
            continue
        for k, l, r in n.next[i]:
            if k in seen: continue
            to = nearest_exact(at, l, r)
            far = gone + math.dist(at, to)
            if far + math.dist(to, n.target) <= limit: stack.append((k, gates + ((l, r),), seen + (k,), to, far))
    return best if with_last else {side: total for side, (total, _) in best.items()}


# Where the worker starts under its patch, x from the patch's centre in fp, y below -2800: SC2 goes left up to the first, right from the second
TURNS = {(0, 3, False): (-4773, -4658), (0, 3, True): (-4444, -4247), (1, 6, False): (-2846, -2693), (1, 6, True): (-3181, -3031)}


def sides(pf, cases):
    """To P6 left round P2 or between P2 and P7: one value of the measure for each base parts all places from P4, P5 and P7.
    From P0 to P3 and from P1 to P6, started under the patch: one place along x parts left from right."""
    wrong, two, by_x, count, xs = [], (pf.fp(131), pf.fp(161.5)), collections.defaultdict(lambda: ([], [])), 0, 0
    found = collections.defaultdict(lambda: ([], []))
    for bottom, source, patch, at in sorted({(c.walk.bottom, c.source, c.walk.patch, c.walk.at) for c in cases if not c.walk.home and c.source is not None}):
        line = [(x, pf.MIRROR - y) if bottom else (x, y) for x, y in at]
        if patch == 6 and source in (4, 5, 7) and len(line) > 6:
            side = crossing(line + [tuple(map(pf.fp, pf.PATCHES[6]))], *two)
            if side:
                count += 1
                found[bottom][side == 'right'].append(left_less_right(pf, pf.net(bottom, False, 6), line[0], *two))
        if (source, patch, bottom) in TURNS:
            x, y = line[0][0] - pf.fp(pf.PATCHES[source][0]), line[0][1] - pf.fp(pf.PATCHES[source][1])
            if -5200 < x < -2200 and -4000 < y < -2800:
                xs += 1
                by_x[source, patch, bottom][not (line[1][0] < line[0][0] or line[2][0] < line[0][0])].append(x)
    for bottom, (left, right) in found.items():
        if left and right and max(left) >= min(right): wrong.append('to P6, %s base: SC2 goes left up to %d and right from %d, no one value parts them' % ('bottom' if bottom else 'top', max(left), min(right)))
    for key, (left, right) in TURNS.items():
        if max(by_x[key][0], default=None) != left or min(by_x[key][1], default=None) != right:
            wrong.append('P%d to P%d, %s base: SC2 goes left up to %s and right from %s, not %d and %d' % (*key[:2], 'bottom' if key[2] else 'top', max(by_x[key][0], default=None), min(by_x[key][1], default=None), left, right))
    if count < 99: wrong.append('only %d places to P6, 99 before' % count)
    return wrong, 'sides: %d places to P6 parted by %s; %d places under P0 and P1' % (count, ', '.join('%s %d to %d' % ('bottom' if b else 'top', max(l), min(r)) for b, (l, r) in sorted(found.items())), xs)


# ---- over P5 ----

# Fault K. From the right side of P3 to P4: SC2 goes below P5 up to the first height and over its top from the second, fp from P3's centre;
# then how many starts, and how much longer the way over the top is than the one below, at most
OVER_P5 = {False: (-549, -349, 25, 1397), True: (-2099, -1948, 32, 3292)}


def over_p5(pf, cases):
    """SC2 goes over P5's top from most places right of P3, though the way below P5 is shorter by the script's measure. That way is open: one
    worker takes the gap between P3 and P5 (P3 to P1, bottom base), so this is a choice of way round, as to P6. Where it changes was
    recorded on 2026-12-28 (p3-right-*), and it is not at the same height on both bases."""
    wrong, longer, went, top, through = [], collections.defaultdict(list), collections.defaultdict(lambda: ([], [])), pf.fp(166), 0
    for c in cases:
        w = c.walk
        if w.home or c.source != 3: continue
        line = [(x, pf.MIRROR - y) if w.bottom else (x, y) for x, y in w.at]
        through += any(pf.cross(a, b, (pf.fp(127), top), (pf.fp(128), top)) for a, b in zip(line, line[1:]))
        x, y = line[0][0] - pf.fp(126), line[0][1] - pf.fp(166.5)
        if w.patch != 4 or not (5400 < x < 5700 and -2600 < y < 2048): continue
        ahead = line[min(3, len(line) - 1)]
        over = any(q[1] > top and q[0] > pf.fp(128.5) for q in line) or line[0][1] - ahead[1] <= (ahead[0] - line[0][0]) / 5
        went[w.bottom][over].append(y)
        if not over: continue
        best = lengths(pf, pf.net(w.bottom, False, 4), line[0], lambda way: 'over' if any(q[1] > top and q[0] > pf.fp(129) for q in way) else 'below')
        longer[w.bottom].append(round(best['over'] - best['below']))
    for bottom, expected in OVER_P5.items():
        below, over = went[bottom]
        found = max(below, default=None), min(over, default=None), len(over), max(longer[bottom], default=None)
        if found != expected: wrong.append('P3 to P4, %s base: below P5 up to %s, over it from %s, %s starts, longer by up to %s; expected %s' % ('bottom' if bottom else 'top', *found, expected))
    if not through: wrong.append('no worker walks between P3 and P5 any more')
    return wrong, 'over P5: from %d places right of P3 to P4, from %d (top) and %d fp (bottom) on, though up to %d and %d fp longer' % (
        sum(map(len, longer.values())), OVER_P5[False][1], OVER_P5[True][1], OVER_P5[False][3], OVER_P5[True][3])


# ---- the sides of a target that stand against another patch ----

# starts right of P3 (p3-right-*) to P0 on each base; walks from P6 to P5 that go past its right side
SIDE_DOORS = 36, 2


def side_doors(pf, cases):
    """By which side SC2 goes in where a corner of another patch stands on it. P0's right side, beside P3, is open: every walk from P3's right
    ends there. P5's right side, beside P4, is shut: nobody ends there, and two walks go past it, close by, to the point above P5.
    So "the middle of a triangle on the side shuts it" is right at P5 and P7 (both x = 130) and wrong at P0 (x = 126)."""
    wrong, into, past, ends, all5 = [], collections.Counter(), 0, 0, 0
    for c in cases:
        w = c.walk
        if w.home or w.patch not in (0, 5): continue
        line = [(x, pf.MIRROR - y) if w.bottom else (x, y) for x, y in w.at]
        x, y = line[-1][0] - pf.fp(pf.PATCHES[w.patch][0]), line[-1][1] - pf.fp(pf.PATCHES[w.patch][1])
        right = x > 4096 and abs(y) < 2048
        if w.patch == 0 and w.file.startswith('p3-right') and c.source == 3:
            into[w.bottom] += 1
            if not right: wrong.append("P3 to P0: %s does not end at P0's right side" % w.file)
        if w.patch == 5:
            if pf.length(max(0, abs(x) - 4096), max(0, abs(y) - 2048)) <= 1536:   # it got there; others are sent on or cut off before
                all5 += 1
                ends += right
            past += x > 0 and y >= 2048 and any(p[0] > pf.fp(130) and abs(p[1] - pf.fp(165.5)) < 2048 for p in line)
    if (into[False], into[True], past) != (SIDE_DOORS[0], *SIDE_DOORS): wrong.append('into P0 by the right side %d (top) and %d (bottom), past P5 %d; expected %d on each base, %d' % (into[False], into[True], past, *SIDE_DOORS))
    if ends: wrong.append("%d walks end at P5's right side, none before" % ends)
    return wrong, "side doors: P0's right side is open (%d walks), P5's is shut (%d of %d end there, %d go past it to the point above)" % (sum(into.values()), ends, all5, past)


# ---- out of P3 ----

# Fault S. From the left side of P3, by patch: from which start on, bottom one first, SC2 goes up over P3 and no longer down round P0
OUT_OF_P3 = {(7, False): 2, (6, True): 0, (1, True): 2}


def out_of_p3(pf, cases):
    """Four starts on each base. To P6 and to P1 on the bottom base the two ways differ by the same length, and SC2 still turns at another
    start: whole lengths do not decide, the search on its way does."""
    wrong, up = [], collections.defaultdict(dict)
    for c in cases:
        w = c.walk
        if w.home or c.source != 3 or (w.patch, w.bottom) not in OUT_OF_P3: continue
        line = [(x, pf.MIRROR - y) if w.bottom else (x, y) for x, y in w.at]
        if line[0][0] < pf.fp(125): up[w.patch, w.bottom].setdefault(line[0][1], set()).add(line[min(3, len(line) - 1)][1] > line[0][1])
    for (patch, bottom), first in OUT_OF_P3.items():
        found = [up[patch, bottom][y] for y in sorted(up[patch, bottom])]
        if found != [{i >= first} for i in range(4)]: wrong.append('P3 to P%d, %s base: from the left side SC2 goes up over P3: %s, expected from start %d of 4 on' % (patch, 'bottom' if bottom else 'top', found, first + 1))
    return wrong, 'out of P3: 4 starts on the left side, down round P0 or over P3, to P7 top, P6 and P1 bottom'


# ---- last leg ----

# To P6, the way in by the inner corner less the other one, both without their last leg: SC2 takes the first up to, the second from; the
# two last legs. From P1 on the bottom base, from P4, P5 and P7 on the top one
LAST_LEG = {('P1', True): (2496, 2834, 768, 2415), ('P4, P5, P7', False): (1109, 1258, 768, 2415)}


def last_leg(pf, cases):
    """The same last legs, and SC2 changes over more than 1200 fp apart. So the way so far is wrong as well, and no rule for the last leg
    alone can be right, such as "it counts at least 1536 fp" (row 45 of "What does not work")."""
    wrong, two, one = [], (pf.fp(131), pf.fp(161.5)), (pf.fp(131), pf.fp(159.5))
    found, seen = collections.defaultdict(lambda: ([], [], set())), set()
    for c in cases:
        w = c.walk
        key = ('P1' if c.source == 1 else 'P4, P5, P7', w.bottom)
        if w.home or w.patch != 6 or c.source not in (1, 4, 5, 7) or key not in LAST_LEG or w.at in seen: continue
        seen.add(w.at)
        line, n = [(x, pf.MIRROR - y) if w.bottom else (x, y) for x, y in w.at], pf.net(w.bottom, False, 6)
        if c.source == 1:
            x, y = line[0][0] - one[0], line[0][1] - one[1]
            if not (-5200 < x < -2200 and -4000 < y < -2800): continue
            inner, side_of = line[1][0] < line[0][0] or line[2][0] < line[0][0], lambda way: crossing(way, *one)
        else:
            side = crossing(line + [n.target], *two) if len(line) > 6 else None
            if not side: continue
            inner, side_of = side == 'left', lambda way: crossing(way, *two)
        best = lengths(pf, n, line[0], side_of, True)
        if 'left' not in best or 'right' not in best: continue
        far = {k: total - last for k, (total, last) in best.items()}
        found[key][not inner].append(far['left'] - far['right'])
        found[key][2].add((round(best['left'][1]), round(best['right'][1])))
    for key, expected in LAST_LEG.items():
        inner, other, legs = found[key]
        if (round(max(inner, default=9e9)), round(min(other, default=9e9))) != expected[:2] or legs != {expected[2:]}:
            wrong.append('to P6 from %s, %s base: SC2 changes over between %.0f and %.0f with the last legs %s, not %s' % (key[0], 'bottom' if key[1] else 'top', max(inner, default=9e9), min(other, default=9e9), legs, expected))
    return wrong, 'last leg: %d places to P6 with the last legs 768 and 2415, SC2 changes over at 1109 to 1258 and at 2496 to 2834' % sum(len(a) + len(b) for a, b, _ in found.values())


# ---- let go ----

# To P0 and P1, past P4's lower left corner, u fp along its side (the lower one to P0, the left one to P1) and d fp off it: SC2 lets go
# where 10000 d - 69 u is at most the first number and keeps the point from the second on. One line for both ways and both bases. What
# makes it is not known (rows 53 and 54), so it is a finding and no rule.
LET_GO_LINE = 69, 12179369, 12186530
LET_GO_P3 = 1150, 1173, 1124, 1721  # to P3 from outside: lets go from the first distance from P4 to the second, keeps it up to the third and from the fourth on
# from P4, P5 and P7 to P5 and P7, no farther from P4 than SC2 always lets go on the ways to P0 and P1: it keeps the point, so many times
LET_GO_NEAR, LET_GO_NEVER = 1217, 150


def let_go(pf, cases):
    """Fault P. Past a corner of P4, with another point to come, SC2 lets go of P4's point long before the worker is there, and steers for
    the next point that is left when near ones are taken out (step 3), before any is smoothed away (step 4). Only near P4."""
    found, wrong, other = collections.defaultdict(lambda: ([], [])), [], 0
    walks = {(c.walk.bottom, c.walk.patch, c.walk.at[:4]): c for c in cases if not c.walk.home and (c.source, c.walk.patch) in
             ((4, 0), (7, 0), (None, 0), (4, 1), (5, 1), (7, 1), (None, 1), (5, 3), (7, 3), (None, 3), (4, 5), (7, 5), (4, 7), (5, 7))}
    x0, x1, y0, y1 = [pf.fp(v) for v in (129, 131, 164, 165)]
    for c in walks.values():
        w, before = c.walk, False
        off_p4 = lambda p: math.dist(p, (min(max(p[0], x0), x1), min(max(p[1], y0), y1)))
        if w.patch in (5, 7) and not any(off_p4((x, pf.MIRROR - y if w.bottom else y)) <= LET_GO_NEAR for x, y in w.at[1:]): continue
        n, map_y = pf.net(w.bottom, False, w.patch), lambda y: pf.MIRROR - y if w.bottom else y
        boxes = [(pf.fp(x - 1), pf.fp(x + 1), pf.fp(map_y(pf.fp(y)) / 4096 - .5), pf.fp(map_y(pf.fp(y)) / 4096 + .5)) for i, (x, y) in enumerate(pf.PATCHES) if i != w.patch]
        for k, a in enumerate(path(pf, w)):
            p, q, v = w.at[k], w.at[k + 1], (w.at[k][0] - w.at[k - 1][0], w.at[k][1] - w.at[k - 1][1]) if k else (0, 0)
            at, reach = (p[0], map_y(p[1])), lambda t: pf.next_place(p, v, (t[0] - p[0], map_y(t[1]) - p[1]), q, boxes) == q
            raw = n.search(at)
            if not k or a not in raw[:-1] or not any(math.dist(a, corner) < 1290 for corner in ((x0, y0), (x1, y1))):
                before = False
                continue
            then = next((t for t in raw[raw.index(a) + 1:] if math.dist(t, a) >= 1024), None)
            keeps, goes = reach(a), any(reach(t) for t in raw[raw.index(a) + 1:] + [n.target])
            if keeps != goes and not before and then:   # the loop after a let go says nothing: the way has just been searched again
                near = round(off_p4(at))
                if w.patch in (5, 7):
                    if near <= LET_GO_NEAR: found[w.patch][goes].append(near)
                    before = goes and not keeps
                    continue
                along, off = (at[0] - x0, y0 - at[1]) if w.patch == 0 else (at[1] - y0, x0 - at[0])
                found[w.patch][goes].append(near if w.patch == 3 else 10000 * off - LET_GO_LINE[0] * along)
                other += goes and not reach(then)
            before = goes and not keeps
    if other: wrong.append('%d times SC2 lets go for another point than the next one' % other)
    keeps, goes = [found[0][i] + found[1][i] for i in (0, 1)]
    if (max(goes, default=0), min(keeps, default=0)) != LET_GO_LINE[1:]:
        wrong.append('past P4 to P0 and P1: let go up to %s, kept from %s on' % (max(goes, default=0), min(keeps, default=0)))
    keeps, goes = found[3]
    first, last = min(goes, default=0), max(goes, default=0)
    if (first, last, max((d for d in keeps if d < last), default=0), min((d for d in keeps if d >= last), default=0)) != LET_GO_P3:
        wrong.append('P4 to P3: let go at %s, kept at %s' % (sorted(goes), sorted(keeps)[-12:]))
    keeps, goes = [found[5][i] + found[7][i] for i in (0, 1)]
    if goes or len(keeps) < LET_GO_NEVER: wrong.append('past P4 to P5 and P7, as near as on the ways to P0 and P1: let go %d times and kept %d times, never let go of before, %d times kept' % (len(goes), len(keeps), LET_GO_NEVER))
    return wrong, 'let go: %d times near P4 for the next point, %d times kept; to P0 and P1 one line parts them; to P5 and P7 never, kept %d times as near' % (*(sum(len(found[p][i]) for p in (0, 1, 3)) for i in (1, 0)), len(keeps))


# ---- P2 point ----

# Past P2's upper left corner from P2 to P1 and P6: SC2 lets go of the point at the first distance from it, and at every nearer one; it keeps it from the second on
P2_POINT = 670, 684


def p2_point(pf, cases):
    """As at P4, SC2 lets go of a corner point before the worker is there, and steers for the next one. The script does it on arrival."""
    keeps, goes = [], []
    for c in {(c.walk.bottom, c.walk.at): c for c in cases if not c.walk.home and (c.source, c.walk.patch) in ((2, 1), (2, 6))}.values():
        w, aims = c.walk, path(pf, c.walk)
        map_y = lambda y: pf.MIRROR - y if w.bottom else y
        boxes = [(pf.fp(x - 1), pf.fp(x + 1), pf.fp(map_y(pf.fp(y)) / 4096 - .5), pf.fp(map_y(pf.fp(y)) / 4096 + .5)) for i, (x, y) in enumerate(pf.PATCHES) if i != w.patch]
        for k in range(1, len(aims) - 1):
            p, q, v, a = w.at[k], w.at[k + 1], (w.at[k][0] - w.at[k - 1][0], w.at[k][1] - w.at[k - 1][1]), aims[k]
            if a[0] != pf.fp(130) - 1280 or abs(a[1] - pf.fp(162) + 573) > 1 or p[0] > pf.fp(130): continue   # those that start on the right are fault G1
            reach = lambda t: pf.next_place(p, v, (t[0] - p[0], map_y(t[1]) - p[1]), q, boxes) == q
            then = next(t for t in aims[k:] + [None] if t != a)
            if then and reach(a) != reach(then): (keeps if reach(a) else goes).append(round(math.dist((p[0], map_y(p[1])), a)))
    if (max(goes, default=0), min(keeps, default=0)) != P2_POINT: return ['P2 point: let go up to %s fp from it, kept from %s on' % (max(goes, default=0), min(keeps, default=0))], ''
    return [], 'P2 point: let go of early %d times, up to %d fp from it; kept %d times, from %d on' % (len(goes), P2_POINT[0], len(keeps), P2_POINT[1])


# ---- points ----

# The point beside a corner whose edge runs off at 45 degrees: fp along the side. Corner as on the top base, base, where it is on the map
ALONG = {('P2NE', False): 905, ('P2NE', True): 906, ('P7SW', False): 905, ('P7SW', True): 905}


def points(pf, cases):
    """1280 fp along a slanted edge are 905 fp each way, and the script says so at all four places. At one, P2's corner on the bottom base
    (lower right on the map), SC2 has 906. Only steps that fit one of the two and not the other count."""
    found, wrong = collections.defaultdict(lambda: collections.defaultdict(set)), []
    for c in cases:
        w = c.walk
        map_y = lambda y: pf.MIRROR - y if w.bottom else y
        boxes = [(pf.fp(x - 1), pf.fp(x + 1), pf.fp(map_y(pf.fp(y)) / 4096 - .5), pf.fp(map_y(pf.fp(y)) / 4096 + .5)) for i, (x, y) in enumerate(pf.PATCHES) if w.home or i != w.patch]
        for k, a in enumerate(path(pf, w)):
            at = next((n for n, x, y, side in (('P2NE', 132, 162, 1), ('P7SW', 130, 163, -1)) if a[0] == pf.fp(x) + 1280 * side and abs(a[1] - pf.fp(y)) in (905, 906)), None)
            if not k or not at: continue
            p, q, v = w.at[k], w.at[k + 1], (w.at[k][0] - w.at[k - 1][0], w.at[k][1] - w.at[k - 1][1])
            corner, side = (pf.fp(162), -1) if at == 'P2NE' else (pf.fp(163), 1)
            fits = [n for n in (905, 906) if pf.next_place(p, v, (a[0] - p[0], map_y(corner + side * n) - p[1]), q, boxes) == q]
            if len(fits) == 1: found[at, w.bottom][fits[0]].add((p, v, q))
    for at, n in ALONG.items():
        steps = {k: len(s) for k, s in found[at].items()}
        if set(steps) != {n}: wrong.append('%s on the %s base: %d fp expected, steps that decide: %s' % (at[0], 'bottom' if at[1] else 'top', n, steps))
    return wrong, 'points: 905 fp at three slanted corners, 906 at P2 on the bottom base (%d steps decide)' % sum(len(s) for f in found.values() for s in f.values())


# ---- from rest ----

FROM_REST = 4749   # different walks after SC2 sent on a worker that came with more than 80 fp per loop


def from_rest(cases):
    """Sent on by SC2 at a taken dock a worker starts from rest, however fast it came: its first step is at most 40 fp long. Up to 80 fp per
    loop braking gives a step of 40 too, so only faster ones decide. Six slow ones were read as "it still brakes for the old patch" (#931)."""
    wrong, fast = [], 0
    for c in cases:
        if c.kind != 'sc2': continue
        (x, y), (a, b) = c.walk.at[:2]
        if math.hypot(a - x, b - y) >= 40.5: wrong.append('from rest: %s loop %d, first step %.1f fp after %.1f' % (c.walk.file, c.walk.loop, math.hypot(a - x, b - y), math.hypot(*c.velocity)))
        fast += math.hypot(*c.velocity) >= 80.5
    if fast < FROM_REST: wrong.append('from rest: %d workers came faster than 80 fp per loop, %d before' % (fast, FROM_REST))
    return wrong, 'from rest: sent on by SC2, the first step is 40 fp however fast the worker came, %d of %d' % (fast - len(wrong), fast)


# ---- equal ----

EQUAL = 2   # different steps on which the point is exactly as far away as the last step was long


def equal(pf, cases):
    """The worker takes the next point when this one is NOT FARTHER away than its last step was long. Twice on record it is exactly as far, once on
    each base and at two points, and both times SC2 goes on to the next one. Until 2026-12-29 the script asked for "nearer" (#931, row 68 of
    "What does not work"). One of the two is P2's point on the bottom base, at its place in SC2 (906, ALONG above)."""
    kept, let_go = set(), set()
    for c in cases:
        w, aims = c.walk, path(pf, c.walk)
        map_y = lambda y: pf.MIRROR - y if w.bottom else y
        for k in range(1, len(aims)):
            a, p, q, v = aims[k - 1], w.at[k], w.at[k + 1], (w.at[k][0] - w.at[k - 1][0], w.at[k][1] - w.at[k - 1][1])
            if w.bottom and a == (pf.fp(132) + 1280, pf.fp(162) - 905): a = a[0], a[1] - 1
            then = next((t for t in aims[k:] if t != aims[k - 1]), None)
            if then is None or pf.square((p[0], map_y(p[1])), a) != v[0] ** 2 + v[1] ** 2: continue
            boxes = [(pf.fp(x - 1), pf.fp(x + 1), pf.fp((208 - y if w.bottom else y) - .5), pf.fp((208 - y if w.bottom else y) + .5)) for i, (x, y) in enumerate(pf.PATCHES) if w.home or i != w.patch]
            reach = lambda t: pf.next_place(p, v, (t[0] - p[0], map_y(t[1]) - p[1]), q, boxes) == q
            if reach(a) != reach(then): (kept if reach(a) else let_go).add((p, v, q))
    wrong = ['equal: SC2 keeps a point exactly as far away as the last step was long: %s' % sorted(kept)] if kept else []
    if len(let_go) != EQUAL: wrong.append('equal: %d steps let go at exactly the length of the last step, %d expected' % (len(let_go), EQUAL))
    return wrong, 'equal: exactly as far as the last step was long, SC2 lets go, %d of %d' % (len(let_go), len(let_go) + len(kept))


# ---- nexus ----

NEXUS_PUSHED = 3   # steps under one order that only the push off the nexus makes exact


def nearer_than(p, ring, limit):
    """Whether p lies nearer than limit to the closed ring, counted exactly: squared distances to each side as fractions, no tolerance."""
    from fractions import Fraction
    for (ax, ay), (bx, by) in zip(ring, ring[1:] + ring[:1]):
        ex, ey, px, py = bx - ax, by - ay, p[0] - ax, p[1] - ay
        t = min(Fraction(1), max(Fraction(0), Fraction(px * ex + py * ey, ex * ex + ey * ey)))
        if (px - t * ex) ** 2 + (py - t * ey) ** 2 < limit * limit: return True
    return False


def nexus(pf, cases):
    """On its way to a patch a worker is kept 1024 fp off the nexus as off a patch, off its four flat sides and round their ends (#935). No
    recorded worker on its way to a patch comes nearer than that, and the steps that only this push makes exact are counted. Its slanted
    sides push off nothing: no worker is on record that near one."""
    near, decided = [], set()
    for c in cases:
        w = c.walk
        if w.home: continue
        ring = [(pf.fp(x), pf.fp(208 - y if w.bottom else y)) for x, y in pf.SHAPES['N']]
        cx, cy = pf.fp(pf.NEXUS[0]), pf.fp(208 - pf.NEXUS[1] if w.bottom else pf.NEXUS[1])
        close = lambda p: max(abs(p[0] - cx), abs(p[1] - cy)) < 10240 + 1100 and abs(p[0] - cx) + abs(p[1] - cy) < 14336 + 1600
        near += ['nexus: %s loop %d worker %d at %s' % (w.file, w.loop, w.tag, p) for p in w.at if close(p) and nearer_than(p, ring, pf.CLEAR)]
        if c.kind not in ('one', 'rest'): continue
        boxes = pf.pushing(w)
        without = [b for b in boxes if len(b) == 4]
        v = (0, 0)
        for k, (x, y) in enumerate(path(pf, w)):
            p, q = w.at[k], w.at[k + 1]
            if close(p):
                to = (x - p[0], (pf.MIRROR - y if w.bottom else y) - p[1])
                if pf.next_place(p, v, to, q, boxes) == q != pf.next_place(p, v, to, q, without): decided.add((p, v, q))
            v = q[0] - p[0], q[1] - p[1]
    wrong = near[:5] + (['nexus: %d steps only the push off the nexus makes exact, %d before' % (len(decided), NEXUS_PUSHED)] if len(decided) != NEXUS_PUSHED else [])
    return wrong, 'nexus: nobody on the way to a patch comes nearer than 1024 fp to it; its push makes %d steps exact' % len(decided)


# ---- too long ----

# A push made the step longer than 720 fp. By base, in fp from the corner, rounded to a tenth: a start up to the first distance is halved,
# one from the second on is cut back. Then how many different steps are halved, and how many cut back
TOO_LONG = {False: (1025.7, 1028.2, 65, 50), True: (1028.4, 1037.3, 42, 23)}
CUT_AFTER_PUSHED = 3   # different steps cut back although the one before was pushed
NEITHER = 8   # different steps that are neither halved nor cut back


def too_long(pf, cases):
    """Fault G2c. SC2 takes the middle between start and pushed end, rounded down, or cuts the step back to 720; either way it pushes once
    more, and one of the two is right to the fp, but for the steps in NEITHER: what SC2 does there is not known. On each base the distance of
    the start from the corner parts the two, but not by one number: 1028.2 is cut on the top base, 1028.4 halved on the bottom one. So it is
    a finding and no rule. That the step before was pushed decides nothing: until the walks home were counted too (#931) every such worker
    stood within 1026 fp of the corner, and all were halved; three that come home from P5 stand farther off and are cut back."""
    corners = {b: [(pf.fp(x + a), pf.fp(208 - y - c if b else y + c)) for x, y in pf.PATCHES for a in (-1, 1) for c in (-.5, .5)] for b in (False, True)}
    seen, neither, half = {}, set(), pf.PARTS['half']
    for c in cases:
        w = c.walk
        v = [(q[0] - p[0], q[1] - p[1]) for p, q in zip(w.at, w.at[1:])]
        near = {k: min(math.dist(w.at[k], z) for z in corners[w.bottom]) for k in range(1, len(v)) if v[k - 1][0] ** 2 + v[k - 1][1] ** 2 > 600 ** 2}
        if not any(d < 1200 for d in near.values()): continue
        boxes = [(pf.fp(x - 1), pf.fp(x + 1), pf.fp((208 - y if w.bottom else y) - .5), pf.fp((208 - y if w.bottom else y) + .5)) for i, (x, y) in enumerate(pf.PATCHES) if w.home or i != w.patch]
        aims = [(x, pf.MIRROR - y if w.bottom else y) for x, y in path(pf, w)]

        def end(k, how, boxes):
            pf.PARTS['half'] = how
            return pf.next_place(w.at[k], v[k - 1] if k else (0, 0), (aims[k][0] - w.at[k][0], aims[k][1] - w.at[k][1]), w.at[k + 1], boxes)
        for k, d in near.items():
            if d >= 1200: continue
            halved, cut = end(k, 1, boxes), end(k, 2, boxes)
            if halved == cut: continue
            if w.at[k + 1] not in (halved, cut):
                neither.add((w.at[k], v[k - 1], w.at[k + 1]))
                continue
            pushed = any(end(k - 1, how, boxes) == w.at[k] != end(k - 1, how, []) for how in (1, 2))
            seen[w.at[k], v[k - 1], w.at[k + 1]] = w.bottom, w.at[k + 1] == halved, pushed, round(d, 1)
    pf.PARTS['half'], wrong = half, []
    for bottom, expected in TOO_LONG.items():
        halved, cut = ([s[3] for s in seen.values() if s[:2] == (bottom, h)] for h in (True, False))
        found = max(halved, default=0), min(cut, default=0), len(halved), len(cut)
        if found != expected: wrong.append('a step too long by a push, %s base: halved up to %s fp from the corner, cut from %s on, %d and %d steps; expected %s' % ('bottom' if bottom else 'top', *found, expected))
    pushed = sum(p and not h for _, h, p, _ in seen.values())
    if pushed != CUT_AFTER_PUSHED: wrong.append('%d steps after a pushed one are cut back, %d expected' % (pushed, CUT_AFTER_PUSHED))
    if len(neither) != NEITHER: wrong.append('%d steps too long by a push are neither halved nor cut back, %d expected: %s' % (len(neither), NEITHER, sorted(neither)))
    n = [sum(e[i] for e in TOO_LONG.values()) for i in (2, 3)]
    return wrong, 'too long: %d halved, %d cut back, parted on each base by how far from the corner the step starts; %d cut back after a pushed step; %d are neither' % (*n, CUT_AFTER_PUSHED, NEITHER)


# ---- faults ----

# name, what is wrong, state, and which walks: f(way, point the script steers for on the first wrong loop, wrong loops, does "cut back" make it right)
small = lambda wrong: max(max(abs(x), abs(y)) for _, x, y in wrong) <= 2
FAULTS = [
    ('G2c', 'a step that is too long: cut back to 720 or halved', 'set aside', lambda way, at, wrong, cut, bottom: cut),
    ('G1', 'which way round a patch', 'set aside', lambda way, at, wrong, cut, bottom: way in ('P0 to P3', 'P1 to P6') or way in ('P4 to P6', 'P5 to P6', 'P7 to P6') and at.startswith('P2SW(-1263') or way == 'P2 to P6' and wrong[0][0] <= 3
     or way == 'P7 to P6' and at.startswith('P2NW(') or way in ('P6 to P4', 'P6 to P5', 'P7 to P4') and len(wrong) > 2
     or way == 'to P3' and at.startswith(('P7SW(', 'P7SE('))),
    ('P', "P4's corner point is let go of before the worker is there", 'set aside', lambda way, at, wrong, cut, bottom: at.startswith(('P4SW(', 'P4NE('))),
    ('S', 'out of P3: down round P0 or over P3, as G1', 'set aside', lambda way, at, wrong, cut, bottom: way in ('P3 to P7', 'P3 to P6')),
    ('1 fp', "P2's corner point on the bottom base lies 906 fp along, not 905; home from P6 SC2 so lets go of it a loop earlier", 'set aside',
     lambda way, at, wrong, cut, bottom: len(wrong) == 1 and (small(wrong) or bottom and way == 'home from P6' and at == 'P2NE(1280,-905)')),
    ('K', "P3 to P4 from the right side of P3: which way round P5, as G1", 'set aside', lambda way, at, wrong, cut, bottom: way == 'P3 to P4'),
    ('P0 side', "P3 to P0: goes in by P0's right side, which the rule shuts; the same rule is right at P5 and P7", 'set aside', lambda way, at, wrong, cut, bottom: way == 'P3 to P0'),
    ('P2 point', "P2 to P1 and P6: P2's upper left corner point is let go of early, as P's, from 670 fp on", 'set aside', lambda way, at, wrong, cut, bottom: way in ('P2 to P1', 'P2 to P6') and at.startswith('P2NW(') and len(wrong) == 1),
    ('P6 point', "P1 to P2: the script lets go of P6's upper right corner point one loop before SC2 does; the only walk that shows it", 'open', lambda way, at, wrong, cut, bottom: way == 'P1 to P2' and len(wrong) == 2),
    ('P7 top', "home from P4: just inside P7's upper right corner SC2 pushes the worker straight up, the script off the right side first; ten loops later G2c", 'open',
     lambda way, at, wrong, cut, bottom: way == 'home from P4' and at.startswith('P7NE(')),
    ('P0 gap', "to P5 on the bottom base: halfway along the straight way SC2 turns for P0's lower corner, two walks at one place; on the top base the same starts go straight", 'open',
     lambda way, at, wrong, cut, bottom: bottom and way == 'to P5' and at == 'target'),
    ('nexus side', "to P0 from a start close to the nexus: SC2 steers for the nexus's corner point (1280, -210), which the script's path leaves out", 'open',
     lambda way, at, wrong, cut, bottom: way == 'to P0' and at.startswith('NEn(1263')),
    ('new', 'not looked into yet', 'open', lambda way, at, wrong, cut, bottom: True)]


def fault(*a): return next(name for name, _, _, is_it in FAULTS if is_it(*a))
