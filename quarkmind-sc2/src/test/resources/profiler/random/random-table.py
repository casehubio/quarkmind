"""SC2's random generator and its table, worked out of what SC2 showed in two games on our own map (#857, docs/sc2-random-generator.md).

  python3 random-table.py           solve, print, and write random-table.txt
  python3 random-table.py --check   solve again: the table must be the one in random-table.txt, and it must give every recorded number

Reads only the two recordings in this folder. The generator:
  set seed s (as u32): a = s % 47, b = s % 53, c = s % 59, d = s % 61, sum = s
  step: a -= 1, b -= 3, c -= 6, d -= 7, each + its modulus when below 0
        sum += rotl(W[c], 3) ^ rotl(W[b], 2) ^ W[d] ^ rotl(W[a], 1)   (mod 2^32); the step gives sum
  RandomInt(lo, hi) = lo + (step * (hi - lo + 1) >> 32)
The first counter is set as ((s / 47) * 17 + s) & 63 in the method we follow; that is s % 47 for every s, as 47 * q + r + 17 * q = 64 * q + r.

Solved in two parts. The XOR is linear over GF(2) in the 2048 bits of W: every bit of a step whose value does not hang on the two bits that
RandomInt(0, 2^30 - 1) cuts off gives an equation. Gaussian elimination leaves a few free bits; each choice of them is tried against the
recorded numbers with the true addition. More than one table gives the same numbers: see choose().
"""
import glob, importlib.util, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('maps', os.path.join(HERE, 'random-maps.py'))
maps = importlib.util.module_from_spec(spec)
spec.loader.exec_module(maps)
DRAWS, EACH, BIG = maps.DRAWS, maps.EACH, maps.BIG
MASK = 0xffffffff
WORDS = 64
TABLE_FILE = os.path.join(HERE, 'random-table.txt')


def turned(v, n): return (v << n | v >> 32 - n) & MASK


def places(seed, steps):
    """The four places of each step after GameSetSeed(seed)."""
    s = seed & MASK
    a, b, c, d = s % 47, s % 53, s % 59, s % 61
    out = []
    for _ in range(steps):
        a, b, c, d = (a - 1) % 47, (b - 3) % 53, (c - 6) % 59, (d - 7) % 61
        out.append((a, b, c, d))
    return out


def steps(table, seed, n):
    total = seed & MASK
    for a, b, c, d in places(seed, n):
        total = (total + (turned(table[c], 3) ^ turned(table[b], 2) ^ table[d] ^ turned(table[a], 1))) & MASK
        yield total


def recorded():
    """[(seed, hi, 40 numbers)] of one game, and the same of the other; the games must agree on every block whose seed the script set."""
    games = []
    for path in sorted(glob.glob(os.path.join(HERE, 'ListRandom-numbers-seed*-run1.json'))):
        d = json.load(open(path))
        assert d.get('opponentRemoved') is True, 'a live enemy: ' + path
        rows = d['observations']
        total = 2 * len(DRAWS) * EACH
        first = next(i for i, r in enumerate(rows) if r['gameLoop'] == 31)
        assert all(rows[first + n]['minerals'] // 1000 == n % 100 for n in range(total)), 'a loop is missing in ' + path
        shown = [rows[first + n]['gas'] for n in range(total)]
        numbers = [hi * 32768 + lo for hi, lo in zip(shown[::2], shown[1::2])]
        games.append([(seed, most, numbers[i * EACH:(i + 1) * EACH]) for i, (seed, most) in enumerate(DRAWS)])
    assert len(games) == 2, 'two recordings expected, found %d' % len(games)
    for one, other in zip(*games):
        if one[0] is not None: assert one == other, 'the games differ after GameSetSeed(%d)' % one[0]
    return games


def solve(blocks):
    """Every table of 64 words that gives the recorded numbers of the blocks with hi = 2^30 - 1; unread words are 0."""
    equations = []
    for seed, most, numbers in blocks:
        before = seed & MASK
        for (a, b, c, d), number in zip(places(seed, EACH), numbers):
            # the step lies between 4 * number - before and 4 * number + 3 - before, before being known only to within 3 after the first
            low, high = (4 * number - before) & MASK, (4 * number + 3 - before) & MASK
            if before != seed & MASK: low, high = (low - 3) & MASK, high
            for k in range(32):
                if k >= 2 and (low >> k & 1) == (high >> k & 1) and (low >> k) == (high >> k):
                    row = 1 << (c * 32 + (k - 3) % 32) ^ 1 << (b * 32 + (k - 2) % 32) ^ 1 << (d * 32 + k) ^ 1 << (a * 32 + (k - 1) % 32)
                    equations.append((row, low >> k & 1))
            before = 4 * number   # its low two bits are not known
    pivots = {}
    for row, value in equations:
        for col, (prow, pvalue) in pivots.items():
            if row >> col & 1: row, value = row ^ prow, value ^ pvalue
        if row == 0:
            assert value == 0, 'the equations contradict each other'
            continue
        col = row.bit_length() - 1
        for other, (orow, ovalue) in list(pivots.items()):
            if orow >> col & 1: pivots[other] = (orow ^ row, ovalue ^ value)
        pivots[col] = (row, value)
    read = sorted({w for seed, _, _ in blocks for p in places(seed, EACH) for w in p})
    free = [w * 32 + k for w in read for k in range(32) if w * 32 + k not in pivots]
    tables = []
    for choice in range(1 << len(free)):
        bits = {f: choice >> i & 1 for i, f in enumerate(free)}
        for col, (row, value) in pivots.items():
            bits[col] = value ^ sum(bits[f] for f in free if row >> f & 1) % 2
        table = [sum(bits.get(w * 32 + k, 0) << k for k in range(32)) for w in range(WORDS)]
        if all([s >> 2 for s in steps(table, seed, EACH)] == numbers for seed, _, numbers in blocks): tables.append(table)
    return tables, read, len(equations), len(pivots), len(free)


def choose(tables):
    """The tables differ only by one word XOR-ed into every word, which leaves every step as it is. The rule: the one whose first word is smallest."""
    first = min(tables, key=lambda t: t[0])
    for t in tables:
        m = t[0] ^ first[0]
        assert all(x ^ y == m for x, y in zip(t, first) if x or y), 'two tables differ by more than one mask'
        assert turned(m, 3) ^ turned(m, 2) ^ m ^ turned(m, 1) == 0, 'a mask that changes the steps'
    return first


def main():
    games = recorded()
    blocks = [b for b in games[0] if b[0] is not None and b[1] == BIG]
    tables, read, equations, pivots, free = solve(blocks)
    print('%d equations, %d bits fixed, %d free: %d tables give the %d numbers of %d seeds' % (equations, pivots, free, len(tables), EACH * len(blocks), len(blocks)))
    table = choose(tables)
    print('words read by the generator: %d to %d; never read: %s' % (read[0], read[-1], [w for w in range(WORDS) if w not in read]))
    right = total = 0
    for seed, most, numbers in games[0]:
        if seed is None: continue
        right += sum(s * (most + 1) >> 32 == n for s, n in zip(steps(table, seed, EACH), numbers))
        total += len(numbers)
    print('the table gives %d of %d recorded numbers (blocks with hi 2^30-1, 1000000 and 1); left out: %d numbers drawn before any GameSetSeed, as the start is not known'
          % (right, total, EACH))
    text = '# SC2\'s random generator: the table, 64 words, worked out by random-table.py from our recordings (docs/sc2-random-generator.md).\n' + \
           '# Words 61 to 63 are never read and set to 0. Of the 8 tables that give the same numbers, the one whose first word is smallest.\n' + \
           ''.join('%2d 0x%08x\n' % (i, w) for i, w in enumerate(table))
    if '--check' in sys.argv[1:]:
        same = open(TABLE_FILE).read() == text
        print('random-table.txt is the table of today:', same)
        sys.exit(0 if same and right == total else 1)
    open(TABLE_FILE, 'w').write(text)
    print('written:', TABLE_FILE)
    sys.exit(0 if right == total else 1)


if __name__ == '__main__':
    main()
