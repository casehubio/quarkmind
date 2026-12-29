#!/usr/bin/env python3
"""
One step of a worker: the rule and the ideas that failed, as code, counted on recordings without an enemy (#928).

  python3 step-ideas.py          counts every idea; exit code 1 when a count is not the one written here (RecordingScriptsTest)

STEPS    how the next step follows from the last one and the way to the target. Wrong steps of all-straight-steps.csv.gz, and wrong roundings
         of normalise-decided-cases.csv (derived-files.py --check holds both to the recordings without an enemy)
         That SC2 makes no other step is not held here but by compare-walks.py --check, which compares every loop of every walk
BRAKES   when a worker brakes. Wrong decisions, over all recordings of path-finder-recordings.txt: every loop on which the rule's step for its
         target, once faster and once slower, is SC2's step one way and not the other
A new idea goes in here with its count, and by its name in backticks into docs/sc2-dead-ends.md; check-docs.py asks for the row.
"""
import collections, gzip, importlib.util, json, math, multiprocessing as mp, os, struct, sys

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('path_finder', os.path.join(HERE, 'path-finder.py'))
finder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(finder)
T, NEAR = 4096, 1536
near = lambda a, b: (2 * a + b) // (2 * b) if a >= 0 else -((-2 * a + b) // (2 * b))   # a / b to nearest
cut = finder.cut


# ---- how a vector is made 4096 long ----

def low_bits(more):
    """The rule, with more (or fewer) low bits of the vector dropped first, and plain rounding."""
    def normalise(x, y):
        n = x * x + y * y
        if n == 0: return 0, 0
        s, _ = finder.inverse(n)
        s += more
        q = math.isqrt((1 << (62 + 2 * s)) // n)
        shift = lambda c: c >> s if s >= 0 else c << -s
        return (shift(x) * q + (1 << 18)) >> 19, (shift(y) * q + (1 << 18)) >> 19
    return normalise


def two_at_once(x, y):
    """The rule, but the low bits are lost for two bits of q together."""
    n = x * x + y * y
    if n == 0: return 0, 0
    s, q = finder.inverse(n)
    out = []
    for c in (x, y):
        t, p = c >> s if s >= 0 else c << -s, 0
        for b in range(0, 18, 2):
            k = (16 - b) // 2
            p += ((t * (q >> b & 3)) >> k) << (k + b)
        out.append((p + (1 << 18)) >> 19)
    return tuple(out)


def divided(rounding, longer=0):
    def normalise(x, y):
        n = math.isqrt((x * x + y * y) << 2 * longer)
        return (0, 0) if n == 0 else (rounding(x * T << longer, n), rounding(y * T << longer, n))
    return normalise


def floating(x, y):
    n = math.sqrt(x * x + y * y)
    return (0, 0) if n == 0 else (math.floor(x * 4096 / n + 0.5), math.floor(y * 4096 / n + 0.5))


single = lambda v: struct.unpack('f', struct.pack('f', v))[0]


def fast_inverse(x, y):
    """The inverse square root known from Quake, one pass, 32 bits."""
    n = single(x * x + y * y)
    if n == 0: return 0, 0
    i = 0x5f3759df - (struct.unpack('I', struct.pack('f', n))[0] >> 1)
    v = struct.unpack('f', struct.pack('I', i))[0]
    v = single(v * (1.5 - 0.5 * n * v * v))
    return math.floor(x * 4096 * v + 0.5), math.floor(y * 4096 * v + 0.5)


SINES = [round(math.sin(math.radians(i)) * T) for i in range(361)]


def sine_table(x, y):
    """The angle, and a table of whole degrees with a straight line between them."""
    if x == y == 0: return 0, 0
    a = math.degrees(math.atan2(y, x)) % 360
    def sine(d):
        i = int(d % 360)
        return math.floor(SINES[i] + (SINES[i + 1] - SINES[i]) * (d % 360 - i) + 0.5)
    return sine(a + 90), sine(a)


# ---- the step ----

def step(norm=finder.normalise, new=16, old=15, top=720, more=40, slow=True, rest=True, close=True, aimed=True, last=cut):
    def f(v, to, op):
        speed = max(40, min(top, finder.length(*v) + op * more))
        d, at_rest, stopping = norm(*to), v == (0, 0), finder.length(*to) - speed <= NEAR
        if not aimed and not at_rest: w = norm(*v)
        else:
            if at_rest and rest or close and stopping: u = d
            else: u = (0, 0) if slow and v[0] ** 2 + v[1] ** 2 < 4096 else norm(*v)
            w = norm(new * d[0] + old * u[0], new * d[1] + old * u[1])
        return last(w[0] * speed, T), last(w[1] * speed, T)
    return f


STEPS = {   # name: (the step, how a vector is made 4096 long, None when that is the rule's)
    'step: the rule': (step(), None),
    'step: blend 16 to 14': (step(old=14), None),
    'step: halves': (step(new=16, old=16), None),
    'step: top speed 719': (step(top=719), None),
    'step: 41 faster or slower': (step(more=41), None),
    'step: the direction is kept': (step(aimed=False), None),
    'step: to nearest at the end': (step(last=near), None),
    'step: from rest no old heading': (step(rest=False), None),
    'step: a slow worker keeps its heading': (step(slow=False), None),
    'step: two bits at once': (step(two_at_once), two_at_once),
    'step: one low bit fewer': (step(low_bits(-1)), low_bits(-1)),
    'step: the same low bits, plain rounding': (step(low_bits(0)), low_bits(0)),
    'step: one low bit more': (step(low_bits(1)), low_bits(1)),
    'step: two low bits more': (step(low_bits(2)), low_bits(2)),
    'step: whole length, cut': (step(divided(cut)), divided(cut)),
    'step: whole length, to nearest': (step(divided(near)), divided(near)),
    'step: length with 8 bits more, to nearest': (step(divided(near, 8)), divided(near, 8)),
    'step: 64-bit square root': (step(floating), floating),
    'step: fast inverse square root': (step(fast_inverse), fast_inverse),
    'step: sine table': (step(sine_table), sine_table),
}


# ---- braking ----

def within(x, y, home, one):
    """Whether a place, seen from the target's centre, lies in the outline. one: how many units an fp has."""
    w, h, c, r = [one * n for n in ((10240, 10240, 6144, NEAR) if home else (4096, 2048, 0, NEAR))]
    x, y = abs(x), abs(y)
    if x <= w and y <= h and x + y <= w + h - c: return True
    if y <= h - c: return x - w <= r
    if x <= w - c: return y - h <= r
    ax, ay, bx, by = x - w, y - (h - c), x - (w - c), y - h
    if c and ay >= ax and bx >= by: return (x + y - (w + h - c)) ** 2 <= 2 * r * r
    return min(ax * ax + ay * ay, bx * bx + by * by) <= r * r


def gap(to, home):
    """How far it is along the straight line to the centre until the outline, in fp."""
    lo, hi = 0.0, 1.0
    for _ in range(30):
        mid = (lo + hi) / 2
        if within(to[0] * (1 - mid), to[1] * (1 - mid), home, 1): hi = mid
        else: lo = mid
    return hi * math.hypot(*to)


loops = lambda v, braking: finder.length(*v) // 40 + braking


def by_new_heading(v, to, home, braking, new):
    w = step()(v, to, 1)
    size, far = math.hypot(*w), finder.length(*v) * loops(v, braking) / 2
    return within(-to[0] + w[0] / size * far, -to[1] + w[1] / size * far, home, 1)


BRAKES = {
    'brakes: the rule': lambda v, to, home, b, new: within(-to[0] * 2 + v[0] * loops(v, b), -to[1] * 2 + v[1] * loops(v, b), home, 2),
    'brakes: by the way to the centre': lambda v, to, home, b, new: gap(to, home) <= finder.length(*v) * loops(v, b) / 2,
    'brakes: the same with the exact speed': lambda v, to, home, b, new: gap(to, home) <= math.hypot(*v) * loops(v, b) / 2,
    'brakes: along the new heading': by_new_heading,
    'brakes: no loop more when it brakes already': lambda v, to, home, b, new: within(-to[0] * 2 + v[0] * loops(v, 0), -to[1] * 2 + v[1] * loops(v, 0), home, 2),
    'brakes: for the new target at once': lambda v, to, home, b, new: within(-new[0] * 2 + v[0] * loops(v, b), -new[1] * 2 + v[1] * loops(v, b), home, 2),
}


def decisions(path):
    """
    {(last step, way to the centre, home, braking already, way to the new centre, brakes now)} of one recording, on straight steps between
    40 fp and a stand. On the loop on which its order names another patch a worker that came with up to 80 fp per loop seems to brake for the
    old one: it starts from rest, and braking gives the same 40 fp (path-finder-facts.py, "from rest"; six cases).
    """
    with open(path) as f: d = json.load(f)
    if d.get('opponentRemoved') is not True: sys.exit('LIVE ENEMY: ' + path)
    rows = d.get('observations')
    if not rows or not d.get('patchPositions') or 'carrying' not in rows[0]: return set()
    whole = lambda p: (round(p[0] * T), round(p[1] * T))
    patches, nexus, workers, found = {int(k): whole(v) for k, v in d['patchPositions'].items()}, whole(d['thPosition']), collections.defaultdict(list), set()
    for r in rows: workers[r['tag']].append((r['gameLoop'], whole((r['x'], r['y'])), r['carrying'], r.get('orderTargetTag')))
    size, take = lambda a, b: finder.length(b[0] - a[0], b[1] - a[1]), step()
    for rs in workers.values():
        for (k, o, had, _), (l, a, _, _), (m, b, _, last), (n, c, carrying, target) in zip(rs, rs[1:], rs[2:], rs[3:]):
            to = nexus if carrying else patches.get(target)
            before, speed, after = size(o, a), size(a, b), size(b, c)
            if to is None or n != k + 3 or had != carrying or speed <= 40 or before == 0 or after == 0: continue
            v, new, now = (b[0] - a[0], b[1] - a[1]), (to[0] - b[0], to[1] - b[1]), (c[0] - b[0], c[1] - b[1])
            faster, slower = take(v, new, 1) == now, take(v, new, -1) == now
            if faster == slower: continue
            old = to if carrying else patches.get(last, to)
            found.add((v, (old[0] - b[0], old[1] - b[1]), carrying, speed < before - 20, new, slower))
    return found


# ---- counting ----

TOTALS = 80633, 2412, 318534   # steps, roundings, decisions to brake or not
COUNTS = {   # wrong steps and wrong roundings; wrong decisions
    'step: the rule': (0, 0), 'step: blend 16 to 14': (2040, 0), 'step: halves': (2555, 0), 'step: top speed 719': (2554, 0),
    'step: 41 faster or slower': (74565, 0), 'step: the direction is kept': (25687, 0), 'step: to nearest at the end': (53981, 0),
    'step: from rest no old heading': (2, 0), 'step: a slow worker keeps its heading': (1304, 0), 'step: two bits at once': (64, 5),
    'step: one low bit fewer': (1227, 95), 'step: the same low bits, plain rounding': (267, 33), 'step: one low bit more': (1480, 135),
    'step: two low bits more': (4176, 373), 'step: whole length, cut': (11523, 1070), 'step: whole length, to nearest': (2585, 195),
    'step: length with 8 bits more, to nearest': (1571, 126), 'step: 64-bit square root': (1549, 125),
    'step: fast inverse square root': (56972, 1986), 'step: sine table': (4674, 414),
    'brakes: the rule': 0, 'brakes: by the way to the centre': 298, 'brakes: the same with the exact speed': 276,
    'brakes: along the new heading': 179, 'brakes: no loop more when it brakes already': 12712, 'brakes: for the new target at once': 6,
}


def lines(name):
    path = os.path.join(HERE, name)
    with gzip.open(path, 'rt') if name.endswith('.gz') else open(path) as f: return f.read().splitlines()[1:]


def count(job):
    kind, name = job
    if kind == 'step':
        f, norm = STEPS[name][0], STEPS[name][1] or finder.normalise
        return name, sum(f(r[:2], r[2:4], r[4]) != r[5:] for r in ROWS), sum(norm(a, b)[0] != r for a, b, r in CASES)
    return name, sum(BRAKES[name](v, to, home, before, new) != now for v, to, home, before, new, now in DECIDED), None


def main():
    global ROWS, CASES, DECIDED
    ROWS = [tuple(map(int, l.split(','))) for l in lines('all-straight-steps.csv.gz')]
    CASES = [tuple(map(int, l.split(',')[1:])) for l in lines('normalise-decided-cases.csv')]
    with open(os.path.join(HERE, 'path-finder-recordings.txt')) as f: files = [os.path.join(HERE, l.strip()) for l in f if l.strip() and l[0] != '#']
    fork, at_once = mp.get_context('fork'), min(8, os.cpu_count() or 1)
    with fork.Pool(at_once) as pool: DECIDED = sorted(set().union(*pool.imap_unordered(decisions, files, 8)))
    with fork.Pool(at_once) as pool: found = {n: c for n, *c in pool.imap_unordered(count, [('step', n) for n in STEPS] + [('brake', n) for n in BRAKES])}
    print('%d steps, %d roundings, %d decisions to brake or not' % (len(ROWS), len(CASES), len(DECIDED)))
    faults = int((len(ROWS), len(CASES), len(DECIDED)) != TOTALS)
    if faults: print('!! written in TOTALS are %d, %d and %d' % TOTALS)
    for name in [*STEPS, *BRAKES]:
        steps, roundings = found[name]
        held = COUNTS.get(name) == (steps if roundings is None else (steps, roundings))
        faults += not held
        print('%s %-46s %6d wrong%s' % ('  ' if held else '!!', name, steps, '' if roundings is None else ', %5d roundings' % roundings))
    if faults: sys.exit('FAILED: %d counts are not the ones written in COUNTS' % faults)
    print('OK')


if __name__ == '__main__': main()
