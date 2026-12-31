# SC2's random table: how we derive it

SC2 draws its random numbers with a generator that needs a table of 64 words. The map script's `RandomInt` uses it, and so does the
toss that orders the unit list from one loop to the next (physics doc §1b, #857). **We derive that table ourselves, from numbers SC2
gives out while it plays a map of ours.** This document gives the algorithms of the derivation, the data they need, and the commands
to do it again. Anyone who has SC2 gets the same table.

The files are in `quarkmind-sc2/src/test/resources/profiler/random/`:

| File | What it is |
|------|------------|
| `random-maps.py` | Builds the map: our Torches map with one trigger of our own that draws numbers and shows them |
| `ListRandom-numbers-seed1-top-a-run1.json`, `ListRandom-numbers-seed2-bot-a-run1.json` | The two games on that map, recorded by `ScriptedMapRecorderTest`, game seeds 1 and 2, without an enemy |
| `random-table.py` | The derivation: works the table out of the two games and checks it |
| `random-table.txt` | The table, as `random-table.py` writes it |
| `list-draw0-seed1-unit-order.json` | SC2's unit list on loops 0 to 168 of a game of seed 1 on a map without the recorder's workers (ListRandom-draw0), taken from a recording without an enemy that lies in `.notes`, not in the repo; `UnitListTossTest` reads it |
| `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/JassGenerator.java` | The generator in Java, its table copied from `random-table.txt`; `RandomTableTest` holds the two equal |

## The generator

It holds a table W of 64 words of 32 bits, four counters a, b, c, d and a sum.

- **Set the seed** s (taken as an unsigned 32 bit number): a = s % 47, b = s % 53, c = s % 59, d = s % 61, sum = s.
- **One step:** a goes down by 1, b by 3, c by 6, d by 7; a counter that falls below 0 gets its modulus added (47, 53, 59, 61).
  Then sum = sum + (rotl(W[c], 3) ^ rotl(W[b], 2) ^ W[d] ^ rotl(W[a], 1)), modulo 2^32. The step gives sum.
- **`RandomInt(lo, hi)`** = lo + (step × (hi − lo + 1) >> 32): the top bits of the step.
- The unit list takes the lowest bit of each step: 1 puts the unit to the front (§1b).

So the counters are known from the seed alone, at every step. The only unknown is W.

## The derivation

**Algorithm 1: equations from the numbers.** After `GameSetSeed(s)` the script draws 40 numbers of `RandomInt(0, 2^30 − 1)`: each is a
step without its lowest two bits. The sum before the first step is s, so the first XOR is known to within 4; after that, the
difference of two numbers gives the XOR of a step to within a few. The XOR is linear in the 2048 bits of W over GF(2): bit k of it is
bit k − 3 of W[c], k − 2 of W[b], k of W[d] and k − 1 of W[a], all XOR-ed. Every bit of the XOR that does not hang on the unknown low
bits gives one equation. 12 seeds of 40 numbers give 13456 equations.

**Algorithm 2: solve.** Gaussian elimination over GF(2) fixes 1943 of the bits that are read and leaves 9 free. Each of the 512 choices
of the 9 is put in, and the table is run with the true addition, carry and all, against the 480 numbers. 8 tables give every one of
them.

**Algorithm 3: the 8 are one.** The 8 differ only by one mask XOR-ed into every word: 0x00000000, 0x33333333, 0x55555555, 0x66666666,
0x99999999, 0xaaaaaaaa, 0xcccccccc, 0xffffffff, each the same nibble eight times. For such a mask m,
rotl(m, 3) ^ rotl(m, 2) ^ m ^ rotl(m, 1) = 0, so the masks cancel in every step: **all 8 give the same numbers for every seed and
every step.** No number SC2 gives out can tell them apart, and none is more right than another. Our rule: the one whose first word is
smallest.

**Algorithm 4: the words never read.** The usual way to write the first counter is ((s / 47) × 17 + s) & 63. That is s % 47 for every
s: with s = 47q + r it is 64q + r, and & 63 leaves r. So a never exceeds 46, b 52, c 58 and d 60, and words 61, 62 and 63 are never
read, whatever the seed. They are set to 0.

**Check.** The table gives all 640 numbers drawn after a `GameSetSeed`: 480 of `RandomInt(0, 2^30 − 1)`, 80 of `RandomInt(0, 1000000)`
and 80 of `RandomInt(0, 1)`. The last two kinds were not used to derive it. Left out: the 40 numbers drawn before any `GameSetSeed`, as
the game's own start is not known. The 244 bytes of words 0 to 60 are all different, as in a shuffled set of 0 to 255.

`random-table.py --check` derives the table again and fails when it is not the one in `random-table.txt` or misses a number.
`RandomTableTest` runs it in the build; it takes about two seconds.

## The data it needs

1. **A map that shows numbers.** `random-maps.py` copies `maps/TorchesAIE_v4.SC2Map` of this repo to
   `~/.quarkmind/maps/ListRandom-numbers.SC2Map` and adds one trigger to its script; nothing else of the map changes. On script loop 30
   the trigger draws, in one go so that nothing can draw in between: 40 numbers as the game stands, then for each of 12 seeds
   (0, 1, 2, 3, 4, 5, 8, 16, 12345, −1, 2147483647, 777) `GameSetSeed` and 40 numbers of `RandomInt(0, 2^30 − 1)`, then 40 numbers of
   `RandomInt(0, 1000000)` and of `RandomInt(0, 1)` after seeds 12345 and 1. From loop 31 on it shows them, one number on two loops: gas is
   the number / 32768, then the number % 32768. Minerals count the loops, so that a missed loop shows.
2. **Two games.** `ScriptedMapRecorderTest` plays the map and writes minerals and gas on every loop: game seeds 1 and 2, 1395 loops,
   the enemy removed (`"opponentRemoved": true` in both files). `random-table.py` reads the 680 numbers of each. The two games agree on
   every block whose seed the script set; the first block, drawn before any `GameSetSeed`, differs, as the games have different seeds.

## Doing it again

```bash
brew install stormlib                                   # macOS; random-maps.py loads libstorm through ctypes
python3 quarkmind-sc2/src/test/resources/profiler/random/random-maps.py
mvn test -Psc2 -pl quarkmind-sc2 -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2 -Dtest=ScriptedMapRecorderTest -Dtrace.map=ListRandom-numbers -Dtrace.loops=1395 -Dstarcraft.sc2.random-seed=1 -Dstarcraft.sc2.recordings-dir=<an empty folder>
mvn test -Psc2 -pl quarkmind-sc2 -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2 -Dtest=ScriptedMapRecorderTest -Dtrace.map=ListRandom-numbers -Dtrace.loops=1395 -Dstarcraft.sc2.random-seed=2 -Dstarcraft.sc2.recordings-dir=<an empty folder>
python3 quarkmind-sc2/src/test/resources/profiler/random/random-table.py
```

Put the two files the recorder writes into the folder of `random-table.py` first. Which base SC2 gives the player is part of the file
name and may differ; the script takes any file named `ListRandom-numbers-seed*-run1.json`, and wants two.

## Where the generator's form comes from

The form of the generator, with its four counters and their moduli, the rotations and the sum, and the way `RandomInt` takes the top
bits, is that of Warcraft III, described in public:

- https://github.com/more-strive/war3rs/blob/main/docs/old/adr/0007-original-prng-parity.md (algorithm and seeding)
- https://github.com/huntergregal/PyJASSPrng (the same, in Python; no licence)

From them we take the form, nothing else: no code and no table. Both print a table of their own; it is not in this repo, and no script
here reads it. Once, outside this repo, our table was compared with it: they differ by 0x99999999 in every word of 0 to 60, one of the
8 masks of Algorithm 3, and give the same steps on 6006000 steps from 2002 seeds.

Two things SC2 does differently from those descriptions, both found in our games:

- Warcraft III throws away the first step after the seed is set. SC2 gives it out: the first `RandomInt` after `GameSetSeed` is the
  first step.
- A counter that falls below 0 gets the whole modulus added. A form that adds less never reads words 0 to 2 through b, c and d, and
  does not give SC2's numbers.

## What is not known

- How the game's seed becomes the start of the unit list's generator: seed 1 starts it at 0x50bbab98, seed 2 at 0x2765ab1d (§1b).
- What draws the pairs of numbers after loop 169 (#934).

Until both are known, the emulator does not follow SC2's unit list; it shuffles its workers (§1b "The emulator").
