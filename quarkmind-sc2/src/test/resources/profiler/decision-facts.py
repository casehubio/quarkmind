#!/usr/bin/env python3
"""
What SC2 does with a worker's order, its harvest and its patches, counted on recordings without an enemy only (rung 2 of
docs/sc2-worker-ladder.md, #902). SC2 against itself: the emulator is not asked, ArrivalDecisionTest does that.
RecordingScriptsTest runs it in the Maven build.

  python3 decision-facts.py          every finding with its count; exit code 1 when one does not come out as written here
  python3 decision-facts.py --show   the same, and every single case that goes against a finding

Each finding says what it proves. The counts are exact. A new recording may raise them: look at each new case against a
finding first, then write the new count. Nothing else may change them.

"At the dock" is inside the patch's footprint grown by 0.375 tiles with round corners. An arrival is the first such loop under
that order. "Left" is the number of loops until the worker at the dock has its cargo.
"""
import collections, json, multiprocessing as mp, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
HELD = os.path.join(HERE, 'path-finder-recordings.txt')
RICH, POOR = {(125, 165.5), (131, 159.5), (131, 161.5), (130, 164.5)}, {(126, 166.5), (129, 165.5), (132, 160.5), (131, 163.5)}
CROWD = 24   # workers on the map; the recordings hold 1 to 17, or 24 and 36

# finding: (what it proves, cases for it, cases against it)
FACTS = {
    'target': ("A worker's order names another patch only after it arrived at a dock another worker holds. Never on the way, never at an "
               'empty dock, and never once it has stayed for two loops.', 7178, 0),
    'next loop': ('The new patch shows on the loop after the arrival. Against it: 19 workers whose order changed one loop later, '
                  '18 of them with 16 or more workers created.', 7159, 19),
    'sent on again': ('A worker that is sent on, stands at that patch already and finds it taken too is sent on again two loops after the '
                      'first order: it needs no step, but one loop to be there.', 10, 0),
    'next trip': ('After the drop at the nexus the worker goes to the patch it mined last. There is no home patch.', 15648, 0),
    '24 or fewer left': ('One worker at the dock with 24 loops or fewer left: the arriving worker stays. In all 21 cases against it some '
                         'patch had no worker at all, and in 18 of them its own had 3, itself counted ("3 against none").', 2574, 21),
    '25 left, listed before': ("Exactly 25 left and SC2's unit list names the arriving worker before the one at the dock: it leaves. SC2 "
                               'handles it first, so for it the harvest has one loop more left.', 61, 1),
    '25 left, listed after': ("Exactly 25 left and SC2's unit list names it after the one at the dock: it stays.", 60, 0),
    'two at the dock, up to 17 workers': ('Two or more at the dock: the arriving worker leaves.', 751, 25),
    'two at the dock, 24 or 36 workers': ('In a crowd that does not hold: SC2 stays about every second time. When it does is not known '
                                          '(rung 4). For means leaves, against means stays.', 1465, 1738),
    'next harvest': ('The cargo comes 46 loops after the worker is there or after the last cargo at that patch, whichever is later. So a '
                     'patch is free on the loop the cargo appears: the miner still stands there for 8 loops, and nothing locks the patch '
                     'after it. A worker sent on is there one loop after its new order when it need not walk.', 13243, 1),
    'first come': ('Of two workers that wait at one patch the one that landed first mines first.', 1618, 0),
    'pause': ('The first step home comes 8 loops after the cargo, also when another worker already mines there.', 16727, 0),
    'interrupted harvest': ('A harvest that is broken off keeps nothing. Sent back, the worker needs the whole 46 loops from landing to cargo '
                            'again, whether 10, 25 or 40 loops were done; told to return, it has no cargo.', 20, 0),
    'minerals': ('On TorchesAIE P0, P1, P2 and P4 start with 1800 minerals, P3, P5, P6 and P7 with 900.', 288, 0),
    'patch numbers': ('arrival-differences-noenemy.txt numbers the patches by their tags, not as the documents do. Its P0, P1, ... P7 are '
                      'p3 p1 p0 p4 p5 p2 p6 p7 on the bottom base and p3 p2 p4 p1 p6 p7 p5 p0 on the top base, in every recording.', 850, 0),
}
PLACES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]   # p0 to p7, top base
BY_TAG = {True: [3, 1, 0, 4, 5, 2, 6, 7], False: [3, 2, 4, 1, 6, 7, 5, 0]}   # bottom base or not


def at_dock(x, y, patch):
    dx, dy = abs(x - patch[0]), abs(y - patch[1])
    if dx <= 1 and dy <= .875 or dy <= .5 and dx <= 1.375: return True
    return dx > 1 and dy > .5 and (dx - 1) ** 2 + (dy - .5) ** 2 <= .375 ** 2


def interrupted(d):
    """Loops from landing to cargo, for every cargo after the harvest was broken off."""
    rows, out = d['observations'], []
    for i in range(1, len(rows)):
        if rows[i]['carrying'] and not rows[i - 1]['carrying']:
            k = i
            while (rows[k]['x'], rows[k]['y']) == (rows[k - 1]['x'], rows[k - 1]['y']): k -= 1
            out.append(rows[i]['gameLoop'] - rows[k]['gameLoop'])
    return not out if d['then'] == 'return' else bool(out) and set(out) == {46}


def harvests(workers, goal, say):
    """When a harvest starts, who starts it, and how long the miner still stands there."""
    place, done = lambda r: (r['x'], r['y']), collections.defaultdict(list)   # patch: (loop of the cargo, loop the worker was there, worker)
    for tag, rs in workers.items():
        for i in range(1, len(rs)):
            patch, l = goal(rs[i - 1]), rs[i]['gameLoop']
            if not rs[i]['carrying'] or rs[i - 1]['carrying'] or patch is None: continue
            if rs[i - 1]['gameLoop'] != l - 1 or place(rs[i - 1]) != place(rs[i]): continue
            landed = ordered = i - 1
            while landed and place(rs[landed - 1]) == place(rs[i]): landed -= 1
            while ordered and goal(rs[ordered - 1]) == patch: ordered -= 1
            if not landed: continue   # it stood there when the recording began
            done[patch].append((l, rs[landed]['gameLoop'] if ordered <= landed else rs[ordered]['gameLoop'] + 1, tag))
            step = next((r['gameLoop'] for r in rs[i:i + 60] if place(r) != place(rs[i])), None)
            if step: say('pause', step == l + 8, l)
    for cargo in done.values():
        cargo.sort()
        for (last, _, _), (l, there, _) in zip(cargo, cargo[1:]): say('next harvest', l == max(there, last) + 46, l)
        for i, (l, there, _) in enumerate(cargo):
            for _, other, _ in cargo[i + 1:]:
                if there != other and max(there, other) <= l - 46: say('first come', there < other, l)


def sent_on_again(rs, goal, say):
    """Two new orders for one worker that takes no step between them."""
    place, last = lambda r: (r['x'], r['y']), None
    for i in range(2, len(rs)):
        if goal(rs[i - 1]) is None or goal(rs[i]) is None or goal(rs[i - 1]) == goal(rs[i]): continue
        if last and place(rs[last - 1]) == place(rs[last]) == place(rs[i - 1]):
            say('sent on again', rs[i]['gameLoop'] == rs[last]['gameLoop'] + 2, rs[i]['gameLoop'])
        last = i


def read(path):
    """[finding, holds, where] for every case in one recording."""
    with open(os.path.join(HERE, path)) as f: d = json.load(f)
    name, out = os.path.basename(path).replace('-run1.json', ''), []
    if d.get('opponentRemoved') is not True: return [['LIVE ENEMY', False, name]]
    say = lambda finding, holds, loop=0: out.append([finding, bool(holds), '%s loop %d' % (name, loop)])
    if 'interruptLoop' in d:
        say('interrupted harvest', interrupted(d))
        return out
    patches = {int(k): v[:2] for k, v in (d.get('patchPositions') or {}).items()}
    bottom, order = d.get('thPosition', (0, 0))[1] < 104, {}
    if patches and 'thPosition' in d:
        say('patch numbers', [(patches[t][0], 208 - patches[t][1] if bottom else patches[t][1]) for t in sorted(patches)] == [PLACES[i] for i in BY_TAG[bottom]])
    for o in d.get('patchObservations') or []:
        if o.get('minerals') and not any(c[0] == 'minerals' for c in out):
            at = {(patches[int(k)][0], 208 - patches[int(k)][1] if bottom else patches[int(k)][1]): v for k, v in o['minerals'].items()}
            say('minerals', at == {**dict.fromkeys(RICH, 1800), **dict.fromkeys(POOR, 900)}, o['gameLoop'])
        if 'rawOrder' in o: order[o['gameLoop']] = {t: i for i, t in enumerate(o['rawOrder'])}
    rows = d.get('observations')   # the patch geometry and the path lengths have none
    if not rows or not patches or 'carrying' not in rows[0] or not any('orderTargetTag' in r for r in rows[:400]): return out

    loops, workers = collections.defaultdict(dict), collections.defaultdict(list)
    for r in rows: loops[r['gameLoop']][r['tag']] = r
    for l in sorted(loops):
        for t, r in loops[l].items(): workers[t].append(r)
    goal = lambda r: r.get('orderTargetTag') if r.get('orderTargetTag') in patches and not r['carrying'] else None
    docked = lambda r: goal(r) is not None and at_dock(r['x'], r['y'], patches[goal(r)])
    cargo = {t: [b['gameLoop'] for a, b in zip(rs, rs[1:]) if b['gameLoop'] == a['gameLoop'] + 1 and b['carrying'] and not a['carrying']]
             for t, rs in workers.items()}
    harvests(workers, goal, say)
    for tag, rs in workers.items():
        mined, late = None, None
        sent_on_again(rs, goal, say)
        for i in range(1, len(rs) - 1):
            before, now, after = rs[i - 1:i + 2]
            l = now['gameLoop']
            if not before['gameLoop'] + 1 == l == after['gameLoop'] - 1: continue
            if now['carrying'] and not before['carrying']: mined = before.get('orderTargetTag')
            if before['carrying'] and not now['carrying'] and mined in patches:
                first = next((q['orderTargetTag'] for q in rs[i:i + 4] if q.get('orderTargetTag') in patches), None)
                if first: say('next trip', first == mined, l)
            if goal(now) is None or goal(before) is None: continue
            arrives = docked(now) and not (docked(before) and goal(before) == goal(now))
            others = [t for t, q in loops[l].items() if t != tag and goal(q) == goal(now) and docked(q)]
            leaves = goal(after) not in (None, goal(now))
            if leaves and not (name.startswith('reroute-') and l == 50):   # there the recorder sends all workers to one patch
                say('target', arrives and others or late == l - 1, l)
                say('next loop', arrives and others, l)
            if not (arrives and others): continue
            late = l
            if len(others) > 1:
                say('two at the dock, 24 or 36 workers' if len(loops[l]) >= CROWD else 'two at the dock, up to 17 workers', leaves, l)
                continue
            left = next((c - l for c in cargo[others[0]] if c > l), None)
            if left is None: continue
            if left <= 24: say('24 or fewer left', not leaves, l)
            if left == 25 and l in order and tag in order[l] and others[0] in order[l]:
                first = order[l][tag] < order[l][others[0]]
                say('25 left, listed ' + ('before' if first else 'after'), leaves == first, l)
    return out


def main():
    with open(HELD) as f: files = [l.strip() for l in f if l.strip() and not l.startswith('#')]
    with mp.Pool(min(8, os.cpu_count() or 1)) as pool: cases = [c for found in pool.map(read, files, chunksize=6) for c in found]
    wrong = ['a live enemy in ' + c[2] for c in cases if c[0] == 'LIVE ENEMY']
    for finding, (proves, held, against) in FACTS.items():
        mine = [c for c in cases if c[0] == finding]
        no = [c[2] for c in mine if not c[1]]
        print('%-34s %5d for, %3d against. %s' % (finding, len(mine) - len(no), len(no), proves))
        if '--show' in sys.argv: print('\n'.join('      against: ' + c for c in no))
        if (len(mine) - len(no), len(no)) != (held, against):
            wrong.append('%s: %d for and %d against, written here are %d and %d' % (finding, len(mine) - len(no), len(no), held, against))
    if wrong: sys.exit('NOT AS WRITTEN:\n' + '\n'.join(wrong))


if __name__ == '__main__': main()
