#!/usr/bin/env python3
"""
Are the recordings without an enemy what they say they are (#899)? Reads only. RecordingScriptsTest runs it in the Maven build.

  python3 check-recordings.py          the recordings held in path-finder-recordings.txt; exit code 1 if one is not in order
  python3 check-recordings.py --all    all files of noenemy/, also those not committed yet: for a recording session

Checked for each file, counted from the rows and not taken from the name:
  enemy     opponentRemoved is true; one town hall, and nothing but what a town hall trains; nothing at all before it can have
            trained something; where the file lists the units (enemyKilled), none was there for longer than a kill takes (1 loop)
  base      the nexus stands on the base the name says
  patches   all 8 patches are known, at the 8 known places
  workers   as many different workers as -Dtrace.workers asked for
  loops     no loop is missing between the first and the last (sweeps and timed arrivals record parts on purpose)
  no rows   a file without rows per loop holds what it is there for instead (NO_ROWS)
  options   all launches of one set-up have the same options, except -Dpick.skipbase and the random seed: one scenario may have many seeds

And over all of them: the enemy has no effect. Launches of one set-up on one base are compared loop by loop. Two launches may
part early, when chance decides which worker is first at a dock. None may part once an enemy unit has been there.
"""
import collections, glob, json, multiprocessing as mp, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
HELD = os.path.join(HERE, 'path-finder-recordings.txt')
PATCHES = {(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)}
# town hall: what it trains, and the first loop on which a trained unit was ever seen
TRAINS = {'PROTOSS_NEXUS': ({'PROTOSS_PROBE'}, 290), 'TERRAN_COMMAND_CENTER': ({'TERRAN_SCV'}, 290), 'ZERG_HATCHERY': ({'ZERG_EGG', 'ZERG_LARVA'}, 243)}
FIRST_ENEMY = min(loop for _, loop in TRAINS.values())
NAME = re.compile(r'(.*)-(top|bot)-([a-z])-run1\.json$')
IN_PARTS = re.compile(r'sweep-|push-')
# recordings that ask SC2 once or note a few loops for each worker: where their data is, and the field with the last loop
NO_ROWS = {'first-delivery-timing': ('probes', 'firstDeliveryLoop'), 'pathdist': ('fromPoints', None), 'patch-geometry-torchesaie': ('mineralPatches', None)}


def read(path):
    """What is wrong with one file, and its places loop by loop."""
    name, wrong = os.path.basename(path), []
    m = NAME.match(name)
    if not m: return dict(name=name, wrong=['the name is not <set-up>-<top|bot>-<letter>-run1.json'])
    with open(path) as f: d = json.load(f)
    rows = d.get('observations') or []
    kind, field = NO_ROWS.get(m[1], ('observations', None))
    if not d.get(kind): wrong.append('no rows' if kind == 'observations' else 'no ' + kind)
    last = max([r['gameLoop'] for r in rows] + [r.get(field) or 0 for r in d.get(kind) or [] if field], default=0)
    if d.get('opponentRemoved') is not True: wrong.append('LIVE ENEMY: opponentRemoved is not true')
    seen = set(d.get('enemySeen') or [])
    halls = seen & set(TRAINS)
    if len(halls) != 1: wrong.append('LIVE ENEMY: not one town hall: %s' % sorted(seen))
    else:
        trains, first = TRAINS[next(iter(halls))]
        if seen - halls - trains: wrong.append('LIVE ENEMY: %s' % sorted(seen - halls - trains))
        # a file can go on for a few loops after its last row
        elif seen - halls and last < first - 5: wrong.append('LIVE ENEMY: %s in a recording that ends at loop %d, before a town hall can have trained one' % (sorted(seen - halls), last))
    if 'enemyKilled' in d:
        if {t for t, _, _ in d['enemyKilled']} != seen - halls: wrong.append('LIVE ENEMY: enemyKilled and enemySeen do not fit')
        for t, a, b in d['enemyKilled']:
            if b - a > 1: wrong.append('LIVE ENEMY: %s from loop %d to %d' % (t, a, b))
    bottom = d['thPosition'][1] < 104
    if bottom != (m[2] == 'bot'): wrong.append('the nexus stands on the other base')
    if 'patchPositions' in d:
        at = {k: tuple(v[:2]) for k, v in d['patchPositions'].items()}
        if {(x, 208 - y if bottom else y) for x, y in at.values()} != PATCHES: wrong.append('not the 8 patches: %s' % sorted(at.values()))
    else:   # HarvestInterruptProfilerTest names its one patch only
        at = {}
        x, y = d['targetPatchPosition'][:2]
        if (x, 208 - y if bottom else y) not in PATCHES: wrong.append('no known patch at (%s, %s)' % (x, y))
    asked = (d.get('options') or {}).get('trace.workers')
    tags = {r['tag'] for r in rows}
    if d.get('options') is None: wrong.append('no options')
    if asked and int(asked) != len(tags): wrong.append('%s workers asked for, %d recorded' % (asked, len(tags)))
    loops = sorted({r['gameLoop'] for r in rows})
    if not IN_PARTS.match(name) and any(b - a != 1 for a, b in zip(loops, loops[1:])): wrong.append('loops are missing')
    by = collections.defaultdict(list)
    for r in rows: by[r.get('round', 0), r['gameLoop']].append((r['x'], r['y'], bool(r.get('carrying')), at.get(str(r.get('orderTargetTag'))) or ()))
    options = {k: v for k, v in (d.get('options') or {}).items() if k != 'pick.skipbase' and not k.endswith('.file')}
    return dict(name=name, wrong=wrong, setup=(m[1], m[2]), hall=''.join(halls), options=options, places={k: hash(tuple(sorted(v))) for k, v in by.items()}, last=last)


def parting(a, b):
    """The first loop on which two launches differ, None if they never do. Which worker is where does not count."""
    both = a['places'].keys() & b['places'].keys()
    return min((k[1] for k in both if a['places'][k] != b['places'][k]), default=None)


def launches(files):
    """set-up and base: (launches, the first loop on which two of them part or None). For the index."""
    groups = collections.defaultdict(list)
    for f in files:
        if 'setup' in f: groups[f['setup']].append(f)
    return {k: (len(g), min((p for i, a in enumerate(g) for b in g[i + 1:] if (p := parting(a, b)) is not None), default=None)) for k, g in groups.items()}


def held():
    with open(HELD) as f: return [os.path.join(HERE, l.strip()) for l in f if l.strip() and l[0] != '#']


def read_all(paths):
    # one hash seed for all: the workers are forked
    with mp.get_context('fork').Pool(max(2, mp.cpu_count() - 4)) as pool: return pool.map(read, paths, chunksize=4)


def main():
    paths = sorted(glob.glob(os.path.join(HERE, 'noenemy', '*.json'))) if sys.argv[1:] == ['--all'] else held()
    gone = [p for p in paths if not os.path.exists(p)]
    files = read_all([p for p in paths if os.path.exists(p)])
    wrong = ['%s: %s' % (os.path.basename(p), 'is gone') for p in gone] + ['%s: %s' % (f['name'], w) for f in files for w in f['wrong']]
    groups = collections.defaultdict(list)
    for f in files:
        if 'setup' in f: groups[f['setup']].append(f)
    options = collections.defaultdict(set)
    for (setup, _), g in groups.items():
        for f in g: options[setup].add(json.dumps({k: v for k, v in f['options'].items() if k != 'starcraft.sc2.random-seed'}, sort_keys=True))   # one scenario, many seeds
    wrong += ['%s: launches with different options: %s' % (s, sorted(o)) for s, o in options.items() if len(o) > 1]
    equal = early = races = 0
    latest = (0, '')
    for (setup, base), g in groups.items():
        for i, a in enumerate(g):
            for b in g[i + 1:]:
                p = parting(a, b)
                if p is not None and p >= FIRST_ENEMY: wrong.append('%s and %s part at loop %d, after an enemy unit was there: does the enemy have an effect after all?' % (a['name'], b['name'], p))
                elif p is not None: early, latest = early + 1, max(latest, (p, a['name']))
                else:
                    equal += 1
                    if a['hall'] != b['hall'] and min(a['last'], b['last']) >= 300: races += 1
    print('%d recordings, %d set-ups. Pairs of launches: %d equal on every loop, %d part, the last one at loop %d (%s)' % (len(files), len(options), equal, early, *latest))
    print('the enemy has no effect: %d pairs against different races that run past loop 300 are equal on every loop' % races)
    if len(files) >= 870 and races < 58: wrong.append('only %d pairs against different races are equal, 58 on 2026-12-28' % races)
    if len(files) < 870: wrong.append('only %d recordings, 870 on 2026-12-28' % len(files))
    for w in wrong[:40]: print('   ' + w)
    if wrong: sys.exit('FAILED: %d faults' % len(wrong))
    print('OK')


if __name__ == '__main__': main()
