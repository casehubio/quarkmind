#!/usr/bin/env python3
"""
SC2's walking mesh round one TorchesAIE base, rebuilt from the footprints, and what it explains (physics doc section 0, #895).

  python3 walking-mesh.py --edges     the mesh edges that leave each footprint corner. "tie": the mesh can be cut two ways there
  python3 walking-mesh.py             for every walk in walk-differences-noenemy.txt: the mesh points that explain SC2's steps on the
                                      loops round the difference, as "first-last point". "?" = no mesh point does

The mesh is the constrained Delaunay triangulation of all footprint corners, in whole numbers (quarter tiles, top base).
A mesh point lies on an edge, 1280 fp from the corner it leaves; "(max)": 1280 in x or in y.
Names: P0..P7 patches, G0 G1 geysers, N nexus; then the corner. The nexus has eight: En is the upper end of its right side.
"""
import collections, itertools, json, math, os, re, sys
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
PATCHES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]
GEYSERS = [(121.5, 166.5), (131.5, 156.5)]
NEXUS = (124.5, 159.5)
MIRROR = 208 * 4096
# The ground ends about here (cliffs). Only coarse: it is far from the mineral line.
FRAME = [(95, 135), (158, 135), (158, 170), (120, 184), (113, 177), (95, 176)]
CORNERS = {4: ['SW', 'SE', 'NE', 'NW'], 8: ['Sw', 'Se', 'Es', 'En', 'Ne', 'Nw', 'Wn', 'Ws']}


def footprints():
    """The shapes in SC2's FootprintData.xml (Shape/Offsets). A geyser without a building on it."""
    b = {'P%d' % i: [(x - 1, y - .5), (x + 1, y - .5), (x + 1, y + .5), (x - 1, y + .5)] for i, (x, y) in enumerate(PATCHES)}
    x, y = NEXUS
    b['N'] = [(x + a, y + c) for a, c in ((-1, -2.5), (1, -2.5), (2.5, -1), (2.5, 1), (1, 2.5), (-1, 2.5), (-2.5, 1), (-2.5, -1))]
    for i, (x, y) in enumerate(GEYSERS): b['G%d' % i] = [(x - 1, y - 1), (x + 1, y - 1), (x + 1, y + 1), (x - 1, y + 1)]
    return {k: [(round(p * 4), round(q * 4)) for p, q in v] for k, v in b.items()}


def orient(a, b, c): return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])


def sign(v): return (v > 0) - (v < 0)


def on(a, b, p):
    return orient(a, b, p) == 0 and min(a[0], b[0]) <= p[0] <= max(a[0], b[0]) and min(a[1], b[1]) <= p[1] <= max(a[1], b[1])


def cross(a, b, c, d):
    return sign(orient(a, b, c)) * sign(orient(a, b, d)) < 0 and sign(orient(c, d, a)) * sign(orient(c, d, b)) < 0


def in_circle(a, b, c, d):
    """> 0: d lies inside the circle through a, b, c. 0: on it."""
    m = [(p[0] - d[0], p[1] - d[1], (p[0] - d[0]) ** 2 + (p[1] - d[1]) ** 2) for p in (a, b, c)]
    v = (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
         + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]))
    return v if orient(a, b, c) > 0 else -v


def mesh():
    """corners, footprint sides, triangles (a, b, c, other corners on the same circle), names"""
    boxes, names = footprints(), {}
    for k, b in boxes.items():
        for p, l in zip(b, CORNERS[len(b)]): names.setdefault(p, []).append(k + l)
    v = sorted({p for b in boxes.values() for p in b} | {(4 * x, 4 * y) for x, y in FRAME})
    sides = set()
    for b in boxes.values():
        for a, c in zip(b, b[1:] + b[:1]):
            s = [p for p in v if on(a, c, p)]
            sides |= set(zip(s, s[1:]))
    see = set()
    for a, b in itertools.combinations(v, 2):
        if (a, b) in sides or not (any(cross(a, b, c, d) for c, d in sides) or any(p not in (a, b) and on(a, b, p) for p in v)):
            see |= {(a, b), (b, a)}
    triangles = []
    for a in v:
        for b, c in itertools.combinations([b for b in v if b > a and (a, b) in see], 2):
            if (b, c) not in see or orient(a, b, c) == 0: continue
            tie, middle = [], (a[0] + b[0] + c[0], a[1] + b[1] + c[1])
            for d in v:
                if d in (a, b, c): continue
                w = in_circle(a, b, c, d)
                if w < 0: continue
                hidden = any((d, e) not in see for e in (a, b, c)) and any(
                    cross((3 * d[0], 3 * d[1]), middle, (3 * e[0], 3 * e[1]), (3 * f[0], 3 * f[1])) for e, f in sides)
                if hidden: continue
                if w > 0: break
                tie.append(d)
            else:
                triangles.append((a, b, c, tie))
    return v, sides, triangles, lambda p: '/'.join(names.get(p, [str((p[0] / 4, p[1] / 4))]))


def points():
    """name, x, y in fp of every mesh point and target, top base"""
    v, sides, triangles, name = mesh()
    edges = {e for a, b, c, _ in triangles for e in itertools.permutations((a, b, c), 2)}
    out, seen = [], set()

    def add(n, x, y):
        if (x, y) not in seen:
            seen.add((x, y))
            out.append((n, x, y))
    for a, b in sorted(edges):
        if name(a).startswith('('): continue
        dx, dy = (b[0] - a[0]) * 1024, (b[1] - a[1]) * 1024
        t, m = math.ceil(1280 / math.hypot(dx, dy) * 4096), max(abs(dx), abs(dy))
        add(name(a) + '>' + name(b), a[0] * 1024 + dx * t // 4096, a[1] * 1024 + dy * t // 4096)
        add(name(a) + '>' + name(b) + ' (max)', a[0] * 1024 + round(dx * 1280 / m), a[1] * 1024 + round(dy * 1280 / m))
    for i, (x, y) in enumerate(PATCHES): add('target P%d' % i, round(x * 4096), round(y * 4096))
    add('target nexus', round(NEXUS[0] * 4096), round(NEXUS[1] * 4096))
    return out


# SC2's step (physics doc section 0, VelocityBlend), for a whole array of possible aims at once.

def bits(n):
    r = np.zeros_like(n)
    for k in (32, 16, 8, 4, 2, 1):
        m = n >> k > 0
        r, n = np.where(m, r + k, r), np.where(m, n >> k, n)
    return r + 1


def normalise(x, y):
    x, y = np.broadcast_arrays(np.asarray(x, np.int64), np.asarray(y, np.int64))
    n = x * x + y * y
    f = np.floor(np.sqrt(n.astype(np.longdouble))).astype(np.int64)
    f = np.maximum(np.where(f * f > n, f - 1, f), 1)
    s = bits(f) - 15
    q = np.floor(np.ldexp(np.longdouble(1), (31 + s).astype(int)) / np.sqrt(np.maximum(n, 1).astype(np.longdouble))).astype(np.int64)
    out = []
    for c in (x, y):
        t = np.where(s >= 0, c >> np.maximum(s, 0), c << np.maximum(-s, 0))
        p = np.zeros_like(t)
        for b in range(17, -1, -1):
            k = 0 if b > 16 else (16 - b) // 2
            p = p + ((q >> b) & 1) * ((t >> k) << (k + b))
        out.append((p + (1 << 18)) >> 19)
    return out, f


def explains(a, b, v, ax, ay):
    """for each aim: does the step from a, with velocity v, end exactly at b?"""
    s0, s1 = round(math.hypot(*v)), round(math.dist(a, b))
    up = min(720, s0 + 40)
    speed = up if s1 >= s0 - 10 and s1 > up - 20 else max(40, s0 - 40)
    d, length = normalise(ax - a[0], ay - a[1])
    n = v[0] ** 2 + v[1] ** 2
    old = normalise(*v)[0] if n >= 4096 else [0, 0]
    u = [np.where((n == 0) | (length - speed <= 1536), d[j], old[j]) for j in (0, 1)]
    w, _ = normalise(16 * d[0] + 15 * u[0], 16 * d[1] + 15 * u[1])
    X, Y = (np.sign(c) * (np.abs(c * speed) // 4096) for c in w)
    return (X == b[0] - a[0]) & (Y == b[1] - a[1])


def rows(name, tag):
    path = next(p for p in (os.path.join(HERE, folder, name + s) for folder in ('', 'noenemy') for s in ('-run1.json', '.json')) if os.path.exists(p))
    with open(path) as f: d = json.load(f)
    if d.get('opponentRemoved') is not True: sys.exit(path + ': a live enemy, no evidence')
    return {o['gameLoop']: (round(o['x'] * 4096), round(o['y'] * 4096)) for o in d['observations'] if o['tag'] == tag}


def explain_open_walks():
    pts = points()
    names, ax, top = [p[0] for p in pts], np.array([p[1] for p in pts]), np.array([p[2] for p in pts])
    whole = total = 0
    with open(os.path.join(HERE, 'walk-differences-noenemy.txt')) as f: lines = f.read().splitlines()
    for line in lines:
        m = re.match(r'(\d+) on map, (\S+) worker (\d+) loop (\d+) (.*?): (.*)', line)
        if not m: continue
        q, start = rows(m[2], int(m[3])), int(m[4])
        wrong = [int(z.split(':')[0]) - 1 for z in m[6].split() if ':' in z]
        bottom, end = q[start][1] < MIRROR // 2, start
        ay = MIRROR - top if bottom else top
        while end + 1 in q and q[end + 1] != q[end]: end += 1
        runs = []   # first step, last step, the points that explain all of them
        for k in range(max(0, min(wrong) - 3), min(max(wrong) + 4, end - start)):
            a, b = q[start + k], q[start + k + 1]
            v = (a[0] - q[start + k - 1][0], a[1] - q[start + k - 1][1]) if k else (0, 0)
            s = {names[i] for i in np.flatnonzero(explains(a, b, v, ax, ay))}
            if runs and runs[-1][2] & s: runs[-1][1:] = [k, runs[-1][2] & s]
            else: runs.append([k, k, s])
        total += 1
        whole += all(r[2] for r in runs)
        print('%-26s %-6s %-12s wrong %d-%d: %s' % (m[2], 'bottom' if bottom else 'top', m[5], min(wrong), max(wrong), '; '.join(
            '%d-%d %s' % (r[0], r[1], ' or '.join(sorted(r[2])[:3]) or '?') for r in runs[:9])))
    print('%d of %d walks: every loop looked at is explained by a mesh point' % (whole, total))


def show_edges():
    v, sides, triangles, name = mesh()
    sure, tied = set(), set()
    for a, b, c, tie in triangles: (tied if tie else sure).update(tuple(sorted(e)) for e in ((a, b), (a, c), (b, c)))
    tied -= sure
    for p in v:
        if name(p).startswith('('): continue
        far = lambda s: ' '.join(name(b if a == p else a) for a, b in sorted(s) if p in (a, b) and (a, b) not in sides)
        print('%-6s -> %-40s tie: %s' % (name(p), far(sure), far(tied)))


if __name__ == '__main__': show_edges() if '--edges' in sys.argv else explain_open_walks()
