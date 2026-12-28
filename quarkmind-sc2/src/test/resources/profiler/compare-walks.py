#!/usr/bin/env python3
"""
What a change of path-finder.py wins and loses: every recorded walk, with the script as it is now and as it was in a commit (#916).
Run it after every change, before the commit. A change that loses an exact walk has to name it.

  python3 compare-walks.py --check        THE GATE, exit code 1 when it fails: the settled facts about the mesh hold, and the walks that are
                                          wrong are exactly those in path-finder-open.txt, with as many wrong loops
  python3 compare-walks.py --pin          writes path-finder-open.txt anew and names every line that is new. A new line is a lost walk:
                                          name it in the commit message

  python3 compare-walks.py                the working copy against HEAD
  python3 compare-walks.py e7bd43a6       against another commit, that one or later
  python3 compare-walks.py --ways         no comparison: the walks that are wrong now, by way and by the point they steer for
  python3 compare-walks.py --way P4 P5    those of one way, one line each; --way home P6 for the way home from there
  python3 compare-walks.py stay=0         the script with a part switched off against the script (PARTS in path-finder.py);
                                          with --ways or --way: the walks that are wrong then

The walks are those of path-finder.py (one order throughout) and of sent-on-walks.py (sent on to another patch). SC2's own positions
are put in on every loop, so one wrong loop does not spoil the next. A walk is wrong when one loop differs by 1 fp or more.
Only recordings without an opponent are read: a live one changes our workers' ways, so such a walk is no evidence.
6 of the 3299 walks are counted twice, 1 of them wrong: 4 are read both as one order and as sent on, 2 are in two recordings.
First step of a worker sent on: from rest at the dock it was sent to first; with the speed it had when we sent it on, or when SC2
did so before it reached that dock.
"""
import collections, glob, importlib.util, multiprocessing as mp, os, subprocess, sys, types

HERE = os.path.dirname(os.path.abspath(__file__))
FILE = os.path.join(HERE, 'path-finder.py')
_spec = importlib.util.spec_from_file_location('sent_on', os.path.join(HERE, 'sent-on-walks.py'))
sent_on = importlib.util.module_from_spec(_spec)
sys.modules['sent_on'] = sent_on
_spec.loader.exec_module(sent_on)
now = sent_on.pf
KINDS = {'one': 'one order', 'rest': 'p2p-rest', 'ours': 'p2p-sent', 'sc2': 'sent on by SC2'}
Case = collections.namedtuple('Case', 'walk kind source velocity')
CASES, FINDERS = [], {'now': now}


def older(ref):
    """path-finder.py as it was in a commit."""
    top = subprocess.run(['git', '-C', HERE, 'rev-parse', '--show-toplevel'], capture_output=True, text=True, check=True).stdout.strip()
    text = subprocess.run(['git', '-C', top, 'show', '%s:%s' % (ref, os.path.relpath(FILE, top))], capture_output=True, text=True, check=True).stdout
    m = types.ModuleType('path_finder_older')
    m.__file__ = FILE
    sys.modules[m.__name__] = m
    exec(compile(text, FILE, 'exec'), m.__dict__)
    if not all(hasattr(m, k) for k in ('next_place', 'kept_off')): sys.exit('%s: that path-finder.py is too old to compare, e7bd43a6 (2026-12-27) is the first that works' % ref)
    return m


def cases(pool):
    out = [Case(w, 'rest' if w.file.startswith('p2p-rest') and w.loop == 46 else 'one', None, (0, 0)) for w in now.recorded_walks(pool)]
    files = [f for f in sorted(glob.glob(os.path.join(HERE, '*.json'))) if not os.path.basename(f).startswith('em-')]
    different = {}
    for s in sorted((s for ss in pool.map(sent_on.read, files, chunksize=2) for s in ss), key=lambda s: (s.walk.workers, s.walk.file, s.walk.tag, s.walk.loop)):
        different.setdefault((s.walk.bottom, s.source, s.walk.patch, s.velocity, s.walk.at), s)
    return out + [Case(s.walk, 'ours' if 'p2p-sent' in s.walk.file else 'sc2', s.source, s.velocity) for s in different.values()]


def docked(pf, w, patch):
    """Inside the outline of the patch, 1536 fp from its footprint, where a walk to it ends."""
    (x, y), px, py = pf.PATCHES[patch], w.at[0][0], pf.MIRROR - w.at[0][1] if w.bottom else w.at[0][1]
    return pf.length(max(0, abs(px - pf.fp(x)) - 4096), max(0, abs(py - pf.fp(y)) - 2048)) <= 1536


def judge(job):
    """The loops of a walk that differ: (loop, x, y), ours less SC2's."""
    which, i = job
    pf, (w, kind, source, velocity), wrong, boxes = FINDERS[which], CASES[i], [], []
    for n, (x, y) in enumerate(pf.PATCHES):
        y = 208 - y if w.bottom else y
        if w.home or n != w.patch: boxes.append((pf.fp(x - 1), pf.fp(x + 1), pf.fp(y - .5), pf.fp(y + .5)))
    for k, (x, y) in enumerate(pf.follow(w)):
        p, q = w.at[k], w.at[k + 1]
        to = x - p[0], (pf.MIRROR - y if w.bottom else y) - p[1]
        if k == 0 and (kind == 'ours' or kind == 'sc2' and not docked(pf, w, source)):   # keeps its speed and turns at once
            u, speed = pf.normalise(*to), max(40, min(720, pf.length(*velocity) + 40))
            e = p[0] + pf.cut(u[0] * speed, 4096), p[1] + pf.cut(u[1] * speed, 4096)
            for b in boxes: e = pf.kept_off(e, b)
        else:
            e = pf.next_place(p, (p[0] - w.at[k - 1][0], p[1] - w.at[k - 1][1]) if k else (0, 0), to, q, boxes)
        if e != q: wrong.append((k + 1, e[0] - q[0], e[1] - q[1]))
    return wrong


def way(c): return ('' if c.source is None else 'P%d ' % c.source) + ('home from P%d' % c.walk.patch if c.walk.home else 'to P%d' % c.walk.patch)


def start(c):
    """The patch a walk from rest starts at, from the name of the file; SC2 names it for the others."""
    if c.kind == 'rest': return c._replace(source=int(c.walk.file.split('-')[2][1:]))
    return c


def line(c, wrong): return '%s, %s, %s loop %d, %d on map: %d of %d loops, first %s' % (
    way(c), 'bottom' if c.walk.bottom else 'top', c.walk.file, c.walk.loop, c.walk.workers, len(wrong), len(c.walk.at) - 1, wrong[:3])


def score(found):
    for k, title in KINDS.items():
        g = [r for c, r in zip(CASES, found) if c.kind == k]
        print('   %-15s %3d of %4d walks wrong, %4d loops' % (title, sum(map(bool, g)), len(g), sum(map(len, g))))
    print('   %-15s %3d of %4d walks wrong, %4d loops' % ('all', sum(map(bool, found)), len(found), sum(map(len, found))))


def by_way(found):
    ways = collections.defaultdict(list)
    for c, r in zip(CASES, found):
        if r: ways[way(c)].append((c, r))
    print('   %-18s %5s %5s %7s %9s %8s %10s' % ('way', 'walks', 'top', 'bottom', 'one loop', 'to 2 fp', '3 steps'))
    for k, g in sorted(ways.items(), key=lambda x: -len(x[1])):
        print('   %-18s %5d %5d %7d %9d %8d %10d' % (k, len(g), sum(not c.walk.bottom for c, _ in g), sum(c.walk.bottom for c, _ in g), sum(len(r) == 1 for _, r in g),
                                                   sum(max(max(abs(x), abs(y)) for _, x, y in r) <= 2 for _, r in g), sum(len(c.walk.at) <= 4 for c, _ in g)))


def by_point(found):
    """By the point the script steers for on the first wrong loop: walks with one fault mostly share it, whatever their way."""
    points = collections.defaultdict(list)
    for c, r in zip(CASES, found):
        if r: points[now.name(c.walk, now.follow(c.walk)[r[0][0] - 1])].append((c, r))
    print('   %-18s %5s %8s %10s %6s %6s   %s' % ('steers for', 'walks', 'to 2 fp', 'one loop', 'later', 'start', 'ways; "one loop": more than 2 fp, "later" and "start": more loops, first wrong after or within loop 3'))
    for k, g in sorted(points.items(), key=lambda x: -len(x[1])):
        n = collections.Counter('small' if max(max(abs(x), abs(y)) for _, x, y in r) <= 2 else 'one' if len(r) == 1 else 'start' if r[0][0] <= 3 else 'later' for _, r in g)
        alone = [c.walk.file for c, _ in g if c.walk.workers == 1]
        print('   %-18s %5d %8d %10d %6d %6d   %s%s' % (k, len(g), n['small'], n['one'], n['later'], n['start'],
              ', '.join('%s %d' % x for x in collections.Counter(way(c) for c, _ in g).most_common()), '; alone: ' + ', '.join(alone[:3]) if alone else ''))


OPEN = os.path.join(HERE, 'path-finder-open.txt')
# How SC2 cuts the mesh where four corners lie on one circle, in tiles as on the top base (the bottom one is mirrored: y becomes 208 - y).
# (what, target, an edge SC2's mesh has: top, bottom, the walks that show it). Physics doc section 0, "How SC2 cuts the mesh".
CUTS = [('P2 and P7', 7, ((130, 163), (132, 162)), ((130, 163), (132, 162)), '45 and 67 walks'),
        ('inside P4', 4, ((129, 165), (130, 164)), ((129, 164), (130, 165)), '4 and 4 walks'),
        ('nexus and P1', 6, ((127, 160.5), (130, 159)), ((127, 158.5), (130, 160)), '4 and 2 walks'),
        ('P3 and the edge of the ground', 6, ((122, 173), (127, 167)), ((125, 167), (130, 173)), '9 and 9 walks')]
# corners of the target that are not in the mesh, because they lie on the side of a patch made earlier; the same on both bases.
# P0's (126, 166) is not settled: the rule leaves it out, and the one walk that can tell speaks against that (like-for-like-24w-run2 4541)
LEFT_OUT = {5: [(130, 165)], 6: [(131, 160), (131, 161)], 7: [(130, 164)]}
# sides of a patch: can a worker sent to that patch walk in there? (patch, corner, corner, open)
SIDES = [(7, (130, 163), (130, 164), False), (5, (130, 165), (130, 166), False), (4, (129, 164), (129, 165), True)]


def facts():
    """What is settled about the mesh and does not hold in the script; empty when all is well."""
    wrong, f = [], lambda p: tuple(now.fp(v) for v in p)
    for bottom in (False, True):
        base = 'bottom' if bottom else 'top'
        edges = lambda patch: {e for c in now.net(bottom, False, patch).cells for e in now.ring(c)}
        for what, patch, top, low, shown in CUTS:
            a, b = map(f, low if bottom else top)
            if not {(a, b), (b, a)} & edges(patch): wrong.append('%s, %s base, on the way to P%d: no edge %s to %s; %s show it' % (what, base, patch, *(low if bottom else top), shown))
        touch = {(f((124, 166)), f((122.5, 166))), (f((122.5, 166)), f((124, 166)))} & edges(3)
        if bool(touch) != bottom: wrong.append('P0 and the upper geyser, %s base: the edge (124, 166) to (122.5, 166) belongs to the bottom base only; 9 and 6 walks show it' % base)
        for patch, corners in LEFT_OUT.items():
            if set(map(f, corners)) & {p for e in edges(patch) for p in e}: wrong.append('P%d, %s base: %s must not be corners of the mesh' % (patch, base, corners))
        for patch, a, b, is_open in SIDES:
            (ax, ay), (bx, by) = f(a), f(b)
            through = any(now.Net.inside(c, ((ax + bx) // 2, (ay + by) // 2)) for c in now.net(bottom, False, patch).cells)
            if through != is_open: wrong.append('P%d, %s base: the side %s to %s is %s, but SC2 %s' % (patch, base, a, b, 'open' if through else 'shut', 'goes in there' if is_open else 'never goes in there'))
    return wrong


def pinned(found):
    """One line for each walk that is wrong: its name and how many loops."""
    return {'%s | %s | %s | loop %d | tag %d | %s' % (way(c), 'bottom' if c.walk.bottom else 'top', c.walk.file, c.walk.loop, c.walk.tag, KINDS[c.kind]): len(r) for c, r in zip(CASES, found) if r}


def check(found, write):
    is_now, before = pinned(found), {}
    assert len(is_now) == sum(map(bool, found)), 'two walks share a name'
    if os.path.exists(OPEN):
        with open(OPEN) as f: before = {k: int(n) for k, n in (l.rstrip('\n').rsplit(' | ', 1) for l in f if l.strip() and l[0] != '#')}
    were = before.pop('walks read', 0)
    if were > len(found): sys.exit('FAILED: only %d walks read, %d before: recordings are missing' % (len(found), were))
    worse = [k for k in is_now if is_now[k] > before.get(k, 0)]
    better = [k for k in before if is_now.get(k, 0) < before[k]]
    for k in worse: print('   %s %s: %d loops wrong, %d in the list' % ('WORSE' if k in before else 'LOST', k, is_now[k], before.get(k, 0)))
    for k in better: print('   better %s: %d loops wrong, %d in the list' % (k, is_now.get(k, 0), before[k]))
    broken = facts()
    for b in broken: print('   SETTLED FACT BROKEN', b)
    if write:
        if broken: sys.exit('FAILED: nothing written while a settled fact is broken')
        with open(OPEN, 'w') as f:
            f.write('# Walks path-finder.py does not get right yet: way | base | recording | first loop | worker | kind | wrong loops.\n'
                    '# All others are exact and stay so: compare-walks.py --check. Written by compare-walks.py --pin; a new line is a lost walk.\n')
            f.write('walks read | %d\n' % len(found))
            f.writelines('%s | %d\n' % x for x in sorted(is_now.items()))
        print('written: %d walks, %d loops' % (len(is_now), sum(is_now.values())))
    if broken or not write and (worse or better):
        sys.exit('FAILED' + ('' if worse or broken else ': only better, so run --pin and commit the shorter list'))
    print('the settled facts hold, and no walk is worse than in the list' if not worse else 'the settled facts hold; %d walks are worse, name them in the commit message' % len(worse))


def main():
    args = sys.argv[1:]
    fork = mp.get_context('fork')
    with fork.Pool(max(2, mp.cpu_count() - 2)) as pool: CASES.extend(map(start, cases(pool)))
    if args[:1] == ['--way'] and len([a for a in args if '=' not in a]) != 3: sys.exit('--way P4 P5 or --way home P6')
    parts, args = [a for a in args if '=' in a], [a for a in args if '=' not in a]
    if parts and args[:1] == ['--pin']: sys.exit('--pin takes the script as it is, with no part changed')
    if args and args[0] in ('--ways', '--way', '--check', '--pin'):
        names = ['now']
        now.PARTS.update(now.changed(parts))
    elif parts:
        FINDERS['before'], names = older('HEAD'), ['before', 'now']
        with open(FILE) as f: exec(compile(f.read(), FILE, 'exec'), FINDERS['before'].__dict__)   # the working copy twice, one of them changed
        now.PARTS.update(now.changed(parts))
    else: FINDERS['before'], names = older(args[0] if args else 'HEAD'), ['before', 'now']
    with fork.Pool(max(2, mp.cpu_count() - 2)) as pool:
        found = {n: pool.map(judge, [(n, i) for i in range(len(CASES))], chunksize=40) for n in names}
    for n in names:
        print(n)
        score(found[n])
    if args and args[0] in ('--check', '--pin'): return check(found['now'], args[0] == '--pin')
    if args and args[0] == '--ways':
        by_way(found['now'])
        return by_point(found['now'])
    if args and args[0] == '--way':
        for c, r in zip(CASES, found['now']):
            if r and way(c) == ('home from %s' if args[1] == 'home' else args[1] + ' to %s') % args[2]: print('  ', line(c, r))
        return
    b, a = found['before'], found['now']
    won, lost = [i for i in range(len(CASES)) if b[i] and not a[i]], [i for i in range(len(CASES)) if a[i] and not b[i]]
    worse, better = [i for i in range(len(CASES)) if len(a[i]) > len(b[i]) > 0], [i for i in range(len(CASES)) if len(b[i]) > len(a[i]) > 0]
    print('won %d, lost %d, more wrong loops %d, fewer %d, other loops wrong %d' % (
        len(won), len(lost), len(worse), len(better), sum(bool(a[i]) and bool(b[i]) and a[i] != b[i] and len(a[i]) == len(b[i]) for i in range(len(CASES)))))
    print('   won:', ', '.join('%s %d' % x for x in collections.Counter(way(CASES[i]) for i in won).most_common()) or '-')
    for i in lost: print('   LOST', line(CASES[i], a[i]))
    for i in worse[:20]: print('   worse', line(CASES[i], a[i]))
    if len(worse) > 20: print('   and %d more that are worse' % (len(worse) - 20))


if __name__ == '__main__': main()
