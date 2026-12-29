#!/usr/bin/env python3
"""
What recordings without an enemy show about units other than a mining worker's walk (#928). RecordingScriptsTest runs it.

  python3 unit-facts.py          every fact with what it is counted on; exit code 1 when one does not hold

Army    calibration/cal-army-amove-* and cal-army-navmesh-*: three or four units of one type, one place every 22 loops (a tick)
        top speed      the longest way in a tick, in fp per loop
        at once        navmesh: the first whole tick of the way is as fast as any (but for the Ultralisk, which is a little slower)
        spacing        navmesh: how near two units of the type ever come: twice the radius less 0.0625 tiles, on the way too. In amove
                       three types come up to 0.015 nearer for a tick; why is not known
Workers walk through a standing one: cal-worker-collision-obstacle.json
24 workers: how many belong to each patch at the end
One order for five workers or five orders: the same game. (The other launches of the two part at loop 86, where two reach a dock together)
The emulator is not asked here. Where it differs: docs/sc2-physics-constants.md §2b.
"""
import collections, json, math, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
CALIBRATION = os.path.join(HERE, '..', 'calibration')
T, TICK = 4096, 22
SLOW, FAST = 576, 756        # fp per loop: 3.15 and 4.134 tiles per second
ARMY = {'marine': (SLOW, 0.375), 'marauder': (SLOW, 0.5625), 'zealot': (SLOW, 0.5), 'roach': (SLOW, 0.5), 'immortal': (SLOW, 0.75),
        'stalker': (FAST, 0.625), 'zergling': (FAST, 0.375), 'ultralisk': (FAST, 1.0)}
SPREAD = {'clean-24w-bot-a': [3, 3, 3, 3, 3, 3, 3, 3], 'clean-24w-top-a': [2, 3, 3, 3, 3, 3, 3, 4]}   # workers per patch, sorted

wrong = []


def say(what, holds, found):
    print('%s %-52s %s' % ('  ' if holds else '!!', what, found))
    if not holds: wrong.append(what)


def read(path):
    with open(path) as f: d = json.load(f)
    if d.get('opponentRemoved') is not True: sys.exit('LIVE ENEMY: ' + path)
    return d


def army(kind, way):
    """(fp per loop on every tick for each unit, the smallest distance on any tick)"""
    d, units, near = read(os.path.join(CALIBRATION, 'cal-army-%s-%s.json' % (way, kind))), collections.defaultdict(list), []
    for s in d['snapshots']:
        here = [(u['x'], u['y']) for u in s['units'] if u['type'] == kind.upper()]
        near += [math.dist(a, b) for i, a in enumerate(here) for b in here[:i]]
        for u in s['units']:
            if u['type'] == kind.upper(): units[u['tag']].append((s['tick'], u['x'], u['y']))
    speeds = [[math.dist(a[1:], b[1:]) * T / TICK for a, b in zip(rs, rs[1:]) if b[0] == a[0] + 1] for rs in units.values()]
    return speeds, min(near)


def main():
    for kind, (speed, radius) in ARMY.items():
        for way in ('amove', 'navmesh'):
            speeds, near = army(kind, way)
            top = max(map(max, speeds))
            say('%s, %s: top speed' % (kind, way), speed - 1 < top <= speed, '%.1f fp per loop, %.2f tiles per second' % (top, top / T * 22.4))
        first = [next(s for s in unit if s > 1) for unit in speeds]
        at_once = min(first) > speed - 4
        say('%s: at full speed at once' % kind, at_once != (kind == 'ultralisk'), 'first tick %s' % ' '.join('%.0f' % f for f in first))
        say('%s: spacing' % kind, abs(near - (2 * radius - 0.0625)) < 0.0005, '%.4f tiles, radius %.4f' % (near, radius))

    d = read(os.path.join(CALIBRATION, 'cal-worker-collision-obstacle.json'))
    stands, miner = d['obstaclePosition'], [s for s in d['snapshots'] if str(s['tag']) == str(d['minerTag'])]
    away = [math.dist((s['x'], s['y']), (stands['x'], stands['y'])) for s in miner]
    passes = [b for a, b, c in zip(away, away[1:], away[2:]) if a > b <= c and b < 0.75]   # nearer than the two radii together
    moved = {(s['x'], s['y']) for s in d['snapshots'] if str(s['tag']) == str(d['obstacleTag'])}
    say('a miner walks through a standing worker', len(passes) == 21 and max(passes) < 0.2 and len(moved) == 1, '%d times, %.2f to %.2f tiles from its middle' % (len(passes), min(passes), max(passes)))

    for name, spread in SPREAD.items():
        d, belongs = read(os.path.join(HERE, 'noenemy', name + '-run1.json')), {}
        patches = {int(k) for k in d['patchPositions']}
        for r in d['observations']:
            if r.get('orderTargetTag') in patches: belongs[r['tag']] = r['orderTargetTag']
        found = sorted(collections.Counter(belongs.values()).values())
        say('24 workers on the patches, ' + name, found == spread, ' '.join(map(str, found)))
    places = []
    for name in ('group-5w-p0-bot-a', 'gate1-5w-p0-bot-a'):
        d, on = read(os.path.join(HERE, 'noenemy', name + '-run1.json')), collections.defaultdict(list)
        for r in d['observations']: on[r['gameLoop']].append((r['x'], r['y'], r['carrying']))
        places.append({loop: sorted(w) for loop, w in on.items()})
    say('one order for five workers equals five orders', places[0] == places[1] and len(places[0]) == 500, 'the same places on %d loops' % sum(places[0][l] == places[1].get(l) for l in places[0]))
    if wrong: sys.exit('FAILED: %d facts do not hold' % len(wrong))
    print('OK')


if __name__ == '__main__': main()
