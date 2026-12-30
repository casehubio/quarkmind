#!/usr/bin/env python3
"""
What a change of path-finder.py wins and loses: every recorded walk, with the script as it is now and as it was in a commit (#916).
Run it after every change, before the commit. A change that loses an exact walk has to name it.

  python3 compare-walks.py --check        THE GATE, exit code 1 when it fails: every finding of path-finder-facts.py holds, the walks that
                                          are wrong are exactly those in path-finder-open.txt, with as many wrong loops, and the progress
                                          table in the ladder is the one of today. PathFinderScriptTest runs it in the Maven build
  python3 compare-walks.py --progress     the levels and the open faults, with the walks of each
  python3 compare-walks.py --pin          writes path-finder-open.txt and the progress table anew, takes in the recordings committed
                                          since, and names every line that is new. A new line is a lost walk or a new recording:
                                          name it in the commit message

  python3 compare-walks.py --game         the script against the game code, which walks by the same path finder: no walk may be right in one and
                                          wrong in the other. The game's wrong walks are walk-differences-noenemy.txt; it is measured on
                                          walks under one order only. PathFinderTest compares every single step, on walks sent on too

  python3 compare-walks.py --steps FILE   writes what the script steers for and where it ends on every loop; PathFinderTest reads it and
                                          asks the game code for the same

  python3 compare-walks.py --parts        every rule of the script switched off or changed, one at a time (about 2 minutes): walks lost and
                                          won, written to path-finder-parts.txt. Exit code 1 when one can go without a lost walk or a wrong
                                          loop more: then it is no rule, or no walk holds it

  python3 compare-walks.py --ideas        the failed ideas of path-finder-ideas.py on the script of today (about 3 minutes), written to
                                          path-finder-ideas.txt. It reads the walks between patches and every
                                          eighth of the others. After every change of path-finder.py: the gate fails until it is run.
                                          Exit code 1 when an idea wins walks and loses none: it may have become right

  python3 compare-walks.py                the working copy against HEAD
  python3 compare-walks.py e7bd43a6       against another commit, that one or later
  python3 compare-walks.py --ways         no comparison: the walks that are wrong now, by way and by the point they steer for
  python3 compare-walks.py --way P4 P5    those of one way, one line each; --way home P6 for the way home from there
  python3 compare-walks.py stay=0         the script with a part switched off against the script (PARTS in path-finder.py);
                                          with --ways or --way: the walks that are wrong then

The walks are those of path-finder.py (up to a new order) and of sent-on-walks.py (from a new order on). SC2's own positions
are put in on every loop, so one wrong loop does not spoil the next. A walk is wrong when one loop differs by 1 fp or more.
Only recordings without an opponent are read: a live one changes our workers' ways, so such a walk is no evidence.
Of noenemy/ those held in path-finder-recordings.txt. A stretch both readers find counts once, as sent on. A walk under one
order that the end of a recording cut off does not count when a longer one begins the same way.
First step of a worker sent on: from rest at the dock it was sent to first; with the speed it had when we sent it on in mid-walk
(p2p-sent-*, reroute-*, and the worker of aband-chain-* that the recorder sends to P6 one step after its deposit).
"""
import collections, glob, importlib.util, multiprocessing as mp, os, re, subprocess, sys, types

HERE = os.path.dirname(os.path.abspath(__file__))
FILE = os.path.join(HERE, 'path-finder.py')
_spec = importlib.util.spec_from_file_location('sent_on', os.path.join(HERE, 'sent-on-walks.py'))
sent_on = importlib.util.module_from_spec(_spec)
sys.modules['sent_on'] = sent_on
_spec.loader.exec_module(sent_on)
now = sent_on.pf
def _load(name):
    spec = importlib.util.spec_from_file_location(name, os.path.join(HERE, 'path-finder-%s.py' % name))
    m = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(m)
    return m


facts, ideas = _load('facts'), _load('ideas')
KINDS = {'one': 'one order', 'rest': 'p2p-rest', 'ours': 'sent on by us', 'sc2': 'sent on by SC2'}
Case = collections.namedtuple('Case', 'walk kind source velocity')
CASES, FINDERS, SENT_ON, TWICE = [], {'now': now}, [], []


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


def ours(w, source):
    """Sent on by the recorder, not by SC2: p2p-sent-*; reroute-*, which sends all workers to one patch on loop 50; and whoever has not
    reached its dock yet (the worker "abandonTag" of aband-chain-*), since SC2 sends a worker on at a taken dock only."""
    return 'p2p-sent' in w.file or w.file.startswith('reroute-') and w.loop == 50 or not docked(now, w, source)


def cases(pool):
    out = [Case(w, 'rest' if w.file.startswith('p2p-rest') and w.loop == 46 else 'one', None, (0, 0)) for w in now.recorded_walks(pool)]
    files = now.recordings()
    different = {}
    for walks, left in pool.map(sent_on.read, files, chunksize=2):
        SENT_ON.extend(walks)
        now.LEFT_OUT.update(left)
    for s in sorted(SENT_ON, key=lambda s: (s.walk.workers, s.walk.file, s.walk.tag, s.walk.loop)):
        different.setdefault((s.walk.bottom, s.source, s.walk.patch, s.velocity, s.walk.at), s)
    sent = {(s.walk.bottom, s.walk.patch, s.walk.at) for s in different.values()}
    # one that stood before it was sent on is read by both; it counts once, as sent on
    TWICE.extend(c.walk for c in out if c.kind == 'one' and not c.walk.home and (c.walk.bottom, c.walk.patch, c.walk.at) in sent)
    twice = set(map(id, TWICE))
    now.LEFT_OUT.update({'one order: counted as sent on': len(TWICE), 'sent on: recorded before, the same on every loop': len(SENT_ON) - len(different)})
    return [c for c in out if id(c.walk) not in twice] + [Case(s.walk, 'ours' if ours(s.walk, s.source) else 'sc2', s.source, s.velocity) for s in different.values()]


def committed():
    """The recordings of noenemy/ in the last commit; files a session is still writing are not among them."""
    out = subprocess.run(['git', '-C', HERE, 'ls-tree', '-r', '--name-only', 'HEAD', 'noenemy/'], capture_output=True, text=True, check=True).stdout
    return [p for p in out.split('\n') if p.endswith('.json')]


def docked(pf, w, patch):
    """Inside the outline of the patch, 1536 fp from its footprint, where a walk to it ends."""
    (x, y), px, py = pf.PATCHES[patch], w.at[0][0], pf.MIRROR - w.at[0][1] if w.bottom else w.at[0][1]
    return pf.length(max(0, abs(px - pf.fp(x)) - 4096), max(0, abs(py - pf.fp(y)) - 2048)) <= 1536


def walked(job):
    """On each loop of a walk: what the finder steers for and where it ends, on the map, and whether that step keeps the speed of an
    earlier order."""
    which, i = job
    pf, (w, kind, source, velocity), out, boxes = FINDERS[which], CASES[i], [], []
    for n, (x, y) in enumerate(pf.PATCHES):
        y = 208 - y if w.bottom else y
        if w.home or n != w.patch: boxes.append((pf.fp(x - 1), pf.fp(x + 1), pf.fp(y - .5), pf.fp(y + .5)))
    for k, (x, y) in enumerate(pf.follow(w)):
        p, q, aim = w.at[k], w.at[k + 1], (x, pf.MIRROR - y if w.bottom else y)
        to = aim[0] - p[0], aim[1] - p[1]
        kept = k == 0 and kind == 'ours'   # keeps its speed and turns at once
        if kept:
            u, speed = pf.normalise(*to), max(40, min(720, pf.length(*velocity) + 40))
            e = p[0] + pf.cut(u[0] * speed, 4096), p[1] + pf.cut(u[1] * speed, 4096)
            for b in boxes: e = pf.kept_off(e, b)
        else:
            e = pf.next_place(p, (p[0] - w.at[k - 1][0], p[1] - w.at[k - 1][1]) if k else (0, 0), to, q, boxes)
        out.append((aim, e, kept))
    return out


def judge(job):
    """The loops of a walk that differ: (loop, x, y), ours less SC2's."""
    at = CASES[job[1]].walk.at
    return [(k + 1, e[0] - q[0], e[1] - q[1]) for k, ((_, e, _), q) in enumerate(zip(walked(job), at[1:])) if e != q]


def write_steps(pool, path):
    """For PathFinderTest: a line for each walk, base, h for home, first patch, patch; then for each loop SC2's place, what the script
    steers for, where it ends (0 0 when the step keeps the speed of an earlier order, which the game code does not do)."""
    with open(path, 'w') as f:
        for c, steps in zip(CASES, pool.map(walked, [('now', i) for i in range(len(CASES))], chunksize=40)):
            w = c.walk
            f.write('%s %s %d %d|%s\n' % ('bottom' if w.bottom else 'top', 'h' if w.home else 'o', w.first, w.patch,
                    ';'.join('%d %d %d %d %d %d' % (*p, *aim, *((0, 0) if kept else e)) for p, (aim, e, kept) in zip(w.at, steps))))


def way(c): return ('' if c.source is None else 'P%d ' % c.source) + ('home from P%d' % c.walk.patch if c.walk.home else 'to P%d' % c.walk.patch)


def start(c):
    """The patch a walk from rest starts at, from the name of the file; SC2 names it for the others."""
    if c.kind == 'rest': return c._replace(source=int(c.walk.file.split('-')[2][1:]))
    if c.walk.file.startswith('p3-right') and c.walk.loop == 46: return c._replace(source=3)
    return c


def line(c, wrong): return '%s, %s, %s loop %d, %d on map: %d of %d loops, first %s' % (
    way(c), 'bottom' if c.walk.bottom else 'top', c.walk.file, c.walk.loop, c.walk.workers, len(wrong), len(c.walk.at) - 1, wrong[:3])


def score(found):
    for k, title in KINDS.items():
        g = [r for c, r in zip(CASES, found) if c.kind == k]
        print('   %-15s %3d of %4d walks wrong, %4d loops' % (title, sum(map(bool, g)), len(g), sum(map(len, g))))
    print('   %-15s %3d of %4d walks wrong, %4d loops' % ('all', sum(map(bool, found)), len(found), sum(map(len, found))))


def left_out():
    print('   not compared, by reason (a walk recorded twice counts twice):')
    for k, n in sorted(now.LEFT_OUT.items()): print('   %6d %s' % (n, k))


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
LADDER = os.path.normpath(os.path.join(HERE, *['..'] * 5, 'docs', 'sc2-worker-ladder.md'))
BEGIN, END = '<!-- progress: written by compare-walks.py --pin -->', '<!-- end of progress -->'


def against_game(found, tell=True):
    """Both sides on the walks under one order. A walk recorded twice loop for loop counts once, and the two sides may name another copy.
    Gives back what may not be: walks that are right in the game and wrong in the script, or in its list and not read here."""
    at = lambda w: (w.bottom, w.home, w.patch, tuple(map(tuple, w.at)))
    name = lambda w: (w.file.replace('-run1', ''), w.tag, w.loop, w.home, w.patch)
    script, copies = {}, {name(w): at(w) for w in TWICE}
    both_ways = set(copies.values())   # sent on, and one order for the game's list: see TWICE
    for c, r in zip(CASES, found):
        if c.kind in ('one', 'rest') or at(c.walk) in both_ways: script[at(c.walk)] = (c, r)
    game, unknown = {}, []
    with open(os.path.join(HERE, 'walk-differences-noenemy.txt')) as f:
        for l in f:
            m = re.match(r'\d+ on map, (\S+) worker (\d+) loop (\d+) (to|home from) P(\d): (.*)', l)
            if m: game[m[1], int(m[2]), int(m[3]), m[4] != 'to', int(m[5])] = len(m[6].split())
    for c, _ in script.values(): copies[name(c.walk)] = at(c.walk)
    wrong = {}
    for k, loops in game.items():
        if k in copies: wrong[copies[k]] = loops
        else: unknown.append((k, loops))
    won, lost = [k for k in wrong if not script[k][1]], [k for k in script if script[k][1] and k not in wrong]
    both = [k for k in wrong if script[k][1]]
    bad = ['LOST AGAINST THE GAME ' + line(*script[k]) for k in lost] + ['NOT AMONG THE WALKS OF THE SCRIPT %s' % (u,) for u in unknown]
    if not tell: return len(won), len(both), bad
    print('walks under one order: %d. Wrong in the game %d, in the script %d' % (len(script), len(game), sum(bool(r) for _, r in script.values())))
    print('the game wins %d walks, loses %d; wrong in both %d, of these with fewer wrong loops %d, as many %d, more %d' % (
        len(won), len(lost), len(both), *(sum(o(len(script[k][1]), wrong[k]) for k in both) for o in (int.__lt__, int.__eq__, int.__gt__))))
    print('wrong loops on these walks: game %d, script %d' % (sum(game.values()), sum(len(r) for _, r in script.values())))
    for title, ks in ('won', won), ('lost', lost), ('wrong in both', both):
        print('  ', title + ':', ', '.join('%s %d' % x for x in collections.Counter(way(script[k][0]) for k in ks).most_common()) or '-')
    for k in lost: print('   LOST', line(*script[k]))
    for k in both:
        if len(script[k][1]) > wrong[k]: print('   worse, game %d:' % wrong[k], line(*script[k]))
    for k, n in unknown: print('   not among the walks of the script:', *k, '%d loops' % n)


def named(found):
    """The fault behind each wrong walk."""
    out, half = {}, now.PARTS['half']
    for i, r in enumerate(found):
        if not r: continue
        cut = False
        if len(r) == 1 and half:   # one wrong loop: is it right when the step is cut back instead of halved?
            now.PARTS['half'] = 2
            cut = r[0][0] not in {x[0] for x in judge(('now', i))}
            now.PARTS['half'] = half
        w = CASES[i].walk
        out[i] = facts.fault(way(CASES[i]), now.name(w, now.follow(w)[r[0][0] - 1]), r, cut, w.bottom)
    return out


def progress(found):
    """The levels and the open faults, as they stand in the ladder."""
    count = lambda kinds: (sum(bool(r) for c, r in zip(CASES, found) if c.kind in kinds), sum(c.kind in kinds for c in CASES))
    faults, loops = collections.Counter(named(found).values()), collections.Counter()
    for i, n in named(found).items(): loops[n] += len(found[i])
    won, _, bad = against_game(found, tell=False)
    game = won + len(bad)
    state = lambda n: '**reached**' if n == 0 else '%d to go' % n
    level = [('1', 'Nexus to patch and home', '%d of %d walks' % count(['one']), state(count(['one'])[0])),
             ('2', 'Sent from patch to patch by the recorder', '%d of %d' % count(['rest', 'ours']), state(count(['rest', 'ours'])[0])),
             ('3', 'Sent on by SC2, up to 38 workers', '%d of %d' % count(['sc2']), state(count(['sc2'])[0])),
             ('4', 'The same rules in the game code, small rules gone', '%d walks right in one and wrong in the other' % game, state(game))]
    out = ['| Level | Reached when no walk is wrong any more | Wrong now | State |', '|---|---|---|---|'] + ['| %s | %s | %s | %s |' % l for l in level]
    out += ['', '| Fault | What is wrong | Walks | Loops | State |', '|---|---|---|---|---|']
    out += ['| %s | %s | %d | %d | %s |' % (n, what, faults[n], loops[n], s) for n, what, s, _ in facts.FAULTS if faults[n]]
    return out + ['| **All** | %d of %d recorded walks are exact | **%d** | **%d** | |' % (len(found) - sum(map(bool, found)), len(found), sum(map(bool, found)), sum(map(len, found)))]


def ladder(block=None):
    """The progress table in the ladder; with a block it is written."""
    with open(LADDER) as f: text = f.read()
    a, b = text.index(BEGIN) + len(BEGIN), text.index(END)
    if block is None: return text[a:b].strip().split('\n')
    with open(LADDER, 'w') as f: f.write(text[:a] + '\n' + '\n'.join(block) + '\n' + text[b:])


def pinned(found):
    """One line for each walk that is wrong: its name, its fault and how many loops."""
    name = named(found)
    return {'%s | %s | %s | loop %d | tag %d | %s' % (way(c), 'bottom' if c.walk.bottom else 'top', c.walk.file, c.walk.loop, c.walk.tag, KINDS[c.kind]): (name[i], len(found[i]))
            for i, c in enumerate(CASES) if found[i]}


def path(i): return now.follow(CASES[i].walk)


def check(found, write):
    is_now, before, were, left = pinned(found), {}, 0, {}
    assert len(is_now) == sum(map(bool, found)), 'two walks share a name'
    if os.path.exists(OPEN):
        with open(OPEN) as f:
            for l in f:
                if l[0] == '#' or not l.strip(): continue
                k, name, n = l.rstrip('\n').rsplit(' | ', 2)
                if k == 'walks read': were = int(n)
                elif k == 'left out': left[name] = int(n)
                else: before[k] = name, int(n)
    if were > len(found): sys.exit('FAILED: only %d walks read, %d before: recordings are missing' % (len(found), were))
    worse = [k for k in is_now if is_now[k][1] > before.get(k, ('', 0))[1]]
    other = [k for k in is_now if k in before and is_now[k] != before[k] and k not in worse]
    better = [k for k in before if k not in is_now]
    for k in worse: print('   %s %s: %s, %d loops wrong, %d in the list' % ('WORSE' if k in before else 'LOST', k, *is_now[k], before.get(k, ('', 0))[1]))
    for k in better + other: print('   changed %s: %s now, %s in the list' % (k, is_now.get(k, 'exact'), before[k]))
    broken = []
    with mp.get_context('fork').Pool(max(2, mp.cpu_count() - 2)) as pool: paths = pool.map(path, range(len(CASES)), chunksize=40)
    facts.PATHS.update((id(c.walk), p) for c, p in zip(CASES, paths))
    for wrong, title in (facts.order(now, now.recordings()), facts.mesh(now), facts.same_way(SENT_ON), facts.sides(now, CASES), facts.over_p5(now, CASES), facts.side_doors(now, CASES), facts.out_of_p3(now, CASES), facts.last_leg(now, CASES), facts.let_go(now, CASES), facts.p2_point(now, CASES), facts.points(now, CASES), facts.from_rest(CASES), facts.equal(now, CASES), facts.too_long(now, CASES), ideas.check(FILE, DOC, IDEAS)):
        print('   %s %s' % ('BROKEN' if wrong else 'holds ', title))
        for b in wrong[:8]: print('      FINDING BROKEN', b)
        broken += wrong
    if write:
        if broken: sys.exit('FAILED: nothing written while a finding is broken')
        with open(OPEN, 'w') as f:
            f.write('# Walks path-finder.py does not get right yet: way | base | recording | first loop | worker | kind | fault | wrong loops.\n'
                    '# All others are exact and stay so: compare-walks.py --check. Written by compare-walks.py --pin; a new line is a lost walk or a new recording.\n')
            f.write('walks read | all | %d\n' % len(found))
            f.writelines('left out | %s | %d\n' % k for k in sorted(now.LEFT_OUT.items()))
            f.writelines('%s | %s | %d\n' % (k, *v) for k, v in sorted(is_now.items()))
        ladder(progress(found))
        print('written: %d walks, %d loops%s' % (len(is_now), sum(map(len, found)), '; %d are new or worse, name them in the commit message' % len(worse) if worse else ''))
        return
    if not os.path.exists(PARTS) or ideas.state(FILE) not in open(PARTS).readline():
        sys.exit('FAILED: path-finder-parts.txt was counted with another state of the script or of the recordings: run --parts and commit')
    if left != now.LEFT_OUT:
        left_out()
        sys.exit('FAILED: other walks are left out than path-finder-open.txt says (reason: listed, now): %s' % {
            k: (left.get(k, 0), now.LEFT_OUT[k]) for k in sorted({*left, *now.LEFT_OUT}) if left.get(k, 0) != now.LEFT_OUT[k]})
    stale = ladder() != progress(found)
    if stale: print('   the progress table in the ladder is not the one of today')
    if broken or worse or better or other or stale: sys.exit('FAILED' if broken or worse else 'FAILED, only because something is better or the table is old: run --pin and commit')
    print('OK: every finding holds, no walk is worse, the ladder shows the state of today')


def part_job(a):
    parts, idx = a
    now.PARTS.update(BASE)
    now.PARTS.update(parts)
    now.NETS.clear()
    return [(i, len(judge(('now', i)))) for i in idx]


BASE = dict(now.PARTS)


def parts_table():
    """Is every rule needed? Writes path-finder-parts.txt; docs/sc2-path-finder.md says what each part is."""
    groups = collections.defaultdict(list)
    for i, c in enumerate(CASES): groups[c.walk.bottom, c.walk.home, c.walk.patch].append(i)   # one mesh each
    changes = [{}] + now.ABLATE
    jobs = [(n, c, g) for n, c in enumerate(changes) for g in groups.values()]
    wrong = [{} for _ in changes]
    with mp.get_context('fork').Pool(max(2, mp.cpu_count() - 2)) as pool:
        for (n, _, _), r in zip(jobs, pool.map(part_job, [j[1:] for j in jobs], chunksize=1)): wrong[n].update(r)
    base, idle, lines = wrong[0], [], []
    for c, w in zip(changes[1:], wrong[1:]):
        lost, more = sum(bool(w[i]) and not base[i] for i in base), sum(w.values()) - sum(base.values())
        lines.append('%-15s | won %d | lost %d | wrong loops %+d' % (' '.join('%s=%s' % x for x in c.items()), sum(bool(base[i]) and not w[i] for i in base), lost, more))
        print(lines[-1])
        if not lost and more <= 0: idle.append(c)
    with open(PARTS, 'w') as f:
        f.write('# Every rule of path-finder.py %s switched off or changed, %d walks, %d wrong loops with all of them: part | exact walks won | lost | wrong loops. Written by compare-walks.py --parts.\n' % (
            ideas.state(FILE), len(base), sum(base.values())))
        f.writelines(l + '\n' for l in lines)
    if idle: sys.exit('FAILED: no walk needs %s' % idle)


def idea_job(a):
    name, idx = a
    return name, [(i, len(judge((name, i)))) for i in idx]


IDEAS, PARTS = os.path.join(HERE, 'path-finder-ideas.txt'), os.path.join(HERE, 'path-finder-parts.txt')
DOC = os.path.join(os.path.dirname(LADDER), 'sc2-dead-ends.md')


def try_ideas():
    """Every failed idea once more, on the script as it is now."""
    with open(FILE) as f: source = f.read()
    for n, (row, title, edits) in enumerate(ideas.IDEAS): FINDERS[n] = ideas.changed(source, FILE, edits, title)
    between = [i for i, c in enumerate(CASES) if c.source is not None and not c.walk.home]
    others = sorted(set(range(len(CASES))) - set(between))[::8]
    groups = collections.defaultdict(list)
    for i in between + others: groups[CASES[i].walk.bottom, CASES[i].walk.home, CASES[i].walk.patch].append(i)   # one mesh each
    jobs = [(name, g[k::3]) for name in FINDERS for g in groups.values() for k in range(3) if g[k::3]]
    found = {name: {} for name in FINDERS}
    with mp.get_context('fork').Pool(max(2, mp.cpu_count() - 4)) as pool:
        for name, r in pool.imap_unordered(idea_job, jobs): found[name].update(r)
    base, lines, right = found['now'], [], []
    for n, (row, title, _) in enumerate(ideas.IDEAS):
        r = found[n]
        won, lost = sum(bool(base[i]) and not r[i] for i in base), sum(bool(r[i]) and not base[i] for i in base)
        lines.append('%d | %s | won %d | lost %d | wrong loops %+d' % (row, title, won, lost, sum(r.values()) - sum(base.values())))
        if won and not lost: right.append(title)
        if r == base: right.append(title + ' (changes no walk: does the idea still do anything?)')
    before = {}
    if os.path.exists(IDEAS):
        with open(IDEAS) as f: before = {tuple(l.split(' | ')[:2]): l.strip() for l in f if l[0] != '#'}
    for l in lines:
        old = before.get(tuple(l.split(' | ')[:2]))
        print('  ', l + ('' if old == l else '   (new)' if old is None else '   (was: %s)' % ' | '.join(old.split(' | ')[2:])))
    with open(IDEAS, 'w') as f:
        f.write('# Failed ideas on path-finder.py %s, %d walks: row of "What does not work" | idea | exact walks won | lost | wrong loops. Written by compare-walks.py --ideas.\n' % (ideas.state(FILE), len(base)))
        f.writelines(l + '\n' for l in lines)
    if right: sys.exit('LOOK AT THESE, they may have become right:\n   ' + '\n   '.join(right))


def main():
    args = sys.argv[1:]
    fork = mp.get_context('fork')
    missing = [f for f in now.recordings() if not os.path.exists(f)]
    if missing: sys.exit('FAILED: %d held recordings are missing, first %s' % (len(missing), missing[0]))
    fresh = sorted(set(committed()) - {os.path.relpath(f, HERE) for f in now.recordings()})
    if fresh and args[:1] == ['--pin']:
        held = [os.path.relpath(p, HERE) for p in now.recordings() if os.sep + 'noenemy' + os.sep in p]   # read before the file is opened, which empties it
        with open(now.HELD, 'w') as f:
            f.write('# Recordings of noenemy/ that path-finder.py and compare-walks.py read. Written by compare-walks.py --pin, which adds what is committed.\n')
            f.writelines(p + '\n' for p in sorted(fresh + held))
        print('%d recordings added to %s' % (len(fresh), os.path.basename(now.HELD)))
    elif fresh: print('%d committed recordings of noenemy/ are not held yet: compare-walks.py --pin' % len(fresh))
    with fork.Pool(max(2, mp.cpu_count() - 2)) as pool: CASES.extend(map(start, cases(pool)))
    if args[:1] == ['--way'] and len([a for a in args if '=' not in a]) != 3: sys.exit('--way P4 P5 or --way home P6')
    if args[:1] == ['--steps']:
        with fork.Pool(max(2, mp.cpu_count() - 2)) as pool: return write_steps(pool, args[1])
    if args[:1] == ['--parts']: return parts_table()
    if args[:1] == ['--ideas']: return try_ideas()
    parts, args = [a for a in args if '=' in a], [a for a in args if '=' not in a]
    if parts and args[:1] == ['--pin']: sys.exit('--pin takes the script as it is, with no part changed')
    if args and args[0] in ('--ways', '--way', '--check', '--pin', '--progress', '--game'):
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
    if args and args[0] == '--progress':
        left_out()
        return print('\n'.join(progress(found['now'])))
    if args and args[0] in ('--check', '--pin'):
        won, both, bad = against_game(found['now'], tell=False)
        print('   %s game code: right and wrong on the same walks as the script; %d are wrong in both' % ('BROKEN' if bad or won else 'holds ', both))
        if bad or won: sys.exit('FAILED: %d walks are right in the script only' % won + ''.join('\n' + b for b in bad[:20]))
        return check(found['now'], args[0] == '--pin')
    if args and args[0] == '--game': return against_game(found['now']) and None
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
