#!/usr/bin/env python3
"""Where SC2 pushes a worker out to 1024 fp from a patch corner (physics doc §0, #898).

Lists every recorded step that would have ended nearer than 1024 fp to a corner, by the exact step rule and one of
the corner points on record, together with where SC2 ended it. Both are relative to the corner, in fp, y as in the game.
The rounding of the push is not known: score() tells how many of the pairs a rule gets right.

Usage: python3 clearance-pushes.py
"""
import collections
import glob
import json
import math
import os
from concurrent.futures import ProcessPoolExecutor

DIR = os.path.dirname(os.path.abspath(__file__)) + '/'
T, MIRROR = 4096, 208 * 4096
PATCHES = [(512000, 677888), (536576, 653312), (536576, 661504), (516096, 681984),
           (532480, 673792), (528384, 677888), (540672, 657408), (536576, 669696)]   # top base
POINTS = ((1280, 0), (-1280, 0), (0, 1280), (0, -1280), (-1263, -211), (-1263, 211))


def inverse(n, s):
    return math.isqrt((1 << (62 + 2 * s)) // n)


def norm(x, y):
    """VelocityBlend.normalise"""
    n = x * x + y * y
    if n == 0:
        return 0, 0
    s = math.isqrt(n).bit_length() - 15
    q, out = inverse(n, s), []
    for t in ((x >> s, y >> s) if s >= 0 else (x << -s, y << -s)):
        p = 0
        for bit in range(17, -1, -1):
            if q >> bit & 1:
                lost = 0 if bit > 16 else (16 - bit) // 2
                p += (t >> lost) << (lost + bit)
        out.append((p + (1 << 18)) >> 19)
    return tuple(out)


def length(x, y):
    n = x * x + y * y
    if n == 0:
        return 0
    s = math.isqrt(n).bit_length() - 15
    return (n * inverse(n, s) + (1 << (30 + s))) >> (31 + s)


def cut(a):
    return (abs(a) >> 12) * (1 if a >= 0 else -1)


def step(v, to, op):
    """VelocityBlend.step"""
    speed, d = max(40, min(720, length(*v) + 40 * op)), norm(*to)
    if v == (0, 0):
        u = d
    elif v[0] ** 2 + v[1] ** 2 < 4096:
        u = (0, 0)
    else:
        u = d if length(*to) - speed <= 1536 else norm(*v)
    w = norm(16 * d[0] + 15 * u[0], 16 * d[1] + 15 * u[1])
    return cut(w[0] * speed), cut(w[1] * speed)


def read(path):
    d = json.load(open(path))
    o = d.get('observations') or []
    if not o or 'x' not in o[0] or 'tag' not in o[0]:
        return []
    bottom = o[len(o) // 2]['y'] < 104
    tags = {}
    for k, v in (d.get('patchPositions') or {}).items():
        x, y = v if isinstance(v, list) else (v['x'], v['y'])
        p = (round(x * T), MIRROR - round(y * T) if bottom else round(y * T))
        if p in PATCHES:
            tags[int(k)] = PATCHES.index(p)
    workers = collections.defaultdict(dict)
    for r in o:
        workers[r['tag']][r['gameLoop']] = (round(r['x'] * T), round(r['y'] * T), tags.get(r.get('orderTargetTag')))
    corners = [(x + a * 4096, (MIRROR - y if bottom else y) + b * 2048, i) for i, (x, y) in enumerate(PATCHES) for a in (-1, 1) for b in (-1, 1)]
    found = []
    for tag, r in workers.items():
        for l in r:
            if not all(k in r for k in (l - 2, l - 1, l + 1)):
                continue
            at = [r[k][:2] for k in (l - 2, l - 1, l, l + 1)]
            cx, cy, patch = min(corners, key=lambda c: math.dist(at[3], c[:2]))
            sc2 = (at[3][0] - cx, at[3][1] - cy)
            px, py = PATCHES[patch][0], MIRROR - PATCHES[patch][1] if bottom else PATCHES[patch][1]
            beside = (at[3][0] - px) * (cx - px) < 4096 * 4096 or (at[3][1] - py) * (cy - py) < 2048 * 2048
            if beside or r[l][2] == patch or not 1024 <= math.hypot(*sc2) < 1026:
                continue
            v = [(at[i + 1][0] - at[i][0], at[i + 1][1] - at[i][1]) for i in range(2)]
            for x, y, _ in corners:
                for ax, ay in ((x + dx, y + dy) for dx, dy in POINTS):
                    for op in (1, -1):
                        if step(v[0], (ax - at[1][0], ay - at[1][1]), op) != v[1]:
                            continue   # did not steer for this point on the loop before
                        s = step(v[1], (ax - at[2][0], ay - at[2][1]), op)
                        ours = (at[2][0] + s[0] - cx, at[2][1] + s[1] - cy)
                        if math.hypot(*ours) < 1024 and math.dist(ours, sc2) < 200:
                            found.append((ours, sc2, 'P%d' % patch, os.path.basename(path)[:-5], tag, l + 1))
    return found


def score(rule, pairs):
    return sum(rule(*ours) == sc2 for ours, sc2 in pairs)


def one_push(x, y):
    n, depth = norm(x, y), 1025 - math.isqrt(x * x + y * y)
    return x + cut(n[0] * depth), y + cut(n[1] * depth)


if __name__ == '__main__':
    files = [f for f in sorted(glob.glob(DIR + '*.json')) if not os.path.basename(f).startswith('em-')]
    with ProcessPoolExecutor(6) as pool:
        all_ = [x for found in pool.map(read, files) for x in found]
    pairs = {x[:2]: x for x in all_}
    for (ours, sc2), x in sorted(pairs.items()):
        print('ours', ours, 'SC2', sc2, 'one push', one_push(*ours), *x[2:])
    print(len(pairs), 'different pairs;', score(one_push, pairs), 'right with one push of 1025 - whole length, cut towards zero')
