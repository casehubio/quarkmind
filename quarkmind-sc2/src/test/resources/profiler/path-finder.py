#!/usr/bin/env python3
"""
SC2's path finder (#916), the same as PathFinder.java in the game: ideas are tried here first. It is checked against every
walk under one order recorded without an opponent (walks sent on to another patch: sent-on-walks.py, compare-walks.py). On each
loop it stands where SC2 stood, says what to steer for, takes SC2's step and compares, in whole fp.

  python3 path-finder.py                    all walks: how many differ, and where
  python3 path-finder.py near=1000 ...      the same with one part changed (see PARTS)
  python3 path-finder.py --ablate           every part switched off or changed, one at a time

The path (Net.route), one way for every search, on the way out and on the way home:
  1. Triangles between the corners of all footprints and of the ground's edge, whose inner corners are cut at 45 degrees, one tile
     along each wall. The target can be walked through, everything else not. Two things about the target: its corners that lie on the
     side of a patch SC2 made earlier are left out, and a triangle whose middle lies exactly on its side cannot be walked through.
     So nobody enters P7 or P5 by the side that stands against P4, but P6 by the gap between P1 and P2.
     Where four or more corners lie on one circle, the mesh is cut as if it was built corner by corner: a new corner on the circle of
     a triangle leaves it as it is. Footprints in the order SC2 made them, corners in the order of its FootprintData.xml.
  2. A* through the triangles to the one that holds the target's centre (the right one when it lies on an upright edge: P4, P6),
     from edge to edge by the nearest point, then pulled tight (funnel). Every edge is shortened by 1280 fp
     at a footprint's corner, the target's too. So the place where the target is entered can be a point, and it is one like any
     other. Only the points of the finished path are pushed off the footprints that are in the way.
  3. Points nearer than 1024 fp to the worker, or to the point before, are left out; not the one the worker is on its way to, unless
     it is the last. "The last point" is the last one after this step.
  4. From the worker on, a point goes when its neighbours see each other: the line passes every footprint at 1024 fp,
     and the target's corners too, except for the place of entry, which lies at such a corner.
Walking (follow), on each loop:
  - the point steered for is not farther than the last step was long: the worker is there, take the next one
  - if not, it is the last point of the path (before step 4), and the line to the target is clear: go there
  - the line to what it steers for now is blocked: search again, unless that gives the same way, only without this point
  - it is the last point, not just taken, and nearer than 1024 fp: search again
The step (next_place): pushed off the footprints. No push, but longer than the top step, 720 fp, if only by rounding: cut back to 720
(unit vector times 720, rounded down on the map's axes). Made longer than that by the push: half of it, pushed off again.
The next step starts from 720 at most, also when SC2's last one was longer.
All numbers are whole fp. Coordinates are those of the top base; walks on the bottom base are mirrored, except where SC2's rounding depends on it.
"""
import collections, glob, heapq, itertools, json, math, multiprocessing as mp, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
RADIUS, CLEAR, MIRROR = 1280, 1024, 208 * 4096
PARTS = dict(near=1024, keep=1, chain=1, smooth='forward', research=1, arrive=1, entry=1, late=1, own=1, sides=1, stay=1, half=1, cut=1, cap=1, slant=1, made=1, middle=1, order=1, one=1, nexus=1, rounding='map')
ABLATE = [dict(smooth='none'), dict(smooth='back'), dict(research=0), dict(arrive=0), dict(near=1000), dict(near=1060), dict(keep=0), dict(chain=0),
          dict(entry=0), dict(late=0), dict(own=0), dict(sides=0), dict(stay=0), dict(half=0), dict(cut=0), dict(cap=0), dict(slant=0), dict(made=0), dict(middle=0), dict(order=0), dict(one=0), dict(nexus=0), dict(rounding='away')]

fp = lambda v: round(v * 4096)
PATCHES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]
NEXUS = (124.5, 159.5)
NAMES = {4: ['SW', 'SE', 'NE', 'NW'], 8: ['Sw', 'Se', 'Es', 'En', 'Ne', 'Nw', 'Wn', 'Ws']}
SHAPES = {'P%d' % i: [(x - 1, y - .5), (x + 1, y - .5), (x + 1, y + .5), (x - 1, y + .5)] for i, (x, y) in enumerate(PATCHES)}
# the order in which SC2 made patches, geysers and nexus (their unit numbers), the same in every recording of a base: False top, True bottom
MADE = {False: 'P3 P2 P4 P1 G0 P6 P7 P5 G1 P0 N'.split(), True: 'P3 P1 P0 P4 G0 P5 P2 P6 G1 P7 N'.split()}
SHAPES['N'] = [(NEXUS[0] + a, NEXUS[1] + b) for a, b in ((-1, -2.5), (1, -2.5), (2.5, -1), (2.5, 1), (1, 2.5), (-1, 2.5), (-2.5, 1), (-2.5, -1))]
# FootprintGeyserRounded as in void.xml, which replaces the square of liberty.xml: a square of 2 x 2 with a slanted ear on each corner
# the corners in the order of FootprintData.xml (Shape/Offsets), as seen on the map
OFFSETS = {'P': [(-1, -.5), (-1, .5), (1, .5), (1, -.5)], 'N': [(-1, -2.5), (-2.5, -1), (-2.5, 1), (-1, 2.5), (1, 2.5), (2.5, 1), (2.5, -1), (1, -2.5)],
           'G': [(-.5, -1), (.5, -1), (-.5, 1), (.5, 1), (-1, -.5), (-1, .5), (1, -.5), (1, .5), (-1.25, .75), (-.75, 1.25), (-1.25, -.75),
                 (.75, 1.25), (-.75, -1.25), (1.25, .75), (.75, -1.25), (1.25, -.75)]}
GEYSER = [(.5, -1), (.75, -1.25), (1.25, -.75), (1, -.5), (1, .5), (1.25, .75), (.75, 1.25), (.5, 1),
          (-.5, 1), (-.75, 1.25), (-1.25, .75), (-1, .5), (-1, -.5), (-1.25, -.75), (-.75, -1.25), (-.5, -1)]
NAMES[16] = ['.%d' % _i for _i in range(16)]
for _i, (_x, _y) in enumerate([(121.5, 166.5), (131.5, 156.5)]): SHAPES['G%d' % _i] = [(_x + a, _y + b) for a, b in GEYSER]
SHAPES = {k: [(fp(a), fp(b)) for a, b in v] for k, v in SHAPES.items()}
CORNERS = collections.defaultdict(list)
for _k, _v in SHAPES.items():
    for _p, _n in zip(_v, NAMES[len(_v)]): CORNERS[_p].append(_k + _n)

sign = lambda v: (v > 0) - (v < 0)
orient = lambda a, b, c: (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
cut = lambda a, b: abs(a) // b * sign(a)
ring = lambda s: zip(s, s[1:] + s[:1])
square = lambda a, b: (a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2
far_off = lambda a, b: math.isqrt(square(a, b))   # whole fp, rounded down


def on(a, b, p):
    return orient(a, b, p) == 0 and min(a[0], b[0]) <= p[0] <= max(a[0], b[0]) and min(a[1], b[1]) <= p[1] <= max(a[1], b[1])


def cross(a, b, c, d):
    return sign(orient(a, b, c)) * sign(orient(a, b, d)) < 0 and sign(orient(c, d, a)) * sign(orient(c, d, b)) < 0


# ---- SC2's step and push (VelocityBlend, ClearancePush) ----

def inverse(n):
    s = math.isqrt(n).bit_length() - 15
    return s, math.isqrt((1 << (62 + 2 * s)) // n)


def normalise(x, y):
    n = x * x + y * y
    if n == 0: return 0, 0
    s, q = inverse(n)
    out = []
    for c in (x, y):
        t, p = c >> s if s >= 0 else c << -s, 0
        for b in range(18):
            if q >> b & 1:
                k = 0 if b > 16 else (16 - b) // 2
                p += (t >> k) << (k + b)
        out.append((p + (1 << 18)) >> 19)
    return tuple(out)


def length(x, y):
    n = x * x + y * y
    if n == 0: return 0
    s, q = inverse(n)
    return (n * q + (1 << (30 + s))) >> (31 + s)


def step(v, to, op):
    speed = max(40, min(720, (min(720, length(*v)) if PARTS['cap'] else length(*v)) + op * 40))
    d = normalise(*to)
    if v == (0, 0) or length(*to) - speed <= 1536: u = d   # near the point a slow worker turns at once too
    else: u = (0, 0) if v[0] ** 2 + v[1] ** 2 < 4096 else normalise(*v)
    w = normalise(16 * d[0] + 15 * u[0], 16 * d[1] + 15 * u[1])
    return cut(w[0] * speed, 4096), cut(w[1] * speed, 4096)


def moved_out(x, y, distance):
    far = lambda x, y: x * x + y * y >= distance * distance
    if far(x, y): return x, y
    near, out = (x, y), (2 * x, 2 * y)
    while not far(*out): out = (2 * out[0], 2 * out[1])
    while True:
        mid = (near[0] + out[0]) >> 1, (near[1] + out[1]) >> 1
        if mid == (out if far(*mid) else near): return out
        if far(*mid): out = mid
        else: near = mid


def pushed(p, box, far=CLEAR):
    x0, x1, y0, y1 = box
    dx, dy = 2 * p[0] - x0 - x1, 2 * p[1] - y0 - y1
    ox, oy = max(0, x0 - p[0], p[0] - x1), max(0, y0 - p[1], p[1] - y1)
    if (ox, oy) == (0, 0) or ox * ox + oy * oy >= far * far: return p
    o = (0, far) if ox == 0 else (far, 0) if oy == 0 else moved_out(ox, oy, far)
    return p[0] + sign(dx) * (o[0] - ox), p[1] + sign(dy) * (o[1] - oy)


def kept_off(p, box):
    """A worker's place after the push: off one side after the other, once round the footprint on the map, bottom, right, top, left.
    The lower left corner, where the round begins and ends, belongs to the left side: the bottom one does not push there."""
    x0, x1, y0, y1 = box
    if not PARTS['sides'] or x0 < p[0] < x1 and y0 < p[1] < y1: return pushed(p, box)
    if p[0] >= x0: p = pushed(p, (x0, x1, y0, y0))
    for side in ((x1, x1, y0, y1), (x0, x1, y1, y1), (x0, x0, y0, y1)): p = pushed(p, side)
    return p


# ---- the mesh ----

def ground():
    """The outline of the ground round the base in whole tiles, ground on the left, from the pathing grid SC2 gave us.
    The ground is the same for both bases, mirrored."""
    with open(os.path.join(HERE, '..', 'terrain', 'Torches AIE.pathgrid'), 'rb') as f: data = f.read()
    width = int.from_bytes(data[:4], 'big')
    walkable = lambda x, y: data[8 + (y * width + x >> 3)] & 0x80 >> (y * width + x & 7)
    built = lambda x, y: any(all(min(c) <= fp(p + .5) <= max(c) for p, c in zip((x, y), zip(*s))) for s in SHAPES.values())
    tiles, todo = set(), [(128, 155)]
    while todo:
        x, y = todo.pop()
        if (x, y) in tiles or not (100 <= x < 140 and 146 <= y < 176) or not (walkable(x, y) or built(x, y)): continue
        tiles.add((x, y))
        todo += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    sides = {}
    for x, y in tiles:
        for a, b, beyond in (((x, y), (x + 1, y), (x, y - 1)), ((x + 1, y), (x + 1, y + 1), (x + 1, y)),
                             ((x + 1, y + 1), (x, y + 1), (x, y + 1)), ((x, y + 1), (x, y), (x - 1, y))):
            if beyond not in tiles: sides[a] = b
    line = [min(sides)]
    while sides[line[-1]] != line[0]: line.append(sides[line[-1]])
    assert len(line) == len(sides), 'the ground has more than one outline'
    bends = lambda line: [p for a, p, b in zip(line[-1:] + line, line, line[1:] + line[:1]) if orient(a, p, b)]
    if not PARTS['slant']: return bends(line)
    # an inner corner is cut at 45 degrees, one tile along each wall; line has a place on every tile, so these are its neighbours
    return bends([p for a, p, b in zip(line[-1:] + line, line, line[1:] + line[:1]) if orient(a, p, b) >= 0])


def left_out(bottom, patch):
    """The corners of the target that lie on the side of a patch made earlier."""
    earlier = MADE[bottom][:MADE[bottom].index('P%d' % patch)]
    return [c for c in SHAPES['P%d' % patch] if any(on(a, b, c) for k in earlier for a, b in ring(SHAPES[k]))]


def ranks(bottom):
    """When each corner came into the mesh: footprint by footprint, then the ground's edge, clockwise on the map (that it comes after P3
    and runs clockwise is read off from one place on each base; where it starts decides nothing)."""
    line = [(fp(x), fp(y)) for x, y in ground()][::1 if bottom else -1]
    middle = lambda k: [(min(c) + max(c)) // 2 for c in zip(*SHAPES[k])]
    corners = [(middle(k)[0] + fp(x), middle(k)[1] + fp(-y if bottom else y)) for k in MADE[bottom] for x, y in OFFSETS[k[0]]]
    assert set(corners) == {c for s in SHAPES.values() for c in s}
    return {c: i for i, c in reversed(list(enumerate(corners + line)))}


def triangles(bottom, without=()):
    """Constrained Delaunay triangles, whole numbers, grown from edge to edge.
    Four or more corners on one circle: the one that came last is cut off first, so an edge that was there already stays.
    without: corners that are left out."""
    q = 1024
    outline = [(4 * x, 4 * y) for x, y in ground()]
    shapes = [[(x // q, y // q) for x, y in v] for v in SHAPES.values()] + [outline]
    corners = sorted({p for s in shapes for p in s} - {(x // q, y // q) for x, y in without})
    # a corner counts as if it lay a trace outside its circle, the later it came the more, and far more than all before it
    late, tilt = {(x // q, y // q): i for (x, y), i in ranks(bottom).items()}, -1 if bottom else 1
    n = 1 << len(late) + 64
    lift = lambda p: n * (p[0] ** 2 + p[1] ** 2) + ((1 << late[p]) if PARTS['order'] else tilt * p[0] * p[1])
    sides = set()
    for s in shapes:
        for a, b in ring(s):
            t = [p for p in corners if on(a, b, p)]
            sides |= set(zip(t, t[1:]))
    seen = {}

    def sees(a, b):
        e = min(a, b), max(a, b)
        if e not in seen:
            seen[e] = e in sides or not (any(cross(a, b, c, d) for c, d in sides) or any(p not in e and on(a, b, p) for p in corners))
        return seen[e]

    def in_circle(a, b, c, d):
        m = [(p[0] - d[0], p[1] - d[1], lift(p) - lift(d) - 2 * n * (d[0] * (p[0] - d[0]) + d[1] * (p[1] - d[1]))) for p in (a, b, c)]
        return (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
                + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])) > 0
    found, done, todo = [], set(), [tuple(outline[:2])]
    while todo:
        a, b = todo.pop()
        if (a, b) in done: continue
        done.add((a, b))
        best = None
        for c in corners:
            if orient(a, b, c) > 0 and (best is None or in_circle(a, b, best, c)) and sees(a, c) and sees(b, c): best = c
        if best is None: continue   # beyond the outline
        found.append(tuple((x * q, y * q) for x, y in (a, b, best)))
        done |= {(b, best), (best, a)}
        todo += [e for e in ((b, a), (best, b), (a, best)) if not any(on(c, d, e[0]) and on(c, d, e[1]) for c, d in ring(outline))]
    return found


def owner(t):
    """The footprint a triangle belongs to: its middle lies inside, that is, an odd number of sides lies to the right of it."""
    m = (sum(p[0] for p in t), sum(p[1] for p in t))
    right = lambda a, b: (3 * a[1] > m[1]) != (3 * b[1] > m[1]) and (orient((3 * a[0], 3 * a[1]), (3 * b[0], 3 * b[1]), m) > 0) == (b[1] > a[1])
    return next((k for k, s in SHAPES.items() if sum(right(a, b) for a, b in ring(s)) % 2), None)


def middle_on_side(t, shape):
    m = sum(p[0] for p in t), sum(p[1] for p in t)
    return any(on((3 * a[0], 3 * a[1]), (3 * b[0], 3 * b[1]), m) for a, b in ring(shape))


def corner_point(shape, c, to, left, bottom):
    """The end of the mesh edge from corner c, 1280 fp along the edge, and the same pushed out to 1280 fp from the footprint, as a
    worker is pushed out to 1024. SC2 takes the direction from the left end of the edge to the right one, as the worker crosses it, times
    1280, and rounds down on the map's axes: left end plus that, right end minus that."""
    i, dx, dy = shape.index(c), to[0] - c[0], to[1] - c[1]
    s = 1 if left != bottom else -1   # walks on the bottom base are mirrored here, so left and right have changed places
    along = normalise(s * dx, -s * dy if bottom else s * dy)
    ox, oy = [abs(u * RADIUS >> 12) if PARTS['rounding'] == 'map' else (abs(u) * RADIUS + 4095) // 4096 for u in along]
    # the nearest part of the footprint: the side the edge runs back along, or else the corner itself
    n = next((n for n in (shape[(i + 1) % len(shape)], shape[i - 1]) if dx * (n[0] - c[0]) + dy * (n[1] - c[1]) > 0), c)
    sx, sy = n[0] - c[0], n[1] - c[1]
    if sx and sy:   # slanted nexus side, not recorded: 1280 fp from the side, or along it when the edge is the side
        area = abs(dx * sy - dy * sx)
        if area: ox, oy = [math.isqrt((abs(v) * RADIUS) ** 2 * (sx * sx + sy * sy) // area ** 2) for v in (dx, dy)]
        p = c[0] + sign(dx) * ox, c[1] + sign(dy) * oy
        return p, p
    p = c[0] + sign(dx) * ox, c[1] + sign(dy) * oy
    return p, pushed(p, (min(c[0], n[0]), max(c[0], n[0]), min(c[1], n[1]), max(c[1], n[1])), RADIUS)


def nearest(p, a, b):
    """The place on a to b nearest to p, to the nearest fp."""
    dx, dy = b[0] - a[0], b[1] - a[1]
    n = dx * dx + dy * dy
    t = max(0, min(n, (p[0] - a[0]) * dx + (p[1] - a[1]) * dy))
    return a[0] + (2 * t * dx + n) // (2 * n), a[1] + (2 * t * dy + n) // (2 * n)


def passes_within(p, a, b, far):
    """Whether the stretch from a to b comes nearer to p than far."""
    dx, dy = b[0] - a[0], b[1] - a[1]
    t = (p[0] - a[0]) * dx + (p[1] - a[1]) * dy
    if t <= 0: return square(a, p) < far * far
    if t >= dx * dx + dy * dy: return square(b, p) < far * far
    return orient(a, b, p) ** 2 < far * far * (dx * dx + dy * dy)


def funnel(start, gates, goal):
    path, apex, left, right, li, ri, i, gates = [], start, start, start, -1, -1, 0, gates + ((goal, goal),)
    while i < len(gates):
        l, r = gates[i]
        if right == apex or orient(apex, right, r) >= 0:
            if right == apex or left == apex or orient(apex, left, r) < 0: right, ri = r, i
            else:
                path.append(left)
                apex, i = left, li + 1
                right, ri = apex, li
                continue
        if left == apex or orient(apex, left, l) <= 0:
            if left == apex or right == apex or orient(apex, right, l) > 0: left, li = l, i
            else:
                path.append(right)
                apex, i = right, ri + 1
                left, li = apex, ri
                continue
        i += 1
    return [p for p, _ in itertools.groupby(path)]


# ---- a clear line (SimulatedWorker#cornerTooClose and #passesTooClose) ----

def corner_near(p, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    along = (p[0] - a[0]) * dx + (p[1] - a[1]) * dy
    if along <= 0 or along >= dx * dx + dy * dy: return False
    u, side = normalise(dx, dy), 1 if orient(a, b, p) > 0 else -1
    sx, sy = -side * (u[1] * CLEAR >> 12), side * (u[0] * CLEAR >> 12)
    return side * orient((a[0] + sx, a[1] + sy), (b[0] + sx, b[1] + sy), p) <= 0


def blocks(a, b, shape):
    turns = {sign(orient(p, q, b)) for p, q in ring(shape)}
    if not {1, -1} <= turns: return True
    return any(corner_near(b, p, q) or square(b, p) <= CLEAR * CLEAR or corner_near(p, a, b) or cross(a, b, p, q) for p, q in ring(shape))


class Net:
    """The mesh for one destination."""

    def __init__(self, bottom, home, patch):
        self.bottom, self.home = bottom, home
        goal = 'N' if home else 'P%d' % patch
        self.target = tuple(fp(v) for v in (NEXUS if home else PATCHES[patch]))
        self.closed, self.goal = [k for k in SHAPES if k != goal], SHAPES[goal]
        self.out = {}   # the end of a shortened edge, and where it lies once pushed off the footprint
        # where the target can be entered at the end of a side; the same for a nexus and a patch
        self.entries = {self.end(p, q, left) for a, b in ring(self.goal) for p, q in ((a, b), (b, a)) for left in (True, False)} if PARTS['entry'] else set()
        mirror = lambda s: [(x, MIRROR - y) for x, y in s][::-1] if bottom else s
        self.walls = [mirror(SHAPES[k]) for k in self.closed if k[0] != 'G']   # no recorded line passes a geyser
        cells = [(t, owner(t)) for t in triangles(bottom, left_out(bottom, patch) if PARTS['made'] and not home else ())]
        if PARTS['middle'] and not home: cells = [(t, o) for t, o in cells if not middle_on_side(t, self.goal)]
        cells = [(t, o) for t, o in cells if o is None or o == goal != 'N'] + ([(tuple(SHAPES['N']), 'N')] if home else [])
        self.cells = [c for c, _ in cells]
        edges = {e: i for i, c in enumerate(self.cells) for e in ring(c)}
        self.next = collections.defaultdict(list)
        for (a, b), i in edges.items():
            if (b, a) not in edges: continue
            right, left = self.end(a, b, False), self.end(b, a, True)
            if (left[0] - right[0]) * (b[0] - a[0]) + (left[1] - right[1]) * (b[1] - a[1]) > 0:
                self.next[i].append((edges[(b, a)], left, right))
        self.goals = {i for i, c in enumerate(self.cells) if self.inside(c, self.target)}
        if PARTS['one']: self.goals = {max(self.goals, key=lambda i: sum(p[0] for p in self.cells[i]))}   # on an upright edge: the right one
        self.known = {}

    @staticmethod
    def inside(cell, p): return all(orient(a, b, p) >= 0 for a, b in ring(cell))

    def end(self, a, b, left):
        points = [corner_point(SHAPES[k], a, b, left, self.bottom) for k in self.closed if a in SHAPES[k]]
        if a in self.goal and PARTS['entry']: points.append(corner_point(self.goal, a, b, left, self.bottom)[:1] * 2)   # not in the way: no push
        p, out = max(points, key=lambda z: square(z[0], a), default=(a, a))
        if not PARTS['late']: return out
        self.out[p] = out
        return p

    def search(self, pos):
        if pos in self.known: return self.known[pos]
        count, found = itertools.count(), []
        heap = [(0, next(count), i, (), pos, 0) for i, c in enumerate(self.cells) if self.inside(c, pos)]
        done = set()
        while heap:   # A*: to the nearest point of the next edge; of all ways to a triangle the one that comes up first counts
            _, _, i, gates, at, gone = heapq.heappop(heap)
            if i in done: continue
            done.add(i)
            if i in self.goals:
                found = funnel(pos, gates, self.target)
                break
            for k, left, right in self.next[i]:
                if k in done: continue
                to = nearest(at, left, right)
                far = gone + far_off(at, to)
                heapq.heappush(heap, (far + far_off(to, self.target), next(count), k, gates + ((left, right),), to, far))
        found = [self.out.get(p, p) for p in found if p != self.target]   # only now off the footprints
        self.known[pos] = found = [p for p, _ in itertools.groupby(found)]
        return found

    def clear(self, a, b):
        if self.bottom: a, b = (a[0], MIRROR - a[1]), (b[0], MIRROR - b[1])
        return not any(blocks(a, b, w) for w in self.walls)

    def route(self, pos, to=None):
        """The points still to be passed, and the last point of the path before smoothing."""
        way = list(self.search(pos))   # a copy: points are taken out below
        near = lambda p, q: length(p[0] - q[0], p[1] - q[1]) < PARTS['near']

        def thin(way):
            out = way[:1]
            for p in way[1:]:
                if not PARTS['chain'] or not near(p, out[-1]): out.append(p)
            return out
        if not PARTS['keep'] or not way or way[0] != to or len(thin(way)) == 1:
            way = list(itertools.dropwhile(lambda p: near(p, pos), way))
        way = thin(way)
        last = way[-1] if way else None
        if PARTS['smooth'] == 'none': return way, last
        i = 0 if PARTS['smooth'] == 'forward' else len(way) - 1
        while 0 <= i < len(way):
            sees = self.clear if way[i] in self.entries else self.sees   # it lies at the target's own corner, so that one does not count
            gone = sees(way[i - 1] if i else pos, way[i + 1] if i + 1 < len(way) else self.target)
            if gone: way.pop(i)
            if PARTS['smooth'] != 'forward': i -= 1
            elif not gone: i += 1
        return [] if PARTS['own'] and way and way[0] == last and self.clear(pos, self.target) else way, last

    def sees(self, a, b):
        """As clear, but the target's own corners count as well."""
        own = PARTS['own'] and b == self.target and a != b and any(passes_within(c, a, b, CLEAR) for c in self.goal)
        return not own and self.clear(a, b)

    def same_way(self, pos, way):
        """Does a new search only leave out points that are still to come? Then the worker stays on its path: a point that is not the
        last is let go of on arrival, not before."""
        new, _ = self.route(pos, self.aim(way))
        return PARTS['stay'] and new and new[0] in way[1:]

    def aim(self, way):
        """What the worker steers for: the next point, or the target's centre."""
        return way[0] if way else self.target


NETS = {}


def net(bottom, home, patch):
    key = bottom, home, -1 if home else patch
    if key not in NETS: NETS[key] = Net(*key)
    return NETS[key]


# ---- the recordings ----

Walk = collections.namedtuple('Walk', 'file tag loop bottom home patch first workers at ended', defaults=(True,))   # ended: False when the recording breaks off on the way


def moved(r, i): return r[i][1:3] != r[i - 1][1:3]


def begins(r, i): return i == 0 or r[i][0] != r[i - 1][0] + 1   # the first row of a worker, or the first after a gap in the recording


def starts(r, i):
    if r[i + 1][0] != r[i][0] + 1 or not moved(r, i + 1): return False
    if i == 0: return rounded_length((r[1][1] - r[0][1], r[1][2] - r[0][2])) <= 40
    return r[i][0] == r[i - 1][0] + 1 and (not moved(r, i) or r[i + 1][3] != r[i][3])


def read(path):
    """The walks of one file, as RecordedWalks#read finds them, and how many it leaves out, by reason."""
    whole_file, left = lambda why: ([], collections.Counter({'whole file: ' + why: 1})), collections.Counter()
    with open(path) as f: root = json.load(f)
    rows = root.get('observations') if isinstance(root, dict) else None
    if not rows or 'carrying' not in rows[0] or 'tag' not in rows[0]: return whole_file('no row for each worker and loop')
    if not root.get('opponentRemoved'): return whole_file('a live enemy')   # it changes our workers' ways: such a recording proves nothing
    file = re.sub(r'(-run1)?\.json$', '', os.path.basename(path))
    bottom, on_map, workers = rows[len(rows) // 2]['y'] < 104, collections.Counter(), collections.defaultdict(list)
    for o in rows:
        on_map[o['gameLoop']] += 1
        workers[o['tag']].append((o['gameLoop'], fp(o['x']), fp(o['y']), o['carrying'], o.get('orderTargetTag') or 0))
    orders, patch_of = any(r[4] for w in workers.values() for r in w), {}
    for tag, v in (root.get('patchPositions') or {}).items():
        x, y = (v[0], v[1]) if isinstance(v, list) else (v['x'], v['y'])
        if (x, 208 - y if bottom else y) in PATCHES: patch_of[int(tag)] = PATCHES.index((x, 208 - y if bottom else y))
    if not orders and len(workers) > 1: return whole_file('several workers, no orders')
    told = root.get('targetPatchIndex', -1) if not orders else -1
    out = []
    for tag, r in workers.items():
        i = 0
        while i < len(r) - 1:
            if not starts(r, i):
                if begins(r, i) and r[i + 1][0] == r[i][0] + 1 and moved(r, i + 1):   # where it set off is not on record, so neither is its path
                    j = i + 1
                    while j + 1 < len(r) and r[j + 1][0] == r[j][0] + 1 and moved(r, j + 1) and r[j + 1][3] == r[i + 1][3]: j += 1
                    left[('home: ' if r[i + 1][3] else 'out: ') + ('under 8 loops' if j - i < 8 else 'under way on the first row')] += 1
                i += 1
                continue
            j, carrying, patch = i + 1, r[i + 1][3], -1
            # it ends on the last loop before the worker stands still or its cargo changes, before its order names another patch (from the second
            # loop on; sent-on-walks.py goes on from there), or where the recording breaks off
            while (j + 1 < len(r) and r[j + 1][0] == r[j][0] + 1 and moved(r, j + 1) and r[j + 1][3] == carrying
                   and (carrying or j < i + 2 or r[j + 1][4] == r[j][4])): j += 1
            if carrying: patch = mined(r, i, orders, patch_of, told)
            else: patch = patch_of.get(r[j][4], -1) if orders else told
            first = patch if carrying or not orders else patch_of.get(r[i + 1][4], -1)
            goes_on = j + 1 < len(r) and r[j + 1][0] == r[j][0] + 1
            why = ('stops with its cargo' if carrying and goes_on and r[j + 1][3] else 'no patch on record' if patch < 0 or first < 0
                   else 'under 8 loops' if j - i < 8 else None)
            if why: left[('home: ' if carrying else 'out: ') + why] += 1
            else:
                out.append(Walk(file, tag, r[i][0], bottom, carrying, patch, first, max(on_map[q[0]] for q in r[i:j + 1]),
                                tuple(q[1:3] for q in r[i:j + 1]), goes_on))
            i = j
    return out, left


def mined(r, i, orders, patch_of, told):
    """The patch the cargo on row i came from: the one the order named on the last loop without cargo. Not the one the worker walked to:
    SC2 can have sent it on since, also without a step, when it stands at the next patch already (P3 to P0, P6 to P2). -1: not on record."""
    while i >= 0 and r[i][3]: i -= 1
    if i < 0 or r[i + 1][0] != r[i][0] + 1: return -1
    return patch_of.get(r[i][4], -1) if orders else told


HELD = os.path.join(HERE, 'path-finder-recordings.txt')
LEFT_OUT = collections.Counter()   # what recorded_walks did not take, by reason. A walk recorded twice counts twice here


def recordings():
    """The files to read: this folder, and of noenemy/ those held in path-finder-recordings.txt, so that a recording session that is
    still writing there changes nothing. compare-walks.py --pin adds what has been committed since."""
    held = []
    if os.path.exists(HELD):
        with open(HELD) as f: held = [os.path.join(HERE, l.strip()) for l in f if l.strip() and l[0] != '#']
    return sorted(p for p in glob.glob(os.path.join(HERE, '*.json')) if not os.path.basename(p).startswith('em-')) + held


def recorded_walks(pool):
    got, different = pool.map(read, recordings(), chunksize=4), {}
    LEFT_OUT.clear()
    for _, left in got: LEFT_OUT.update(left)
    found = sorted((w for ws, _ in got for w in ws), key=lambda w: (w.workers, w.file, w.tag, w.loop))
    for w in found: different.setdefault((w.bottom, w.home, w.patch, w.at), w)
    # a walk the end of a recording cut off counts only when no longer one begins the same way: it says nothing that one does not
    same_start = collections.defaultdict(list)
    for w in different.values(): same_start[w.bottom, w.home, w.patch, w.at[:9]].append(w.at)
    kept = [w for w in different.values() if w.ended or not any(len(at) > len(w.at) and at[:len(w.at)] == w.at for at in same_start[w.bottom, w.home, w.patch, w.at[:9]])]
    LEFT_OUT.update({'one order: recorded before, the same on every loop': len(found) - len(different),
                     'one order: cut off, and a longer one begins the same way': len(different) - len(kept)})
    return kept


# ---- walking ----

def follow(w):
    """What the worker steers for on each loop, seen from SC2's own positions."""
    at = [(x, MIRROR - y) if w.bottom else (x, y) for x, y in w.at]
    n, way, last, aims = net(w.bottom, w.home, w.first), None, None, []
    for i, pos in enumerate(at[:-1]):
        if i == 1 and w.first != w.patch: n, way = net(w.bottom, w.home, w.patch), None   # sent on after one step
        last_step = square(pos, at[i - 1]) if i else 0
        if way is None: way, last = n.route(pos)
        else:
            there = PARTS['arrive'] and n.aim(way) != n.target and square(pos, way[0]) <= last_step
            if there: way = way[1:]   # the next point first, also when the target is in sight already
            elif way and way[0] == last and n.clear(pos, n.target): way = []
            if PARTS['research'] and not n.clear(pos, n.aim(way)) and not n.same_way(pos, way): way, last = n.route(pos, n.aim(way))
            elif not there and way and way[0] == last and n.aim(way) != n.target and length(way[0][0] - pos[0], way[0][1] - pos[1]) < PARTS['near']:
                way, last = n.route(pos)
        aims.append(n.aim(way))
    return aims


def rounded_length(v): return (math.isqrt(4 * v[0] ** 2 + 4 * v[1] ** 2) + 1) // 2


def cut_back(x, y):
    """A step longer than 720 fp, if only because its longer part was rounded to 720, as (5, 720) is: SC2 makes it 720 long."""
    if x * x + y * y <= 720 * 720: return x, y
    return tuple(u * 720 >> 12 for u in normalise(x, y))


def next_place(p, v, to, q, boxes):
    """Where a worker at p with step v ends when it steers for p + to. Whether SC2 went faster or braked is read from the length of
    its step to q (BrakeDecisionTest holds that rule); compared after the push, which can shorten a step as much as braking does."""
    ends, now = [], rounded_length((q[0] - p[0], q[1] - p[1]))
    for op in (1, -1):
        s = step(v, to, op)
        e = own = p[0] + s[0], p[1] + s[1]
        e = kept_off_all(e, boxes)
        x, y = e[0] - p[0], e[1] - p[1]
        if e != own and PARTS['half'] and rounded_length((x, y)) > 720:   # the push made it longer than the top step: half of it
            x, y = (x // 2, y // 2) if PARTS['half'] == 1 else cut_back(x, y)   # SC2 does the one or the other (chunk G2c); half=2 cuts always
            e = p[0] + x, p[1] + y
            e = kept_off_all(e, boxes)
        elif PARTS['cut']:   # too long by less than 1 fp, pushed or not
            x, y = cut_back(x, y)
            e = p[0] + x, p[1] + y
        ends.append(e)
    return min(ends, key=lambda e: abs(rounded_length((e[0] - p[0], e[1] - p[1])) - now))


def pushing(w):
    """The footprints that push a worker on walk w off 1024 fp: every patch but its target, and on its way to a patch the nexus too,
    off its four flat sides and round their ends (#935). A nexus side is a box of no width, so it pushes as one side of a patch does."""
    boxes = []
    for i, (x, y) in enumerate(PATCHES):
        y = 208 - y if w.bottom else y
        if w.home or i != w.patch: boxes.append((fp(x - 1), fp(x + 1), fp(y - .5), fp(y + .5)))
    if PARTS['nexus'] and not w.home:
        x, y = NEXUS[0], 208 - NEXUS[1] if w.bottom else NEXUS[1]
        boxes += [(fp(x + a), fp(x + b), fp(y + c), fp(y + d), 'N') for a, b, c, d in ((-1, 1, -2.5, -2.5), (2.5, 2.5, -1, 1), (-1, 1, 2.5, 2.5), (-2.5, -2.5, -1, 1))]
    return boxes


def kept_off_all(e, boxes):
    """A patch pushes off one side after the other (kept_off); a nexus side alone."""
    for b in boxes: e = kept_off(e, b) if len(b) == 4 else pushed(e, b[:4])
    return e


def differences(w):
    boxes = pushing(w)
    out, v = [], (0, 0)
    for i, (x, y) in enumerate(follow(w)):
        p, q = w.at[i], w.at[i + 1]
        e = next_place(p, v, (x - p[0], (MIRROR - y if w.bottom else y) - p[1]), q, boxes)
        if e != q: out.append((i + 1, e[0] - q[0], e[1] - q[1]))
        v = q[0] - p[0], q[1] - p[1]
    return out


def name(w, p):
    if p == net(w.bottom, w.home, w.patch).target: return 'target'
    c = min(CORNERS, key=lambda c: square(c, p))
    return '%s(%d,%d)' % ('/'.join(CORNERS[c]), p[0] - c[0], p[1] - c[1])


def job(a):
    walks, change = a
    PARTS.update(change)
    out = []
    for w in walks:
        d = differences(w)
        if d: out.append((w.workers, w.file, w.loop, 'home from' if w.home else 'to', 'P%d' % w.patch, len(d), d[:4],
                          ' > '.join(k for k, _ in itertools.groupby(name(w, p) for p in follow(w)))))
    return out


def changed(args):
    """The parts named as part=value. A name that is not in PARTS would look like a change without effect."""
    out = {k: int(v) if v.isdigit() else v for k, v in (a.split('=') for a in args)}
    if set(out) - set(PARTS): sys.exit('no such part: %s. There are: %s' % (', '.join(set(out) - set(PARTS)), ', '.join(PARTS)))
    return out


def main():
    changes = [{}] + ABLATE if '--ablate' in sys.argv else [changed(sys.argv[1:])]
    n = max(2, mp.cpu_count() - 2)
    with mp.Pool(n) as pool: walks = recorded_walks(pool)
    print('%d walks, %d loops' % (len(walks), sum(len(w.at) - 1 for w in walks)))
    with mp.Pool(n, maxtasksperchild=1) as pool:   # a fresh process for each job: PARTS and NETS belong to one change
        found = pool.map(job, [(walks[k::n], c) for c in changes for k in range(n)], chunksize=1)
    for i, c in enumerate(changes):
        r = sorted(sum(found[i * n:(i + 1) * n], []))
        print('%-24s %d walks differ, on %d loops' % (c or 'the rule', len(r), sum(x[5] for x in r)))
        if len(changes) == 1 or not c:
            for x in r[:25]: print('   %d on map, %s loop %d %s %s: %d wrong, first %s; %s' % x)


if __name__ == '__main__': main()
