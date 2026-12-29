#!/usr/bin/env python3
"""
The files that tests read instead of recordings come from recordings without an enemy (#899, #928). RecordingScriptsTest runs --check.

  python3 derived-files.py            writes worker-legs-p0-p7.txt again, and takes out of the two files of single steps what is in no such recording
  python3 derived-files.py --check    exit code 1 if a file is not what the clean recordings say

all-straight-steps.csv.gz    single steps of workers that steer for the centre of their target, and
normalise-decided-cases.csv  the roundings in such steps that only one result fits (VelocityBlendTest reads both)
worker-legs-p0-p7.txt   every whole walk of noenemy/one-worker-p0 to -p7 from loop 344 on, when the worker walks the same way on every
                        round, as steps per loop (RecordedLegReplayTest)
corner-pushes.txt       where SC2 puts a worker that would come nearer than 1024 fp to a corner (ClearancePushTest). Checked here: SC2 has
                        put a probe on each of these places, from the same corner, in a recording without an enemy (PUSHES)
"""
import collections, glob, gzip, importlib.util, json, multiprocessing as mp, os, sys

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


def held_steps():
    """{(step before, way to the target's centre): (row, SC2's step)} of all-straight-steps.csv.gz, and its header."""
    with gzip.open(os.path.join(HERE, 'all-straight-steps.csv.gz'), 'rt') as f: head, *rows = f.read().splitlines()
    numbers = [tuple(map(int, r.split(','))) for r in rows]
    return head, {n[:4]: (r, n[5:]) for r, n in zip(rows, numbers)}


def seen_in(path):
    """Which of the held steps SC2 makes in one recording: the same step before, the same way to the target's centre, the same step."""
    with open(path) as f: d = json.load(f)
    if d.get('opponentRemoved') is not True: sys.exit('LIVE ENEMY: ' + path)
    rows = d.get('observations')
    if not rows or not d.get('patchPositions') or 'carrying' not in rows[0]: return set()
    whole = lambda p: (round(p[0] * T), round(p[1] * T))
    patches, nexus, workers, found = {int(k): whole(v) for k, v in d['patchPositions'].items()}, whole(d['thPosition']), collections.defaultdict(list), set()
    for r in rows: workers[r['tag']].append((r['gameLoop'], whole((r['x'], r['y'])), r['carrying'], r.get('orderTargetTag')))
    for rs in workers.values():
        for (l, a, _, _), (m, b, _, _), (n, c, carrying, target) in zip(rs, rs[1:], rs[2:]):
            to = nexus if carrying else patches.get(target)
            if to is None or not l + 2 == m + 1 == n: continue
            key = b[0] - a[0], b[1] - a[1], to[0] - b[0], to[1] - b[1]
            if key in STEPS and STEPS[key][1] == (c[0] - b[0], c[1] - b[1]): found.add(key)
    return found


def decided(keys, wanted):
    """
    Which roundings these steps decide, of wanted {(number, the other number): result}. The exact value lies between two whole numbers;
    SC2 takes one of them, and with the other one a step would come out differently.
    """
    spec = importlib.util.spec_from_file_location('path_finder', os.path.join(HERE, 'path-finder.py'))
    finder = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(finder)
    true, asked, other, sure = finder.normalise, set(), {}, set()

    def normalise(x, y):
        asked.update(((x, y), (y, x)))
        a, b = true(x, y)
        return a + other.get((x, y), 0), b + other.get((y, x), 0)

    finder.normalise = normalise
    for key in keys:
        row, sc2 = STEPS[key]
        op = int(row.split(',')[4])
        asked.clear()
        if finder.step(key[:2], key[2:], op) != sc2: sys.exit('path-finder.py makes another step than SC2: ' + row)
        for case in [c for c in asked if c in wanted]:
            a, b = case
            up = a * a * 4096 ** 2 > wanted[case] ** 2 * (a * a + b * b)   # SC2's number is the nearer one to zero
            other[case] = (1 if up else -1) * (1 if a > 0 else -1)
            if finder.step(key[:2], key[2:], op) != sc2: sure.add(case)
            other.clear()
    return {c for c in sure if true(*c)[0] == wanted[c]}


def steps(write):
    """Both files of single steps hold only what SC2 does in a recording without an enemy."""
    global STEPS
    head, STEPS = held_steps()
    with open(os.path.join(HERE, 'path-finder-recordings.txt')) as f: files = [os.path.join(HERE, l.strip()) for l in f if l.strip() and l[0] != '#']
    with mp.get_context('fork').Pool(min(8, os.cpu_count() or 1)) as pool: found = set().union(*pool.imap_unordered(seen_in, files, 8))
    with open(os.path.join(HERE, 'normalise-decided-cases.csv')) as f: first, *cases = f.read().splitlines()
    number = lambda c: tuple(map(int, c.split(',')[1:3]))
    sure = decided(found, {number(c): int(c.split(',')[3]) for c in cases})
    fine = [c for c in cases if number(c) in sure]
    print('%d of %d straight steps are seen and %d of %d roundings decided in %d recordings without an enemy' % (len(found), len(STEPS), len(fine), len(cases), len(files)))
    if write:
        with gzip.GzipFile(os.path.join(HERE, 'all-straight-steps.csv.gz'), 'wb', mtime=0) as f:
            f.write(('\n'.join([head] + [r for k, (r, _) in STEPS.items() if k in found]) + '\n').encode())
        with open(os.path.join(HERE, 'normalise-decided-cases.csv'), 'w') as f: f.write('\n'.join([first] + fine) + '\n')
        return []
    return (['all-straight-steps.csv.gz: %d steps in no recording without an enemy' % (len(STEPS) - len(found))] if len(found) < len(STEPS) else []) + \
           (['normalise-decided-cases.csv: %d roundings that no such step decides' % (len(cases) - len(fine))] if len(fine) < len(cases) else [])


def main():
    path, now = os.path.join(HERE, 'worker-legs-p0-p7.txt'), legs()
    single = steps(sys.argv[1:] != ['--check'])
    if sys.argv[1:] != ['--check']:
        with open(path, 'w') as f: f.write('\n'.join(now) + '\n')
        print('%d legs, %d steps' % (len(now), sum(int(l.split()[21]) for l in now)))
        return
    with open(path) as f: held = f.read().splitlines()
    wrong = ['worker-legs-p0-p7.txt: %d lines, the recordings give %d' % (len(held), len(now))] if held != now else []
    pairs, missing, files = pushes()
    wrong += single
    wrong += ['corner-pushes.txt: SC2 never put a probe on %s' % (p,) for p in missing]
    print('%d legs; %d pushes, each end seen in one of %d recordings without an enemy' % (len(now), len(pairs), files))
    for w in wrong[:20]: print('   ' + w)
    if wrong: sys.exit('FAILED: %d faults' % len(wrong))
    print('OK')


if __name__ == '__main__': main()
