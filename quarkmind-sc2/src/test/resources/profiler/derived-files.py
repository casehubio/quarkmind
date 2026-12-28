#!/usr/bin/env python3
"""
The two text files that tests read instead of recordings come from recordings without an enemy (#899). RecordingScriptsTest runs --check.

  python3 derived-files.py            writes worker-legs-p0-p7.txt again
  python3 derived-files.py --check    exit code 1 if a file is not what the clean recordings say

worker-legs-p0-p7.txt   every whole walk of noenemy/one-worker-p0 to -p7 from loop 344 on, when the worker walks the same way on every
                        round, as steps per loop (RecordedLegReplayTest)
corner-pushes.txt       where SC2 puts a worker that would come nearer than 1024 fp to a corner (ClearancePushTest). Checked here: SC2 has
                        put a probe on each of these places, from the same corner, in a recording without an enemy (PUSHES)
"""
import collections, glob, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
T, MIRROR = 4096, 208 * 4096
PATCHES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]
NEXUS = (124.5, 159.5)
PUSHES = ['noenemy/push-*.json', 'push-placed-b-run1.json', 'push-placed-c-run1.json']


def read(path):
    with open(path) as f: d = json.load(f)
    if d.get('opponentRemoved') is not True: sys.exit('LIVE ENEMY: ' + path)
    return d['thPosition'][1] < 104, [(r, round(r['x'] * T), round(r['y'] * T)) for r in d['observations']]


def legs():
    """Places as in the game, the bottom base not mirrored: patch, out or back, start, target, the other patches, then the steps."""
    lines = []
    for i, patch in enumerate(PATCHES):
        seen = set()
        for base in ('top', 'bot'):
            bottom, rows = read(os.path.join(HERE, 'noenemy/one-worker-p%d-%s-a-run1.json' % (i, base)))
            rows = [r for r in rows if r[0]['gameLoop'] >= 344]
            tiles = lambda p: '%s %s' % (float(p[0]), float(208 - p[1] if bottom else p[1]))
            others = ' '.join(tiles(p) for k, p in enumerate(PATCHES) if k != i)
            at, cargo = [r[1:] for r in rows], [bool(r[0]['carrying']) for r in rows]
            first = next(k for k in range(1, len(rows)) if cargo[k - 1] and not cargo[k])   # the way in from where the probe was created is left out
            k = first - 1
            while k < len(rows) - 1:
                # a walk starts from a stand with cargo, or on the loop of the deposit: the last one with cargo
                deposit = cargo[k] and not cargo[k + 1]
                if not (deposit or cargo[k] and at[k] == at[k - 1] and at[k + 1] != at[k]):
                    k += 1
                    continue
                start, steps, k = k, [], k + 1
                while k < len(rows) and at[k] != at[k - 1] and not (not deposit and not cargo[k]):
                    steps += [at[k][0] - at[k - 1][0], at[k][1] - at[k - 1][1]]
                    k += 1
                if k == len(rows): break   # not recorded to its end
                k -= 1
                line = 'P%d %s %d %d %s 7 %s %d %s' % (i, 'out' if deposit else 'back', *at[start], tiles(patch if deposit else NEXUS), others, len(steps) // 2, ' '.join(map(str, steps)))
                if line not in seen: lines.append(line)   # the walks repeat
                seen.add(line)
    return lines


def pushes():
    """The places round a corner on which SC2 has put a probe, seen from the corner, both ways away from the footprint."""
    found, files = collections.defaultdict(int), [f for p in PUSHES for f in sorted(glob.glob(os.path.join(HERE, p)))]
    for path in files:
        bottom, rows = read(path)
        for _, x, y in rows:
            if bottom: y = MIRROR - y
            for px, py in PATCHES:
                dx, dy = abs(x - round(px * T)) - 4096, abs(y - round(py * T)) - 2048
                if 0 <= dx < 1100 and 0 <= dy < 1100: found[dx, dy] += 1
    with open(os.path.join(HERE, 'corner-pushes.txt')) as f: held = [tuple(map(int, l.split())) for l in f if l[0] != '#']
    return held, [p for p in held if p[2:] not in found], len(files)


def main():
    path, now = os.path.join(HERE, 'worker-legs-p0-p7.txt'), legs()
    if sys.argv[1:] != ['--check']:
        with open(path, 'w') as f: f.write('\n'.join(now) + '\n')
        print('%d legs, %d steps' % (len(now), sum(int(l.split()[21]) for l in now)))
        return
    with open(path) as f: held = f.read().splitlines()
    wrong = ['worker-legs-p0-p7.txt: %d lines, the recordings give %d' % (len(held), len(now))] if held != now else []
    pairs, missing, files = pushes()
    wrong += ['corner-pushes.txt: SC2 never put a probe on %s' % (p,) for p in missing]
    print('%d legs; %d pushes, each end seen in one of %d recordings without an enemy' % (len(now), len(pairs), files))
    for w in wrong[:20]: print('   ' + w)
    if wrong: sys.exit('FAILED: %d faults' % len(wrong))
    print('OK')


if __name__ == '__main__': main()
