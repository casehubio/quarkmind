#!/usr/bin/env python3
"""
The rules of path-finder.py on walks whose order changes on the way: from the dock of patch A on to patch B (#916). Neither
path-finder.py nor RecordedWalkReplayTest reads this part of a walk; both stop where the order names another patch (#931).

  python3 sent-on-walks.py                all recordings; N=40 lists more of the wrong walks (default 25)
  python3 sent-on-walks.py p2p-sent       only files with this text in the name

The path is searched from the last position under the old order. The first step is judged on its own, three ways: from rest, with
the old speed and direction, with the old speed but turned at once. The loops after it are judged as in path-finder.py.
  SC2's own: another worker is at the dock, SC2 sends this one on. It starts again from rest. (Six are
             under this title but were sent on by the recorder before they reached a dock, the worker "abandonTag" of
             aband-chain-*; they keep their speed. compare-walks.py counts them as ours.)
  ours:      p2p-sent-*, one worker alone, ordered on by us on the loop it arrives. It keeps its speed and turns at once.
"""
import collections, glob, importlib.util, itertools, json, multiprocessing as mp, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('path_finder', os.path.join(HERE, 'path-finder.py'))
pf = importlib.util.module_from_spec(_spec)
sys.modules['path_finder'] = pf   # so that a Walk can be passed between processes
_spec.loader.exec_module(pf)

SentOn = collections.namedtuple('SentOn', 'walk source velocity')


def read(path):
    """The walks of one file after a new order, and how many it leaves out."""
    left = collections.Counter()
    with open(path) as f: root = json.load(f)
    rows = root.get('observations') if isinstance(root, dict) else None
    if not rows or 'carrying' not in rows[0] or 'tag' not in rows[0] or not any(r.get('orderTargetTag') for r in rows): return [], left
    if not root.get('opponentRemoved'): return [], left   # as in path-finder.py: a recording with a live opponent proves nothing
    bottom, on_map = rows[len(rows) // 2]['y'] < 104, collections.Counter(r['gameLoop'] for r in rows)
    patch_of, workers = {}, collections.defaultdict(list)
    for tag, v in (root.get('patchPositions') or {}).items():
        x, y = (v[0], v[1]) if isinstance(v, list) else (v['x'], v['y'])
        if (x, 208 - y if bottom else y) in pf.PATCHES: patch_of[int(tag)] = pf.PATCHES.index((x, 208 - y if bottom else y))
    for r in rows:
        workers[r['tag']].append((r['gameLoop'], pf.fp(r['x']), pf.fp(r['y']), patch_of.get(r.get('orderTargetTag') or 0, -1), r['carrying']))
    out = []
    for tag, r in workers.items():
        for i in range(2, len(r)):
            a, b = r[i - 1][3], r[i][3]
            if a < 0 or b < 0 or a == b or r[i][4] or r[i][0] - r[i - 2][0] != 2: continue
            j = i
            while j + 1 < len(r) and r[j + 1][0] == r[j][0] + 1 and r[j + 1][3] == b and not r[j + 1][4] and r[j + 1][1:3] != r[j][1:3]: j += 1
            if j - i < 2:   # already inside B's outline (P3 to P0, P6 to P2), or cut off
                left['sent on: under 3 loops'] += 1
                continue
            walk = pf.Walk(pf.re.sub(r'(-run1)?\.json$', '', os.path.basename(path)), tag, r[i - 1][0], bottom, False, b, b,
                           max(on_map[q[0]] for q in r[i - 1:j + 1]), tuple(q[1:3] for q in r[i - 1:j + 1]))
            out.append(SentOn(walk, a, (r[i - 1][1] - r[i - 2][1], r[i - 1][2] - r[i - 2][2])))
    return out, left


def judge(s):
    """Which ways of starting give SC2's first step, and the loops after it that differ."""
    w, aims, boxes = s.walk, pf.follow(s.walk), []
    for i, (x, y) in enumerate(pf.PATCHES):
        y = 208 - y if w.bottom else y
        if i != w.patch: boxes.append((pf.fp(x - 1), pf.fp(x + 1), pf.fp(y - .5), pf.fp(y + .5)))

    def off(i, take):
        p, q, (x, y) = w.at[i], w.at[i + 1], aims[i]
        dx, dy = take((x - p[0], (pf.MIRROR - y if w.bottom else y) - p[1]))
        e = p[0] + dx, p[1] + dy
        for b in boxes: e = pf.kept_off(e, b)
        return e[0] - q[0], e[1] - q[1]

    def turned(to):
        u, speed = pf.normalise(*to), max(40, min(720, pf.length(*s.velocity) + 40))
        return pf.cut(u[0] * speed, 4096), pf.cut(u[1] * speed, 4096)
    ways = {'from rest': lambda to: pf.step((0, 0), to, 1), 'speed and direction kept': lambda to: pf.step(s.velocity, to, 1), 'speed kept, turned at once': turned}
    first, wrong = [k for k, take in ways.items() if off(0, take) == (0, 0)], []
    for i in range(1, len(aims)):
        (px, py), p, q, (x, y) = w.at[i - 1], w.at[i], w.at[i + 1], aims[i]
        e = pf.next_place(p, (p[0] - px, p[1] - py), (x - p[0], (pf.MIRROR - y if w.bottom else y) - p[1]), q, boxes)
        if e != q: wrong.append((i + 1, e[0] - q[0], e[1] - q[1]))
    return s, first, wrong, ' > '.join(k for k, _ in itertools.groupby(pf.name(w, p) for p in aims))


def main():
    part = sys.argv[1] if len(sys.argv) > 1 else ''
    files = [f for f in sorted(glob.glob(os.path.join(HERE, '*.json'))) if not os.path.basename(f).startswith('em-') and part in os.path.basename(f)]
    with mp.Pool(max(2, mp.cpu_count() - 2)) as pool:
        different = {}
        for s in sorted((s for ss, _ in pool.map(read, files, chunksize=2) for s in ss), key=lambda s: (s.walk.workers, s.walk.file, s.walk.tag, s.walk.loop)):
            different.setdefault((s.walk.bottom, s.source, s.walk.patch, s.velocity, s.walk.at), s)
        found = pool.map(judge, list(different.values()), chunksize=20)
    for title, use in (("SC2's own", lambda s: 'p2p-sent' not in s.walk.file), ('ours', lambda s: 'p2p-sent' in s.walk.file)):
        g = [x for x in found if use(x[0])]
        if not g: continue
        print('%s: %d different walks, %d differ after the first step, on %d of %d loops' % (
            title, len(g), sum(bool(x[2]) for x in g), sum(len(x[2]) for x in g), sum(len(x[0].walk.at) - 2 for x in g)))
        for k, v in collections.Counter(' or '.join(x[1]) or 'nothing' for x in g).most_common(): print('   first step fits %s: %d' % (k, v))
    for s, _, wrong, way in sorted((x for x in found if x[2]), key=lambda x: (x[0].walk.workers, len(x[2]), x[0].walk.file))[:int(os.environ.get('N', 25))]:
        w = s.walk
        print('   %d on map, %s %s loop %d P%d to P%d: %d wrong, first %s; %s' % (w.workers, w.file, 'bottom' if w.bottom else 'top', w.loop, s.source, w.patch, len(wrong), wrong[:3], way))


if __name__ == '__main__': main()
