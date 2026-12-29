#!/usr/bin/env python3
"""
Index of the per-loop SC2 recordings: this directory, and noenemy/ as far as path-finder-recordings.txt holds it. Everything in
it is counted from the rows, not taken from the file names: some names are wrong (sustained-order-16w holds 23 workers).
A recording with a live enemy is no evidence (hard gate in CLAUDE.md): such files stand in a part of their own, their walks are
not counted, and --walks leaves them out.

  python3 index-recordings.py                          rewrite docs/sc2-recordings-index.md
  python3 index-recordings.py --check                  exit 1 if the index is not the one of today (RecordingScriptsTest runs it)
  python3 index-recordings.py --walks [filters]        list the walks that match, one per line, for analysis

Filters:  --alone            nobody else on the map during the walk
          --max-workers N    at most N workers on the map
          --to P4 | home     where it ends
          --from x,y         where it starts, within 0.05 tiles, in the top base's frame
          --base top|bottom
          --file TEXT        part of the file name
          --repeats          also launches in which every worker was at the same place on every loop as in another one

A walk is complete: it starts from rest or at a deposit or pickup, ends at rest or with one, has a row for every loop,
and its order (where recorded) names one patch throughout. Positions print in tiles, loops as SC2's game loops.
Bottom-base rows are mirrored (y -> 208 - y) so both bases compare directly.
"""
import argparse, collections, glob, hashlib, importlib.util, json, math, os, re, signal, sys
from concurrent.futures import ProcessPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('check_recordings', os.path.join(HERE, 'check-recordings.py'))
checked = importlib.util.module_from_spec(_spec)
sys.modules['check_recordings'] = checked   # its functions run in forked workers, which look them up by this name
_spec.loader.exec_module(checked)
OUT = os.path.join(HERE, '../../../../../docs/sc2-recordings-index.md')
PATCHES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]

# (name pattern, title, what was done and what it is for). First match wins.
FAMILIES = [
    (r'(debug-create-1w|lone|one-worker)', 'One worker, one patch',
     'One created probe, sent once to one patch, then left alone for whole mining cycles. p0..p7 cover every patch. The '
     'base for walking, rounding, braking, aim, stopping and deposit. `far` goes to P7, `mid` to P6. lone: from a chosen start tile.'),
    (r'p2p-', 'One worker, from patch to patch',
     'p2p-KIND-pA-pB-base, one launch each (`PatchToPatchWalkProfilerTest`, #916). rest: created where a lone worker docks at patch A and sent to B. sent: '
     'walks from the nexus to A and is ordered to B on the loop it arrives at the dock; its order changes on the way, so that walk is not counted here as a '
     'complete one. It keeps its speed then, while a worker SC2 itself sends on at a dock starts again from rest.'),
    (r'p3-right-', 'From the right side of P3 to P0 and to P4',
     'p3-right-NN-base, NN = 00 to 39: 40 starts from P3\'s lower right corner up its right side (#916). One or two probes, one to P0 and one to P4, each '
     'sent once. For which side of P0 SC2 goes in by, and where it changes from below P5 to over it.'),
    (r'(gate1-1w|walk-crossing|mineral-1w)', 'One worker, other single runs',
     'gate1-1w: P0 with order targets. walk-crossing: does a probe go round a neighbour patch. mineral-1w-facing: with facing.'),
    (r'corner-', 'Several workers at chosen starts, each to its own patch',
     'For the corner points (physics doc, rung 1i): every start is chosen so that its line to the patch passes the neighbour\'s corner at a '
     'chosen distance (`-Dtrace.spawns`). Use the first walks; after that the workers meet at the patches. corner-s1-a: 10 of the 17 starts lie on '
     'the far side of the nexus and are of no use. corner-s3-c: second launch of corner-s3-b.'),
    (r'push-', 'Many short rounds: probes created beside a patch corner',
     'For the push out to 1024 fp from a footprint (physics doc, "Nobody comes nearer", #898; `ClearancePushProfilerTest`). Each row names its `round`; the '
     'probes are removed after every round, so no walk is complete. push-rest: 5 probes a round, 14 loops (the ones below P0 start on the wrong side and '
     'are of no use). push-alone: one probe a round, 20 loops. push-placed: 3 probes a round created inside the 1024 fp, one loop: where SC2 puts them.'),
    (r'(mineral-obstacle|nexus-obstacle)', 'One worker, moved past an obstacle',
     'MOVE orders back and forth past a mineral patch or the nexus. No mining.'),
    (r'interrupt', 'One worker, pulled off a harvest',
     'The number is the loops of harvest before a MOVE order (-1: none). Shows that progress is lost.'),
    (r'start-12w', 'The real game start', 'SC2\'s own 12 workers from loop 0, nothing sent by us. A check, not a source of rules.'),
    (r'(gate1|group|repeat|side|gather)', 'N workers sent to one patch on one loop',
     'gate1: P0, one command each. group: one command for all. side: P1 to P7. repeat: five identical launches, to see '
     'what SC2 randomises. For who docks, who is sent on and to where.'),
    (r'(debug-create|dock-slots|redistrib|contention|reroute|clean-\d+w)', 'N created workers sent to one patch, or left to themselves',
     'debug-create-Nw: to P0, -mid to P6, -far to P7, -pN to that patch. contention and reroute: 2, 3 and 4 workers on one patch. clean-Nw: N created workers.'),
    (r'pre-', 'Some patches taken first, then N workers to one patch', 'The name gives the taken patches, the target and N.'),
    (r'pick', 'Two workers: where does the second go', 'pick-pI-sS-baseN: patch I, start spot S. One leave per launch.'),
    (r'(arrive|timed|clean-chain)', 'Timed arrival at an occupied dock, other patches empty',
     'A test worker arrives with a chosen number of loops left on the harvest. unq: the occupant found the patch idle. chain: it had queued.'),
    (r'(fill|ctl)', 'Timed arrival, other patches taken', 'As before with a worker on 6 or 7 other patches. q/r: loops left at arrival. ctl and w1: one more worker still walking to the patch.'),
    (r'(rot|wait|p3rot|fix-|fixunq|p3chain|x25|four|cal-p3|aband)', 'The stay-or-leave limit at 24, 25 and 26 loops',
     'Single launches at the limit. fix and p3chain: same start tile for every role on every launch. aband: a patch mined and '
     'then left. four: four workers. cal-p3: walk times only.'),
    (r'(sweep|pathdist)', 'Which patch is picked, many arrivals per launch',
     'A new test worker per arrival, removed after it. Names give the origin patch and base. The rows cover only the time around each '
     'arrival. pathdist: SC2\'s own path distances.'),
    (r'(like-for-like|sustained|order-trace|production|clean-|mineral-|rebalance|first-delivery)', 'Full mineral lines',
     'Production or a full line. For checks of the finished emulator only. The column Orders says which have order targets.'),
    (r'(em-traces|patch-geometry)', 'Not SC2 worker recordings', 'em-traces is output of the emulator. patch-geometry lists patch positions.'),
]

USE = [
    ('How a worker walks, brakes, stops, deposits', 'One worker, one patch', '`--walks --alone --to P4`'),
    ('The same walk seen again, to tell rule from chance', 'repeat, group, side', '`--walks --to P4 --from 126.848,161.367`'),
    ('Who gets a dock when several arrive', 'N workers sent to one patch on one loop', ''),
    ('Whether a worker waits or leaves', 'Timed arrival, both kinds; the limit at 24 to 26', ''),
    ('Which patch it goes to next', 'pick, sweep', ''),
    ('Whether the finished emulator is right', 'The real game start, then full mineral lines', ''),
]


def tiles(v): return round(v * 4096) / 4096


def load(path):
    with open(path) as f: return json.load(f)


def outlines(x, y, reach=.3751):
    """The patches whose dock outline the point is in. Outlines of neighbours overlap."""
    return {i for i, (px, py) in enumerate(PATCHES) if math.hypot(max(abs(x - px) - 1, 0), max(abs(y - py) - .5, 0)) <= reach}


def inferred(last, before, told=None):
    """
    Patch a worker without a recorded order walked to, or None when that is not certain. It stops on the first loop inside
    its own patch's outline, so a patch whose outline it was already in on the loop before is not the one.
    """
    if told is not None: return told if told in outlines(*last) else None
    left = outlines(*last) - outlines(*before)
    return left.pop() if len(left) == 1 else None


def analyse(path):
    name = os.path.basename(path)
    d = load(path)
    r = dict(name=name, walks=[], rows=0, clean=isinstance(d, dict) and d.get('opponentRemoved', False))
    o = (d.get('observations') or d.get('positions')) if isinstance(d, dict) else None
    if not o or 'x' not in o[0] or name.startswith('em-'):
        r['note'] = 'no worker rows'
        return r
    ys = [q['y'] for q in o]
    bottom = sum(y < 104 for y in ys) * 2 > len(ys)
    r['base'] = 'bottom' if bottom else 'top'
    loops = collections.Counter(q['gameLoop'] for q in o)
    ls = sorted(loops)
    r.update(rows=len(o), first=ls[0], last=ls[-1], gaps=sum(b - a != 1 for a, b in zip(ls, ls[1:])),
             most=max(loops.values()), least=min(loops.values()))
    tagged = 'tag' in o[0]
    by = collections.defaultdict(list)
    for q in o: by[q['tag'] if tagged else 0].append(q)
    r['tags'] = len(by)
    r['orders'] = any(q.get('orderTargetTag') for q in o)
    r['facing'] = 'facing' in o[0]
    if 'carrying' not in o[0]:
        r['hash'] = None
        return r
    r.update(guess=collections.Counter(), unsure=0)
    told = d.get('targetPatchIndex') if len(by) == 1 and not r['orders'] else None
    place = {}
    pp = d.get('patchPositions') or {}
    for k, v in pp.items():
        x, y = v[:2] if isinstance(v, list) else (v['x'], v['y'])
        y = 208 - y if bottom else y
        if (x, y) in PATCHES: place[int(k)] = PATCHES.index((x, y))
    sig = hashlib.md5()
    for tag in sorted(by, key=lambda t: (by[t][0]['gameLoop'], by[t][0]['x'], by[t][0]['y'])):
        q = by[tag]
        p = [(tiles(z['x']), 208 - tiles(z['y']) if bottom else tiles(z['y'])) for z in q]
        sig.update(repr([(z['gameLoop'] - ls[0], a) for z, a in zip(q, p)]).encode())
        c = [z['carrying'] for z in q]
        t = [z['gameLoop'] for z in q]
        i = 0
        while i < len(q) - 1:
            # from rest or from the deposit point (the cargo flag clears one loop after landing); on the first row a step of one loop's acceleration shows rest
            fresh = (math.dist(p[0], p[1]) < 45 / 4096 if i == 0 else t[i] - t[i - 1] == 1 and (p[i] == p[i - 1] or c[i + 1] != c[i]))
            if not (fresh and p[i + 1] != p[i] and t[i + 1] - t[i] == 1):
                i += 1
                continue
            j = i + 1
            while j + 1 < len(q) and p[j + 1] != p[j] and c[j + 1] == c[i + 1] and t[j + 1] - t[j] == 1: j += 1
            if j + 1 < len(q) and t[j + 1] - t[j] == 1 and j - i >= 8:
                home = c[j]
                # the deposit happens on a moving loop: the cargo is gone on the next row
                targets = {z.get('orderTargetTag') for z in q[i + 1:j + 1]} - {None}
                if home:
                    end = 'home' if not c[j + 1] else None
                elif r['orders']:
                    end = place.get(next(iter(targets))) if len(targets) == 1 else None
                    if end is not None and p[j + 1] == p[j]:
                        r['guess'][inferred(p[j], p[j - 1]) == end if inferred(p[j], p[j - 1]) is not None else None] += 1
                    if end is not None and end not in outlines(*p[j]): end = None
                else:
                    end = inferred(p[j], p[j - 1], told)
                    if end is None: r['unsure'] += 1
                if end is not None and (home or p[j + 1] == p[j] or c[j + 1]):
                    r['walks'].append((end if end == 'home' else 'P%d' % end, tag, t[i], t[j], *p[i], *p[j], max(loops[l] for l in range(t[i], t[j] + 1))))
            i = j
    r['hash'] = sig.hexdigest()
    return r


def all_files(part=''):
    """This directory, and of noenemy/ what is held: a recording session that is still writing there changes nothing."""
    return [f for f in sorted(glob.glob(os.path.join(HERE, '*.json'))) + checked.held() if part in os.path.basename(f)]


def set_ups(rs):
    """Several launches of one set-up on one base in one row, those of noenemy/ only; the others keep a row each."""
    rows = collections.defaultdict(list)
    for r in rs:
        m = checked.NAME.match(r['name'])
        rows['%s-%s' % m.groups()[:2] if m else stem(r['name'])].append(r)
    return sorted(rows.items(), key=lambda kv: natural(kv[0]))


def family(name):
    for i, (pat, *_) in enumerate(FAMILIES):
        if re.match(pat, name): return i
    return None


def stem(name): return re.sub(r'(-run1)?\.json$', '', name)


def natural(name): return [int(x) if x.isdigit() else x for x in re.split(r'(\d+)', name)]


def tables(rs, parts):
    out = []
    for i, (pat, title, text) in enumerate(FAMILIES):
        g = set_ups([r for r in rs if family(r['name']) == i])
        if not g: continue
        out += ['', '### ' + title, '', text, '', '| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |', '|---|---|---|---|---|---|---|---|']
        for name, launches in g:
            r = launches[0]
            if not r['rows']:
                out.append('| `%s` | - | %d | - | - | - | - | %s |' % (name, len(launches), r['note']))
                continue
            c = collections.Counter(w[0] for q in launches for w in q['walks'])
            most, tags, note = max(q['most'] for q in launches), max(q['tags'] for q in launches), []
            m = re.search(r'(\d+)w(?!\d)', name)
            if m and int(m[1]) != most and not name.startswith('pre-'): note.append('**name says %s workers**' % m[1])
            key = checked.NAME.match(r['name'])
            if key and parts[key.groups()[:2]][0] > 1:
                at = parts[key.groups()[:2]][1]
                note.append('equal' if at is None else 'part at loop %d' % at)
            elif r.get('same'): note.append('same positions as `%s`' % stem(r['same']))
            if any(q.get('unsure') for q in launches): note.append('%d walks to an uncertain patch left out' % sum(q.get('unsure', 0) for q in launches))
            if any(q['gaps'] for q in launches): note.append('%d breaks in the loops' % sum(q['gaps'] for q in launches))
            out.append('| `%s` | %s | %d | %d-%d | %d%s | %s | %s | %s |' % (
                name, r['base'], len(launches), min(q['first'] for q in launches), max(q['last'] for q in launches), most, ' (%d)' % tags if tags > most else '',
                'yes' if r['orders'] else 'no', ', '.join('%s x%d' % (k, c[k]) for k in sorted(c)) or '-', '; '.join(note)))
    return out


def write(rs, parts):
    everything, rs = rs, [r for r in rs if r['clean']]
    g = sum((r['guess'] for r in rs if 'guess' in r), collections.Counter())
    GUESS = ('Without orders the patch is worked out from the loop on which the worker stops. Tried on the recordings that do have orders: right %d, wrong %d, '
             'uncertain %d. Uncertain walks are left out.' % (g[True], g[False], g[None]))
    out = ['# SC2 recordings index', '',
           'Per-loop recordings in `quarkmind-sc2/src/test/resources/profiler/` and its folder `noenemy/`. **Generated: do not edit.** Regenerate after '
           'adding a recording:', '', '```bash', 'python3 quarkmind-sc2/src/test/resources/profiler/index-recordings.py', '```', '',
           'The numbers are counted from the rows; only the text under each heading is written by hand (in the script). Start here before '
           'asking for a new recording. Per-tick economy recordings are in `calibration-catalogue.md`.', '',
           '## Which one do I need', '', '| Question | Recordings | Lookup |', '|---|---|---|']
    out += ['| %s | %s | %s |' % u for u in USE]
    out += ['', 'Which workers to send in a new recording, and when: `sc2-worker-ladder.md`, "How to work".', '',
            '`index-recordings.py --walks` lists single walks with file, worker tag, loops, start and end, ready to compare with the '
            'emulator. Filters: `--alone`, `--max-workers N`, `--to P4` or `--to home`, `--from x,y`, `--base top`, `--file TEXT`.', '',
            '## Complete walks on record', '',
            'Recordings without an enemy only. Every loop recorded, one destination throughout. In brackets: different start points, both bases taken together. The '
            'columns are the most workers on the map during the walk.', '',
            '| To | 1 | 2 | 3 to 5 | 6 to 12 | 13 or more |', '|---|---|---|---|---|---|']
    band = lambda n: 0 if n == 1 else 1 if n == 2 else 2 if n <= 5 else 3 if n <= 12 else 4
    cells = collections.defaultdict(list)
    for r in rs:
        if r.get('same'): continue
        for w in r['walks']: cells[w[0], band(w[8])].append(w[4:6])
    for to in ['P%d' % i for i in range(8)] + ['home']:
        out.append('| %s | %s |' % (to, ' | '.join('%d (%d)' % (len(cells[to, b]), len(set(cells[to, b]))) if cells[to, b] else '-' for b in range(5))))
    out += ['', 'Patches, top base: ' + ', '.join('P%d (%g, %g)' % (i, *p) for i, p in enumerate(PATCHES)) + '. Nexus (124.5, 159.5). '
            'Bottom base: y becomes 208 - y.', '', '## Recordings', '',
            'Workers: the most on the map on one loop; in brackets the number of different ones when that is more. Walks: complete ones, by '
            'destination. Orders: SC2\'s own target patch is recorded. "Same positions": '
            'another launch in which every worker was at the same place on every loop; its walks are counted once in the table above. Do not count it as '
            'more evidence. A name that ends in top or bot stands for all launches of that set-up on that base (`-a-run1.json`, `-b-run1.json` and so on); its loops and '
            'walks are those of all of them. "Part at loop N": the first loop on which two of the launches differ, whoever is where. "Equal": they never do.', '',
            GUESS, '', '`worker-legs-p0-p7.txt` holds the lone walks of `one-worker-p0..p7` as steps per loop, for `RecordedLegReplayTest`; `derived-files.py` writes and checks it.']
    out += tables(rs, parts)
    marked = lambda f: load(f).get('opponentRemoved') is True
    old = sorted(glob.glob(os.path.join(HERE, 'live-enemy', '*.json')))
    here = [r['name'] for r in everything if not r['clean'] and not r['name'].startswith('em-')]
    if here or any(map(marked, old)): sys.exit('A recording with a live enemy belongs in live-enemy/, one without it does not: %s' % (here or [f for f in old if marked(f)]))
    out += ['', '## No evidence: a live enemy', '',
            '**The %d files in the folder `live-enemy/` prove nothing, at any loop** (hard gate in `CLAUDE.md`, #899): `opponentRemoved` is false or missing in them. In some of them the '
            'enemy changed our workers\' ways. No script and no test reads that folder. Never derive, score, confirm or reject a rule on it. The files are kept so that older notes can '
            'be followed; every set-up was recorded again without an enemy. `em-traces-24w-torchesaie.json` is output of the emulator, not of SC2.' % len(old)]
    return '\n'.join(out) + '\n'


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('--check', action='store_true')
    a.add_argument('--walks', action='store_true')
    a.add_argument('--alone', action='store_true')
    a.add_argument('--max-workers', type=int, default=999)
    a.add_argument('--to')
    a.add_argument('--from', dest='start')
    a.add_argument('--base')
    a.add_argument('--file', default='')
    a.add_argument('--repeats', action='store_true')
    a = a.parse_args()
    files = all_files(a.file)
    lost = [os.path.basename(f) for f in files if family(os.path.basename(f)) is None]
    if lost: sys.exit('No family for: ' + ', '.join(lost) + '. Add one to FAMILIES in index-recordings.py')
    with ProcessPoolExecutor() as pool: rs = list(pool.map(analyse, files, chunksize=4))
    seen = {}
    for r in rs:
        if r.get('hash') and seen.setdefault(r['hash'], r['name']) != r['name']: r['same'] = seen[r['hash']]
    if not a.walks:
        if a.file: sys.exit('--file goes with --walks: the index always covers all recordings')
        text = write(rs, checked.launches(checked.read_all(checked.held())))
        clean = [r for r in rs if r['clean']]
        print('%d recordings without an enemy, %d walks; %d files are no evidence' % (len(clean), sum(len(r['walks']) for r in clean), len(rs) - len(clean)))
        if a.check:
            with open(OUT) as f: sys.exit(0 if f.read() == text else 'FAILED: docs/sc2-recordings-index.md is not the one of today: run index-recordings.py and commit it')
        with open(OUT, 'w') as f: f.write(text)
        return
    at = tuple(map(float, a.start.split(','))) if a.start else None
    print('# file base tag firstLoop lastLoop to startX startY endX endY workersOnMap')
    for r in rs:
        if not r['clean'] or r.get('same') and not a.repeats: continue
        for w in r['walks']:
            if w[8] > (1 if a.alone else a.max_workers) or a.to and w[0].lower() != a.to.lower() or a.base and r['base'] != a.base: continue
            if at and math.dist(at, w[4:6]) > .05: continue
            print(stem(r['name']), r['base'], w[1], w[2], w[3], w[0], *('%.5f' % v for v in w[4:8]), w[8])


if __name__ == '__main__':
    if hasattr(signal, 'SIGPIPE'): signal.signal(signal.SIGPIPE, signal.SIG_DFL)
    main()
