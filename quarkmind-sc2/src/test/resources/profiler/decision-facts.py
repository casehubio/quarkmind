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
import collections, functools, heapq, importlib.util, itertools, json, math, multiprocessing as mp, os, re, sys
from fractions import Fraction

HERE = os.path.dirname(os.path.abspath(__file__))
HELD = os.path.join(HERE, 'path-finder-recordings.txt')
RICH, POOR = {(125, 165.5), (131, 159.5), (131, 161.5), (130, 164.5)}, {(126, 166.5), (129, 165.5), (132, 160.5), (131, 163.5)}
CROWD = 24   # workers on the map; the recordings hold 1 to 17, or 24 and 36
BORN = {True: {(11787, -4770), (11798, -4765), (11807, -4756)}, False: {(8715, 7847), (8724, 7840), (8731, 7830)}}   # fp from the nexus; bottom base, top base
MEAN_WALK = {(8, True): 2.923, (8, False): 2.928, (12, True): 3.036, (12, False): 2.975, (16, True): 3.056, (16, False): 3.078,
             (24, True): 4.064, (24, False): 4.006, (36, True): 4.323, (36, False): 4.403}   # tiles; the physics document has the same table
LONGEST = {8: [2.2921, 2.3035, 2.5505, 3.4097, 3.3053, 3.5733, 3.2883, 3.3164],
           12: [2.2966, 2.3013, 2.5601, 3.4099, 3.3053, 3.6008, 3.4966, 3.3619],
           16: [2.3334, 2.3409, 2.547, 3.4189, 3.3722, 3.5989, 3.3059, 3.3636],
           24: [2.344, 2.3364, 2.5505, 3.4098, 3.3541, 3.6168, 3.3059, 3.3636],
           36: [2.3161, 2.3035, 2.5602, 3.4132, 3.5288, 3.6239, 3.5475, 3.3631]}   # tiles to P0 ... P7, by the number of workers
FAR_SIDE = {4: lambda right, up: right >= 1, 6: lambda right, up: up >= .5}   # where a worker stands beside the patch, in tiles from its centre, as on the top base
LAUNCHES_APART = {(8, True): 0.0, (8, False): 0.005, (12, True): 0.1, (12, False): 0.005, (16, True): 0.117, (16, False): 0.158,
                  (24, True): 0.277, (24, False): 0.044, (36, True): 0.097, (36, False): 0.103}   # tiles

FOLLOWS = "follows from another's fault on this loop"

# finding: (what it proves, cases for it, cases against it)
FACTS = {
    'whole games: a blocked line': ('whole-game-faults.txt calls a wrong pick "blocked line": the line to the patch of the emulator or to the one of SC2 is '
                                    "blocked, seen from the worker's place on that loop.", 81, 0),
    'whole games: follows from another': ('A wrong decision there follows from that of another worker, as its name says, when that one had its turn earlier on the '
                                          'same loop and went to the very patch SC2 gives to this one. All others do not.', 104, 0),
    'target': ("A worker's order names another patch only after it arrived at a dock another worker holds. Never on the way, never at an "
               'empty dock, and never once it has stayed for two loops.', 7275, 0),
    'next loop': ('The new patch shows on the loop after the arrival. Against it: 19 workers whose order changed one loop later, '
                  '18 of them with 16 or more workers created.', 7256, 19),
    'sent on again': ('A worker that is sent on, stands at that patch already and finds it taken too is sent on again two loops after the '
                      'first order: it needs no step, but one loop to be there.', 10, 0),
    'sent on 12 times in one trip': ('Trips from the nexus to the cargo on which the worker is sent on 12 times; against it those with more. No trip on '
                                     'record has more.', 1, 0),
    'next trip': ('After the drop at the nexus the worker goes to the patch it mined last. There is no home patch.', 15813, 0),
    '24 or fewer left': ('One worker at the dock with 24 loops or fewer left: the arriving worker stays. In all 21 cases against it some '
                         'patch had no worker at all, and in 18 of them its own had 3, itself counted. That is no rule, see "against a patch '
                         'without a worker".', 2687, 21),
    'against a patch without a worker: own patch 3': ('25 or fewer left, 3 workers belong to the own patch, itself counted, and to some other patch none, '
                                                      'neither there nor on the way. For means leaves, against means stays: "3 against none" is no '
                                                      'rule, and what decides is not known (#902).', 18, 51),
    'against a patch without a worker: own patch any other number': ('The same with 2, 6, 8 or 10 workers on its own patch.', 2, 42),
    '4 against 1': ('25 or fewer left, 4 workers belong to the own patch, itself counted, and to some other patch only one: it stays. So a '
                    'difference of 3 is not what makes a worker leave.', 123, 0),
    '8 workers: sent on during a trip': ('From here on all workers made at once and sent to P0, two launches on each base: trips from the drop to '
                                         'the cargo on which the worker is sent on. For means sent on. A count, not a rule.', 0, 306),
    '12 workers: sent on during a trip': ('The same.', 2, 338),
    '16 workers: sent on during a trip': ('The same.', 11, 469),
    '24 workers: sent on during a trip': ('The same.', 136, 452),
    '36 workers: sent on during a trip': ('The same.', 267, 301),
    'longest trip without being sent on': ('For each patch and each number of workers, both bases together: LONGEST, to 0.0001 tiles. The longest of all goes to P5 with 8 '
                                           'workers and with 36. To P4 and P6 it is 0.22 and 0.26 tiles longer with 36 than with 8; why: the next finding.', 40, 0),
    'the longest trips start where a worker comes home from the far side': (
        'To P4 and P6, 8 to 36 workers: a worker that was sent on comes to the patch from outside and mines on its far side (P4 right, P6 top). It walks home to '
        'another place at the nexus, and its next trip, straight to the same patch, is longer than all those of the others; nobody was in the way. 8 trips to P6, '
        'one to P4. Only for these far sides: after being sent on to P3 or P5 the next trip is on average no longer (#931).', 9, 0),
    'mean walk as in the table': ('The mean way of these trips, for each number of workers and each base, is the one in the table of the physics '
                                  'document (MEAN_WALK), to 0.001 tiles.', 10, 0),
    'two launches, one base: means apart': ('The mean way of all these trips, sent on or not, in two launches with equally many workers on the same base: LAUNCHES_APART, to '
                                            '0.001 tiles. The largest is 0.277, the next 0.158. How little a mean over many workers says, no rule.', 10, 0),
    'a new worker appears': ('A worker trained at the nexus is first seen at one of three places 11 to 13 fp apart, (127.38, 47.34) on the bottom base and '
                             '(126.63, 161.41) on the top base. The one is not the mirror image of the other.', 48, 0),
    'a turn at the nexus takes 3 loops': ('From the way in to the way out: the facing changes by more than a degree on the loop of the drop and the next two. '
                                          'Afterwards it is only corrected, by less. Against it: 2 workers of aband-chain-* that our recorder gives another order one step '
                                          'after the drop; they turn on for a fourth loop. Counted where all seven loops are recorded.', 10249, 2),
    'a larva every 240 loops': ('The enemy hatchery left standing makes a larva 240 loops after the one before, which was killed at once.', 480, 0),
    'patches face 270 degrees': ('Every mineral patch of the map, once the map is revealed. The facing says nothing about its footprint.', 308, 0),
    'unit list: the same when asked twice': ("Two requests on one loop give SC2's unit list in the same order.", 5760, 0),
    'a building removed: another patch is taken': ('The sweeps with a pylon: the same worker place twice in a row, the pylon gone the second time. For means '
                                                   'another patch than before. The top base. Why is not known (#927).', 11, 13),
    'no building removed: another patch is taken': ('The same, no pylon removed in between.', 2, 128),
    "a building removed: SC2's path length changes": ('The same steps: the length SC2 gives for one fixed way at P7 (7.081 or 7.111).', 11, 13),
    "no building removed: SC2's path length changes": ('The same, no pylon removed in between.', 0, 130),
    'bottom base, a building or not: another patch is taken': ('All steps of those sweeps on the bottom base: never.', 0, 154),
    "bottom base, a building or not: SC2's path length changes": ('The same.', 0, 154),
    '25 left, listed before': ("Exactly 25 left and SC2's unit list names the arriving worker before the one at the dock: it leaves. SC2 "
                               'handles it first, so for it the harvest has 26 left. In the 7 against it no other patch was worth going to.', 66, 7),
    '25 left, listed after': ("Exactly 25 left and SC2's unit list names it after the one at the dock: it stays.", 76, 0),
    'unit list: to the front or not': ("SC2's unit list from one loop to the next: it goes through the list and puts some units to the front, each before "
                                       'the last, the others keep their order. Counted by loops. Half of all units go to the front (49.99%), like the toss '
                                       'of a coin for each. A game with the same random seed repeats the list on every loop (#857).', 205745, 0),
    'unit list: turned twice when the enemy goes': ('From loop 1 to 2 of a recording, where the recorder removes the enemy, the list is turned twice. '
                                                    'The workers make one step there as always.', 44, 0),
    'its turn: nobody there any more': ("The worker sees the others as they stand at its own turn (from here on, where SC2's list order was recorded): those "
                                        'the list names before it as this row has them, with the orders the next one shows, those after it as they were one '
                                        'loop earlier. A miner whose cargo shows one loop later has finished and is not there. When that leaves nobody at '
                                        'the dock the worker stays.', 42, 0),
    'its turn: 25 or fewer left': ('One there, seen so, and it has 25 loops or fewer left or has not begun: the worker stays. One limit, no toss. All 20 '
                                   'against it are among the 21 at "24 or fewer left".', 2569, 20),
    'its turn: 26 or more left': ('One there with 26 or more left: it leaves exactly when another patch is worth going to. Nobody was sent there and '
                                  'nobody is there, or one with 25 or fewer left. How many belong to it does not matter.', 1833, 0),
    'its turn: two or more there': ('Two or more there: it leaves exactly when another patch has fewer, those there and those sent there counted alike.',
                                    2961, 1),
    'its turn: to an acceptable patch': ('A worker that is sent on while some patch is worth going to is sent to one of those, also from a dock with two or '
                                         'more.', 1670, 0),
    'two at the dock, up to 17 workers': ('Two or more at the dock: the arriving worker leaves.', 751, 25),
    'two at the dock, 24 or 36 workers': ('In a crowd SC2 stays about every second time: when no other patch has fewer, see "its turn: two or more there". '
                                          'For means leaves, against means stays.', 1497, 1748),
    'next harvest': ('The cargo comes 46 loops after the worker is there or after the last cargo at that patch, whichever is later. So a '
                     'patch is free on the loop the cargo appears: the miner still stands there for 8 loops, and nothing locks the patch '
                     'after it. A worker sent on is there one loop after its new order when it need not walk.', 13407, 1),
    'first come': ('Of two workers that wait at one patch the one that landed first mines first.', 1628, 0),
    'first come: landed on one loop': ('Of two that landed on one loop the one that had its turn first on that loop mines first. The one against it '
                                       'is the pair that also stands against "its turn: two or more there", same loop; with the two turns swapped '
                                       'one of them is still wrong there. Not explained, so no rule yet (#902).', 5, 1),
    'pause': ('The first step home comes 8 loops after the cargo, also when another worker already mines there.', 16897, 0),
    'the cargo goes one loop after the landing': ('The worker lands at the nexus with its cargo and still has it on that loop. On the next one it has none and makes the first '
                                                  'step out. The emulator does the same (LiveWorkerCycleTest#paysOnTheLoopAfterTheLanding).', 15947, 0),
    'the minerals grow on the loop the cargo goes': ("The player's minerals, 5 more on the loop after the landing, not on the landing. Only the interrupt-* recordings have them, "
                                                     'one worker each.', 20, 0),
    'interrupted harvest': ('A harvest that is broken off keeps nothing. Sent back, the worker needs the whole 46 loops from landing to cargo '
                            'again, whether 10, 25 or 40 loops were done; told to return, it has no cargo.', 20, 0),
    'minerals': ('On TorchesAIE P0, P1, P2 and P4 start with 1800 minerals, P3, P5, P6 and P7 with 900.', 332, 0),
    'patch numbers': ('arrival-differences-noenemy.txt numbers the patches by their tags, not as the documents do. Its P0, P1, ... P7 are '
                      'p3 p1 p0 p4 p5 p2 p6 p7 on the bottom base and p3 p2 p4 p1 p6 p7 p5 p0 on the top base, in every recording.', 851, 0),
    'together: two patches': ('Of the workers sent on in one loop no two go to one patch, counted by pairs.', 452, 0),
    'together: the same patches': ('Situations recorded more than once, every worker on the map at the same place with the same order: SC2 hands out the '
                                   'same patches.', 85, 4),
    'together: the same worker to the same patch': ('The same situations: each worker gets the same patch again. In 43 it does not, so who comes '
                                                    'first does not follow from the places, and no rule by place or distance can hold.', 46, 43),
    'nothing acceptable: fewest workers': ('Two or more there and no patch acceptable, seen at its own turn: the worker goes to a patch with the fewest '
                                           'workers, those at the dock and those sent there counted alike. Counted where the numbers differ. Seen as on '
                                           'the row of the arrival 29 went against it.', 1106, 0),
    'nothing acceptable: the nearest of them': ('Of those with equally many, both lines clear: the lowest whole number of tiles, then the scan of the map. '
                                                'By pairs. Seen as on the row of the arrival 41 went against it.', 1332, 0),
    'choice: empty dock first': ('Which patch a worker is sent on to, seen at its own turn (no sweep has a case): one with nobody at its dock before one whose '
                                 'worker has 25 loops or fewer left. Seen as on the row of the arrival 12 went against it.', 295, 1),
    'choice: not mined just before': ('The sweeps, one worker mines and one arrives, from here on: a patch not mined in the last 190 loops '
                                      'before one mined in the last 150, whatever the distance. Shown up to 93 loops only: no choice here has a '
                                      'patch mined 94 to 175 loops before.', 1076, 0),
    'choice: whole number': ('Of two patches with a clear line the one at the lower whole number of tiles from the worker to the centre of '
                             'the patch. Counted by pairs: the patch taken against each one passed over.', 4594, 0),
    'choice: clear before blocked': ('At the same whole number the one with the clear line. A line is blocked when it goes through another '
                                     "footprint, that of the worker's own patch too, and comes out on open ground before it is there.", 315, 0),
    'choice: blocked counts one more': ('A patch with a blocked line that is taken before a clear one would also win at one whole number more. '
                                        'So one more is the least it counts. How much it does count is not known.', 2048, 0),
    'choice: one rank, bottom base': ('One blocked patch seen from one exact position, over all sweeps: every choice says how high or how low its rank '
                                      'can be. Counted are those bounded on both sides; for means that one fixed rank fits.', 46, 0),
    'choice: one rank, top base': ('The same on the top base, where SC2 ranks the same place differently from game to game: no rule by position can hold there.', 47, 24),
    'choice: no one rank, between two launches': ('Those 24: each launch alone would allow one rank. Against it: it changes within a launch.', 23, 1),
    'choice: scan of the map': ('Still the same, both lines clear: rows two tiles high by y, then by x, the lowest first.', 358, 0),
}
# The choice of patch by the findings above and by ideas that failed, on the 2920 choices of the sweeps: (what it is, picks right, wrong).
# Look here before trying one. None of them is a rule of SC2, and fewer wrong picks do not make a fitted number one.
IDEAS = {
    'rules': ('The rules as they stand, a blocked line counting one more. A blocked line has a part in all 266 wrong picks.', 2654, 266),
    'rules, bottom base': ('The same, the bottom base alone.', 1398, 62),
    'rules, top base': ('The same, the top base alone.', 1256, 204),
    'memory of 80 loops': ('A patch counts as just mined for 80 loops, not 170.', 2562, 358),
    'memory of 94 loops': ('For 94 loops. No more wrong than 170, so the sweeps do not say which it is.', 2654, 266),
    'memory of 189 loops': ('For 189 loops. The same.', 2654, 266),
    'memory of 200 loops': ('For 200 loops.', 2642, 278),
    'touching footprints leave ground': ('A line that goes from one footprint straight into the next counts as coming out onto open ground.', 2477, 443),
    'edges are open': ('A line that only touches a corner of a footprint or runs along its edge does not meet it.', 2652, 268),
    'own patch lets through': ("The footprint of the worker's own patch never blocks, and any other blocks even when the line leaves it straight "
                               'into the target. The emulator did this until 2026-12-29.', 2460, 460),
    'no memory': ('What was mined before does not matter.', 1744, 1176),
    'exact distance': ('The distance itself in place of its whole number.', 2492, 428),
    'distance to the edge': ('The whole number of the distance to the nearest edge of the patch, not to its centre.', 2507, 413),
    'between centres': ("The whole number of the distance from the centre of the worker's own patch, not from the worker.", 2302, 618),
    'ties by tag': ('Ties go to the lowest tag.', 2593, 327),
    'ties by unit list, first': ("Ties go to the patch SC2's unit list names first.", 2478, 442),
    'ties by unit list, last': ('Ties go to the one it names last.', 2499, 421),
    'blocked counts 2.2 more': ('2.2 tiles are added for a blocked line before the whole number is taken: the best of the additions from 0.5 to 4. '
                                'Fitted, and still wrong.', 2744, 176),
    'path pulled tight': ('A patch with a blocked line ranks by the whole tiles of the path to it, as path-finder.py finds it. Too short on 88 places of '
                          'the bottom base, too long on none.', 2563, 357),
    'length of the search': ('It ranks by the whole tiles of the length that search adds up from edge to edge, before the path is pulled tight. '
                             'Too short on 63 places of the bottom base, too long on none.', 2608, 312),
    'memory before empty dock': ('A patch not mined just before comes first, even with a worker at its dock. All recordings, pairs in which an '
                                 'empty patch was just mined and one with a worker was not.', 0, 60),
    'nothing acceptable: rules': ('From here on where the list order was recorded, a worker sent on from a dock with two or more while no patch is acceptable. The '
                                  'rule as it stands: fewest workers at the dock and sent there, then the nearest, a blocked line counting one more. A blocked '
                                  'line has a part in all 31: no pair with clear lines goes against it.', 1121, 31),
    'nothing acceptable: a patch just mined comes last': ('Among those with equally many, as among acceptable patches. No leave tells the two apart.', 1121, 31),
    'nothing acceptable: all that belong to a patch count': ('Also those on their usual way there or at the nexus, then empty dock first. The emulator did '
                                                             'this until 2026-12-29.', 975, 177),
    'nothing acceptable: nobody sent there comes first': ('A patch nobody was sent to before any other, then the fewest at the dock.', 911, 241),
    'its turn: rules': ('Stay or leave where the list order was recorded: right, wrong. By the rules "its turn" above.', 7405, 21),
    'its turn: all as on this row': ('The same rules, but every other worker is seen as this row has it, whoever comes first.', 7255, 167),
    'its turn: all as one loop earlier': ('The same, everyone seen as one loop earlier.', 7115, 311),
    'its turn: in the order of the list turned round': ('The same, those after it in the list seen as on this row and those before it one loop earlier.',
                                                        6981, 441),
    'its turn: only those at the dock count': ('With two or more there the worker leaves when another dock has fewer; who was sent there does not count.',
                                               7102, 324),
    'its turn: not to a patch with more workers': ('A patch to which more workers belong than to its own, itself counted, is not worth going to. The emulator '
                                                   'did this until 2026-12-29. Counted where it is asked: one there with 26 or more left.', 1831, 2),
    'its turn: the same without that': ('The same arrivals, however many belong to a patch.', 1833, 0),
    'its turn: leaves when another patch has 3 fewer': ('One there with 25 or fewer left: it leaves when to some other patch at least 3 workers fewer belong than to its own, '
                                                        'itself counted. That it always stays is wrong on 20 only.', 2402, 187),
    'its turn: the next one begins at the turn of the miner': ('The one that waits begins when the miner that has finished has its turn, not at its own. The emulator did this '
                                                               'until 2026-12-31 (#944). Counted where the two decide otherwise.', 0, 16),
    'first come: the turn when the patch is free': ('Of two that landed on one loop the one that has its turn first on the loop the patch is free mines first. The '
                                                    'emulator does this.', 2, 4),}
PLACES = [(125, 165.5), (131, 159.5), (131, 161.5), (126, 166.5), (130, 164.5), (129, 165.5), (132, 160.5), (131, 163.5)]   # p0 to p7, top base
BY_TAG = {True: [3, 1, 0, 4, 5, 2, 6, 7], False: [3, 2, 4, 1, 6, 7, 5, 0]}   # bottom base or not


def front_or_not(before, after):
    """Can the list have come about by putting some to the front, each before the last, and leaving the others? Then old places first fall, then rise."""
    places = [before[t] for t in sorted(after, key=after.get) if t in before]
    k = 1
    while k < len(places) and places[k] < places[k - 1]: k += 1
    return all(a < b for a, b in zip(places[k:], places[k + 1:]))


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


def drops(rs, nexus, say):
    """One worker's rows: it is nearest to the nexus on the loop of its landing, and the cargo and the player's minerals change on the next one."""
    for came, landed, went in zip(rs, rs[1:], rs[2:]):
        if not landed['carrying'] or went['carrying'] or not came['gameLoop'] + 2 == landed['gameLoop'] + 1 == went['gameLoop']: continue
        far = [math.dist((r['x'], r['y']), nexus[:2]) for r in (came, landed, went)]
        say('the cargo goes one loop after the landing', far[0] > far[1] < far[2], went['gameLoop'])
        if 'minerals' in went: say('the minerals grow on the loop the cargo goes', went['minerals'] - landed['minerals'] == 5, went['gameLoop'])


def harvests(workers, goal, order, say):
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
        for i, (l, there, me) in enumerate(cargo):
            for _, other, it in cargo[i + 1:]:
                if max(there, other) > l - 46: continue
                if there != other: say('first come', there < other, l)
                elif all(t in order.get(q, {}) for t in (me, it) for q in (there, l - 46)):
                    say('first come: landed on one loop', order[there][me] < order[there][it], l)
                    say('idea: first come: the turn when the patch is free', order[l - 46][me] < order[l - 46][it], l)


def turned_twice(before, after):
    """Read in old places the first k, backwards, and the rest must each fall and then rise."""
    old = [before[t] for t in sorted(after, key=after.get) if t in before]
    one = lambda places: front_or_not(dict(zip(places, places)), dict(zip(places, range(len(places)))))
    return not one(old) and any(one(old[:k][::-1]) and one(old[k:]) for k in range(len(old) + 1))


def walks_from_the_start(workers, goal, docked):
    """{worker: the last loop of the walk to a patch it is on when the recording begins, in the middle of a game}. Whether it comes from the nexus or was
    sent on from another patch no row tells, and only who was sent on counts there. A decision that hangs on it is not counted."""
    until, begins = {}, min(rs[0]['gameLoop'] for rs in workers.values())
    for t, rs in workers.items():
        for r in rs if begins and rs[0]['gameLoop'] == begins else []:
            if goal(r) is None or docked(r) or goal(r) != goal(rs[0]): break
            until[t] = r['gameLoop']
    return until


At = collections.namedtuple('At', 'there sent left belong')   # left: loops the one that mines still needs, 0 when nobody does
# to: the patch it is sent to or None; perhaps: patches somebody may have been sent to; late: patches whose miner has finished and has its turn after this one
Turn = collections.namedtuple('Turn', 'loop worker own to seen perhaps late')


def at_their_turn(loops, order, workers, patches, goal, docked, cargo, first=lambda other, me: other < me):
    """A Turn, with {patch: At}, for every worker that lands at a taken dock, as it sees the others at its turn. Not given are
    arrivals near the end of a recording, where no row tells how long somebody at a dock still needs, and those of walks_from_the_start."""
    sent, stood, home, unsure = set(), set(), {}, walks_from_the_start(workers, goal, docked)
    for t, rs in workers.items():
        on, last = False, None
        for a, b in zip(rs, rs[1:]):
            new = goal(a) is not None and goal(b) is not None and goal(a) != goal(b)
            on = b['gameLoop'] == a['gameLoop'] + 1 and goal(b) is not None and (new or on)
            if on: sent.add((t, b['gameLoop']))
            if on and new and (a['x'], a['y']) == (b['x'], b['y']): stood.add((t, b['gameLoop']))   # it needs this loop to be there
            if b['carrying'] and not a['carrying']: last = goal(a)
            home[t, b['gameLoop']] = last if b['carrying'] else goal(b)
    there = lambda t, l: t in loops[l] and docked(loops[l][t]) and (t, l) not in stood
    for l in order:
        if l - 1 not in loops or l + 1 not in loops: continue
        for me, r in loops[l].items():
            own = goal(r)
            if me not in order[l] or not there(me, l) or there(me, l - 1) and goal(loops[l - 1][me]) == own: continue
            others = [t for t in loops[l] if t != me and t in order[l]]
            if not any(goal(loops[l][t]) == own and docked(loops[l][t]) for t in others): continue
            seen, known = {p: [0, 0, [], sum(home.get((t, l)) == p for t in others)] for p in patches}, True
            late = set()
            for t in others:
                q = l if first(order[l][t], order[l][me]) else l - 1
                if t not in loops[q] or t not in loops[q + 1]: continue
                now, to = goal(loops[q][t]), goal(loops[q + 1][t])
                left = next((c - q for c in cargo[t] if c > q), None)
                if now is not None and left == 1:
                    if q < l: late.add(now)
                    continue
                if there(t, q) and now == to:
                    known &= left is not None
                    seen[now][0] += 1
                    if left is not None and left <= 46: seen[now][2].append(left)
                elif to is not None and (t, q + 1) in sent: seen[to][1] += 1
            new = next((goal(loops[k][me]) for k in (l + 1, l + 2, l + 3) if me in loops.get(k, {}) and goal(loops[k][me]) not in (None, own)), None)
            at = {p: At(n, s, min(left, default=0), b) for p, (n, s, left, b) in seen.items()}
            perhaps = {goal(loops[l][t]) for t in others if unsure.get(t, 0) >= l}
            also = {p: a._replace(sent=a.sent + 1) if p in perhaps else a for p, a in at.items()}
            if known and stays_or_leaves(own, at) == stays_or_leaves(own, also): yield Turn(l, me, own, new, at, perhaps, late)


def acceptable(a): return not a.sent and (a.there == 0 or a.there == 1 and a.left <= 25)


def stays_or_leaves(own, seen, dock_only=False, belong=False):
    """What the rules "its turn" say: (which of them, whether the worker leaves)."""
    here, others = seen[own], [a for p, a in seen.items() if p != own]
    if here.there == 0: return 'nobody there any more', False
    if here.there > 1: return 'two or more there', any(a.there + (0 if dock_only else a.sent) < here.there for a in others)
    if here.left <= 25: return '25 or fewer left', False
    return '26 or more left', any(acceptable(a) and (not belong or a.belong <= here.belong + 1) for a in others)


def judge_turns(arrivals, say):
    """The findings "its turn", and the ideas that failed. arrivals: the same ones with one more way to look, as at_their_turn takes it."""
    for l, _, own, to, seen, perhaps, late in arrivals(lambda other, me: other < me):
        (rule, says), leaves, fine = stays_or_leaves(own, seen), to is not None, [p for p, a in seen.items() if p != own and acceptable(a)]
        not_begun = stays_or_leaves(own, {p: a._replace(left=0) if p in late and a.there == 1 and a.left == 46 else a for p, a in seen.items()})[1]
        if not_begun != says: say('idea: its turn: the next one begins at the turn of the miner', not_begun == leaves, l)
        if leaves and fine and not perhaps: say('its turn: to an acceptable patch', to in fine, l)
        say('its turn: ' + rule, says == leaves, l)
        say('idea: its turn: rules', says == leaves, l)
        belong, none = seen[own].belong + 1, [p for p, a in seen.items() if p != own and not a.there and not a.sent and not a.belong]
        if rule == '25 or fewer left' and none: say('against a patch without a worker: own patch %s' % ('3' if belong == 3 else 'any other number'), leaves, l)
        if rule == '25 or fewer left': say('idea: its turn: leaves when another patch has 3 fewer', leaves == any(belong - a.belong >= 3 for p, a in seen.items() if p != own), l)
        if rule == '25 or fewer left' and belong == 4 and min(a.belong for p, a in seen.items() if p != own) == 1: say('4 against 1', not leaves, l)
        say('idea: its turn: only those at the dock count', stays_or_leaves(own, seen, dock_only=True)[1] == leaves, l)
        if rule != '26 or more left': continue
        say('idea: its turn: not to a patch with more workers', stays_or_leaves(own, seen, belong=True)[1] == leaves, l)
        say('idea: its turn: the same without that', says == leaves, l)
    for name, first in {'all as on this row': lambda other, me: True, 'all as one loop earlier': lambda other, me: False,
                        'in the order of the list turned round': lambda other, me: other > me}.items():
        for a in arrivals(first): say('idea: its turn: ' + name, stays_or_leaves(a.own, a.seen)[1] == (a.to is not None), a.loop)


def sent_on_again(rs, goal, say):
    """Two new orders for one worker that takes no step between them."""
    place, last = lambda r: (r['x'], r['y']), None
    for i in range(2, len(rs)):
        if goal(rs[i - 1]) is None or goal(rs[i]) is None or goal(rs[i - 1]) == goal(rs[i]): continue
        if last and place(rs[last - 1]) == place(rs[last]) == place(rs[i - 1]):
            say('sent on again', rs[i]['gameLoop'] == rs[last]['gameLoop'] + 2, rs[i]['gameLoop'])
        last = i


def sent_on_together(loops, workers, goal, docked, bottom, names):
    """(where every worker on the map stands and goes, the patch each of them is sent to) for each loop on which several are sent on."""
    ways, at = collections.defaultdict(list), lambda r: (r['x'], r['y'], names.get(r.get('orderTargetTag'), -1), r['carrying'])
    for tag, rs in workers.items():
        for i, r in enumerate(rs):
            if not docked(r) or i and docked(rs[i - 1]) and goal(rs[i - 1]) == goal(r): continue
            if not any(t != tag and goal(q) == goal(r) and docked(q) for t, q in loops[r['gameLoop']].items()): continue
            new = next((goal(q) for q in rs[i + 1:i + 4] if q['gameLoop'] <= r['gameLoop'] + 3 and goal(q) not in (None, goal(r))), None)
            if new: ways[r['gameLoop']].append((at(r), names[new]))
    for l, sent in ways.items():
        if len(sent) > 1: yield l, (bottom, tuple(sorted(at(q) for q in loops[l].values()))), sorted(sent)


def launches_alike(cases):
    """The findings "together: the same ...": every situation that was recorded more than once."""
    seen, out = collections.defaultdict(list), []
    for key, sent, where in cases: seen[key].append((sent, where))
    for ways in seen.values():
        if len(ways) < 2: continue
        where = ', '.join(w for _, w in ways)
        out.append(['together: the same patches', len({tuple(sorted(p for _, p in sent)) for sent, _ in ways}) == 1, where])
        out.append(['together: the same worker to the same patch', len({tuple(sent) for sent, _ in ways}) == 1, where])
    return out


def crossing(a, c, patch):
    """Where the line from a to c is inside a footprint, as two parts of its length, or None. Edges belong to the footprint."""
    lo, hi = Fraction(0), Fraction(1)
    for i, half in (0, 4096), (1, 2048):
        way = c[i] - a[i]
        if way == 0:
            if abs(a[i] - patch[i]) > half: return None
            continue
        ends = sorted((Fraction(patch[i] - half - a[i], way), Fraction(patch[i] + half - a[i], way)))
        lo, hi = max(lo, ends[0]), min(hi, ends[1])
        if lo > hi: return None
    return lo, hi


def is_blocked(a, to, patches, own=None):
    """The line comes out of a footprint onto open ground before it is at the target. With own: the failed idea "own patch lets through"."""
    inside = {t: x for t, c in patches.items() if t != own and (x := crossing(a, patches[to], c))}
    if own is not None: return len(inside) > 1
    return any(t != to and end < inside[to][0] and not any(t2 != t and x[0] <= end < x[1] for t2, x in inside.items())
               for t, (_, end) in inside.items())


def is_blocked_if(a, to, patches, touching=False, edges=False):
    """Two failed readings of the rule above: ground between touching footprints, or edges that do not belong to the footprint."""
    along = lambda c: any(a[i] == patches[to][i] and abs(a[i] - c[i]) == half for i, half in ((0, 4096), (1, 2048)))
    inside = {t: x for t, c in patches.items() if (x := crossing(a, patches[to], c)) and not (edges and t != to and (x[0] == x[1] or along(c)))}
    if touching: return any(t != to and end <= inside[to][0] and not any(t2 != t and x[0] < end < x[1] for t2, x in inside.items())
                            for t, (_, end) in inside.items())
    return any(t != to and end < inside[to][0] and not any(t2 != t and x[0] <= end < x[1] for t2, x in inside.items())
               for t, (_, end) in inside.items())


spec = importlib.util.spec_from_file_location('path_finder', os.path.join(HERE, 'path-finder.py'))
path_finder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(path_finder)


@functools.lru_cache(None)
def way_lengths(at, patch):
    """Two failed ranks for a blocked line, in tiles: the path pulled tight, and the length A* adds up on its way (as Net.search does it)."""
    pf, bottom = path_finder, patch[1] < 104 * 4096
    if bottom: at, patch = (at[0], pf.MIRROR - at[1]), (patch[0], pf.MIRROR - patch[1])
    net = pf.net(bottom, False, PLACES.index((patch[0] / 4096, patch[1] / 4096)))
    points = [at, *net.route(at)[0], net.target]
    count, done = itertools.count(), set()
    heap = [(0, next(count), i, at, 0) for i, c in enumerate(net.cells) if net.inside(c, at)]
    while heap:
        _, _, i, here, gone = heapq.heappop(heap)
        if i in done: continue
        done.add(i)
        if i in net.goals: return sum(math.dist(a, b) for a, b in zip(points, points[1:])) / 4096, (gone + pf.far_off(here, net.target)) / 4096
        for k, left, right in net.next[i]:
            to = pf.nearest(here, left, right)
            far = gone + pf.far_off(here, to)
            heapq.heappush(heap, (far + pf.far_off(to, net.target), next(count), k, to, far))
    raise ValueError('no way to the patch')


Choice = collections.namedtuple('Choice', 'tag empty ago blocked blocked_em distance scan listed line touching edges docked sent left tied to_edge centres')


def choices(d, loops, workers, patches, goal, docked, turns):
    """(loop, patch taken, those passed over, 0) for every worker sent on that had an acceptable patch: no worker that was sent on is on its way to
    it, and its dock is empty or its one worker has 25 loops or fewer left. Only those are given. When there was none, all patches are given, and
    the number of workers at the dock it leaves in place of 0. Each worker sees the others at its turn. turns is None in the sweeps, which have no
    list order: there one worker mines and one arrives, the row of the arrival is taken with 24 loops, and only choices of an acceptable patch count."""
    fp = {t: (round(c[0] * 4096), round(c[1] * 4096)) for t, c in patches.items()}
    scan = {t: i for i, t in enumerate(sorted(patches, key=lambda t: (patches[t][1] // 2, patches[t][0])))}
    listed = {o['gameLoop']: {t: i for i, t in enumerate(o['rawOrder'])} for o in d.get('patchObservations') or [] if 'rawOrder' in o}
    mined = [(h['patchTag'], h['arriveLoop'] + 46) for t in d.get('trials') or [] for h in t.get('holders') or [] if h.get('arriveLoop', -1) >= 0]
    sent_on, cargo, leaves, home = set(), collections.defaultdict(list), [], {}
    for tag, rs in workers.items():
        landed, on_the_way = None, False
        last = min(patches, key=lambda p: math.dist((rs[0]['x'], rs[0]['y']), patches[p])) if rs[0]['carrying'] else None
        for i, r in enumerate(rs):
            before = rs[i - 1] if i else None
            if before and r['carrying'] and not before['carrying'] and goal(before):
                gap = r['gameLoop'] > before['gameLoop'] + 1   # the rows of a sweep have gaps: the harvest ended in one
                mined.append((goal(before), landed + 46 if gap and landed is not None else r['gameLoop']))
                last = goal(before)
            if r['carrying']: home[tag, r['gameLoop']] = last   # the patch it comes back to
            if r['carrying'] and not (before and before['carrying']): cargo[tag].append(r['gameLoop'])
            if before: on_the_way = not before['carrying'] and (on_the_way or before.get('orderTargetTag') != r.get('orderTargetTag'))
            if on_the_way: sent_on.add((tag, r['gameLoop']))
            arrives = docked(r) and not (before and docked(before) and goal(before) == goal(r))
            if not docked(r): landed = None
            elif arrives: landed = r['gameLoop']
            new = next((goal(q) for q in rs[i + 1:i + 4] if q['gameLoop'] <= r['gameLoop'] + 3 and goal(q) not in (None, goal(r))), None)
            if arrives and new: leaves.append((r, new))
    taken_dock = lambda r: any(t != r['tag'] and goal(q) == goal(r) and docked(q) for t, q in loops[r['gameLoop']].items())
    leaves = [(r, new, None) for r, new in leaves if taken_dock(r)] if turns is None else [(loops[t.loop][t.worker], t.to, t.seen) for t in turns if t.to and not t.perhaps]
    for r, new, seen in leaves:
        l, own, at, found = r['gameLoop'], goal(r), (round(r['x'] * 4096), round(r['y'] * 4096)), []
        others = [(t, q) for t, q in loops[l].items() if t != r['tag'] and goal(q)]
        for p in patches:
            if p == own: continue
            here = [t for t, q in others if goal(q) == p and docked(q)]
            left = min((c - l for t in here for c in cargo[t] if l < c <= l + 100), default=99)
            sent, there = sum(goal(q) == p and not docked(q) and (t, l) in sent_on for t, q in others), len(here)
            if seen: there, sent, left = seen[p][:3]
            tied = sum(goal(q) == p for _, q in others) + sum(home.get((t, l)) == p for t in loops[l] if t != r['tag'])
            found.append(Choice(p, not there, l - max((c for m, c in mined if m == p and c <= l), default=-9999), is_blocked(at, p, fp),
                                is_blocked(at, p, fp, own), math.dist(at, fp[p]) / 4096, scan[p], listed.get(l, {}).get(p, 0), (at, fp[p]),
                                is_blocked_if(at, p, fp, touching=True), is_blocked_if(at, p, fp, edges=True), there, sent, left, tied,
                                math.hypot(max(abs(at[0] - fp[p][0]) - 4096, 0), max(abs(at[1] - fp[p][1]) - 2048, 0)) / 4096, math.dist(fp[own], fp[p]) / 4096))
        fine = [c for c in found if not c.sent and (c.empty or c.docked == 1 and c.left <= (25 if seen else 24))]
        if not seen and not fine: continue
        among, left_behind = fine or found, seen and seen[own].there
        if new in [c.tag for c in among]: yield l, next(c for c in among if c.tag == new), [c for c in among if c.tag != new], 0 if fine else left_behind


def judge_forced(taken, others, left_behind, say, idea):
    """One choice of a worker that is sent on although no patch is acceptable, from a dock with that many others."""
    number, far = lambda c: c.docked + c.sent, lambda c: (int(c.distance) + c.blocked, c.scan)
    least = min(number(c) for c in others + [taken])
    if any(number(o) != number(taken) for o in others): say('nothing acceptable: fewest workers', number(taken) == least)
    for o in others:
        if number(o) == number(taken) and not o.blocked and not taken.blocked:
            say('nothing acceptable: the nearest of them', (int(taken.distance), taken.scan) < (int(o.distance), o.scan))
    late = lambda c: c.ago <= 170
    for name, key in {'rules': lambda c: (number(c), *far(c)),
                      'a patch just mined comes last': lambda c: (number(c), late(c), *far(c)),
                      'all that belong to a patch count': lambda c: (c.docked >= left_behind, c.tied, not c.empty, late(c), *far(c)),
                      'nobody sent there comes first': lambda c: (c.sent > 0, c.docked, *far(c))}.items():
        idea('nothing acceptable: ' + name, min([taken] + others, key=key) is taken)


def bounds(taken, others):
    """What one choice says about the rank of a blocked patch, in whole tiles: (position and patch, 'most' or 'least', rank)."""
    late, whole = lambda c: c.ago <= 170, lambda c: int(c.distance)
    for o in others:
        if late(o) != late(taken) or o.blocked == taken.blocked: continue
        if taken.blocked: yield taken.line, 'most', whole(o) - (taken.scan > o.scan)
        else: yield o.line, 'least', whole(taken) + (o.scan < taken.scan)


def one_rank(cases):
    """The findings "one rank": they need the choices of all recordings together. Each case with the name of its launch."""
    least, most, alone, out = {}, {}, {}, []
    for (base, line, side, rank), launch in cases:
        low, high = alone.setdefault((base, line), {}).get(launch, (-math.inf, math.inf))
        alone[base, line][launch] = (max(rank, low), high) if side == 'least' else (low, min(rank, high))
        if side == 'least': least[base, line] = max(rank, least.get((base, line), rank))
        else: most[base, line] = min(rank, most.get((base, line), rank))
    for base, line in sorted(least.keys() & most.keys()):
        fits = least[base, line] <= most[base, line]
        where = 'from %s to %s' % tuple((x / 4096, y / 4096) for x, y in line)
        out.append(['choice: one rank, %s base' % base, fits, where])
        if not fits: out.append(['choice: no one rank, between two launches', all(low <= high for low, high in alone[base, line].values()), where])
    return out


def judge(taken, others, sweep, say, idea, base):
    """One choice against every finding about the choice of patch."""
    if not all(taken.empty == o.empty for o in others): say('choice: empty dock first', taken.empty)
    fresh, just = lambda c: c.ago >= 190, lambda c: c.ago <= 150
    for o in others:
        if taken.empty and just(taken) and not o.empty and fresh(o): idea('memory before empty dock', False)
        if not taken.empty and fresh(taken) and o.empty and just(o): idea('memory before empty dock', True)
    if not sweep: return
    if fresh(taken) and any(just(o) for o in others) or just(taken) and any(fresh(o) for o in others): say('choice: not mined just before', fresh(taken))
    whole = lambda c: int(c.distance)
    for o in others:
        if not (fresh(taken) and fresh(o) or just(taken) and just(o)): continue
        if not taken.blocked and not o.blocked:
            if whole(taken) != whole(o): say('choice: whole number', whole(taken) < whole(o))
            else: say('choice: scan of the map', taken.scan < o.scan)
        if whole(taken) == whole(o) and taken.blocked != o.blocked: say('choice: clear before blocked', o.blocked)
        if taken.blocked and not o.blocked: say('choice: blocked counts one more', (whole(taken) + 1, taken.scan) < (whole(o), o.scan))
    late = lambda c: c.ago <= 170   # how long it remembers is not measured exactly; the emulator takes 170
    for name, key in {'rules': lambda c: (late(c), whole(c) + c.blocked, c.scan),
                      'rules, %s base' % base: lambda c: (late(c), whole(c) + c.blocked, c.scan),
                      'memory of 80 loops': lambda c: (c.ago <= 80, whole(c) + c.blocked, c.scan),
                      'memory of 94 loops': lambda c: (c.ago <= 94, whole(c) + c.blocked, c.scan),
                      'memory of 189 loops': lambda c: (c.ago <= 189, whole(c) + c.blocked, c.scan),
                      'memory of 200 loops': lambda c: (c.ago <= 200, whole(c) + c.blocked, c.scan),
                      'touching footprints leave ground': lambda c: (late(c), whole(c) + c.touching, c.scan),
                      'edges are open': lambda c: (late(c), whole(c) + c.edges, c.scan),
                      'own patch lets through': lambda c: (late(c), whole(c) + c.blocked_em, c.scan),
                      'no memory': lambda c: (whole(c) + c.blocked, c.scan),
                      'exact distance': lambda c: (late(c), c.distance + c.blocked),
                      'distance to the edge': lambda c: (late(c), int(c.to_edge) + c.blocked, c.scan),
                      'between centres': lambda c: (late(c), int(c.centres) + c.blocked, c.scan),
                      'ties by tag': lambda c: (late(c), whole(c) + c.blocked, c.tag),
                      'ties by unit list, first': lambda c: (late(c), whole(c) + c.blocked, c.listed),
                      'ties by unit list, last': lambda c: (late(c), whole(c) + c.blocked, -c.listed),
                      'path pulled tight': lambda c: (late(c), int(way_lengths(*c.line)[0]) if c.blocked else whole(c), c.scan),
                      'length of the search': lambda c: (late(c), int(way_lengths(*c.line)[1]) if c.blocked else whole(c), c.scan),
                      'blocked counts 2.2 more': lambda c: (late(c), int(c.distance + 2.2 * c.blocked), c.scan)}.items():
        idea(name, min([taken] + others, key=key) is taken)


def without_rows(d, name, say):
    """Findings that need no row of a worker."""
    for p in d.get('mineralPatches') or []:
        if 'facing' in p: say('patches face 270 degrees', abs(p['facing'] - 1.5 * math.pi) < 1e-5)
    larvae = sorted(k[1] for k in d.get('enemyKilled') or [] if k[0] in ('ZERG_LARVA', 'ZERG_EGG'))
    for a, b in zip(larvae, larvae[1:]): say('a larva every 240 loops', b - a == 240, b)
    for o in d.get('patchObservations') or []:
        if 'rawOrderSameOnSecondRequest' in o: say('unit list: the same when asked twice', o['rawOrderSameOnSecondRequest'], o['gameLoop'])
    if not name.startswith('sweep-pylon'): return
    before = {}
    for t in d['trials']:
        spot = t['patchIndex'], t['reqX'], t['reqY']
        last, before[spot] = before.get(spot), t
        if not last: continue
        kind = 'bottom base, a building or not' if d['thPosition'][1] < 104 else 'a building removed' if last['pylon'] and not t['pylon'] else 'no building removed'
        say(kind + ': another patch is taken', t['pickedTag'] != last['pickedTag'], t['arriveLoop'])
        say(kind + ": SC2's path length changes", t['paths']['fix.p7.e'] != last['paths']['fix.p7.e'], t['arriveLoop'])


def new_workers(workers, first, nexus, bottom, say):
    """A trained worker appears at one of three neighbouring places, for each base its own."""
    for rs in workers.values():
        r = rs[0]
        if r['gameLoop'] > first: say('a new worker appears', tuple(round((r[k] - n) * 4096) for k, n in zip('xy', nexus)) in BORN[bottom], r['gameLoop'])


def turns_at_the_nexus(workers, say):
    """After the drop the facing changes by more than a degree on three loops, and on none of the next three."""
    for rs in workers.values():
        for i in range(1, len(rs) - 6):
            if not rs[i - 1]['carrying'] or rs[i]['carrying'] or rs[i + 5]['gameLoop'] != rs[i - 1]['gameLoop'] + 6: continue   # the sweeps have holes
            turned = [abs(math.remainder(rs[k]['facing'] - rs[k - 1]['facing'], 2 * math.pi)) > math.radians(1) for k in range(i, i + 6)]
            say('a turn at the nexus takes 3 loops', turned == [True] * 3 + [False] * 3, rs[i]['gameLoop'])


def trips(workers, patches):
    """(tiles walked, the patches its order named, the same patches of the trip before and where it stood at the end of that) for every trip
    from the drop at the nexus to the cargo."""
    for rs in workers.values():
        walked = before = None
        for a, b in zip(rs, rs[1:]):
            if a['carrying'] and not b['carrying']: walked, targets = 0, set()
            elif walked is not None:
                walked += math.dist((a['x'], a['y']), (b['x'], b['y']))
                if b['carrying']:
                    yield walked, targets, before
                    walked, before = None, (targets, (b['x'], b['y']))
            if walked is not None and b.get('orderTargetTag') in patches: targets.add(b['orderTargetTag'])


def times_sent_on(rs, goal):
    """For every trip from the nexus to the cargo on which the worker is sent on: how often, and the loop of the first time."""
    count, first = 0, None
    for a, b in zip(rs, rs[1:]):
        if None not in (goal(a), goal(b)) and goal(a) != goal(b): count, first = count + 1, first or b['gameLoop']
        elif b['carrying'] and count:
            yield count, first
            count, first = 0, None


def launches_apart(cases):
    """The mean way in each launch, compared by pairs of launches with equally many workers on one base."""
    means, ways = collections.defaultdict(list), collections.defaultdict(list)
    for kind, launch in cases: ways[kind[:2], launch].append(kind[2])
    for (kind, launch), w in sorted(ways.items()): means[kind].append((sum(w) / len(w), launch))
    return [['two launches, one base: means apart', round(abs(a[0] - b[0]), 3) == LAUNCHES_APART.get(kind), '%s and %s: %.4f and %.4f, %.4f' % (a[1], b[1], a[0], b[0], abs(a[0] - b[0]))]
            for kind, m in means.items() for a, b in itertools.combinations(m, 2)]


def longest(cases):
    """The longest trip to each patch without being sent on, for each number of workers."""
    most = collections.defaultdict(float)
    for key, way in cases: most[key] = max(most[key], way)
    return [['longest trip without being sent on', round(way, 4) == LONGEST.get(number, [0] * 8)[patch], '%d workers to P%d: %.4f' % (number, patch, way)] for (number, patch), way in sorted(most.items())]


def far_side(cases):
    """Trips straight to P4 or P6 whose worker had mined on the side away from the nexus before: longer than every other trip there, and sent on
    the trip before."""
    usual = {p: max(way for patch, way, far, _ in cases if patch == p and not far) for p in FAR_SIDE}
    return [['the longest trips start where a worker comes home from the far side', way > usual[patch] and sent, 'to P%d: %.4f, the others up to %.4f, sent on before: %s' % (patch, way, usual[patch], sent)]
            for patch, way, far, sent in cases if far]


def mean_walks(cases):
    """The table of mean walks, from all recordings of one kind together."""
    walked = collections.defaultdict(list)
    for number, bottom, way in cases: walked[number, bottom].append(way)
    return [['mean walk as in the table', round(sum(w) / len(w), 3) == MEAN_WALK.get(k), '%s workers, %s base: %.4f in %d trips' % (k[0], 'bottom' if k[1] else 'top', sum(w) / len(w), len(w))]
            for k, w in sorted(walked.items())]


def read(path):
    """[finding, holds, where] for every case in one recording."""
    with open(os.path.join(HERE, path)) as f: d = json.load(f)
    name, out = os.path.basename(path).replace('-run1.json', ''), []
    if d.get('opponentRemoved') is not True: return [['LIVE ENEMY', False, name]]
    say = lambda finding, holds, loop=0: out.append([finding, bool(holds), '%s loop %d' % (name, loop)])
    if 'interruptLoop' in d:
        say('interrupted harvest', interrupted(d))
        drops(d['observations'], d['thPosition'], say)   # one worker
        return out
    without_rows(d, name, say)
    patches = {int(k): v[:2] for k, v in (d.get('patchPositions') or {}).items()}
    bottom, order = d.get('thPosition', (0, 0))[1] < 104, {}
    if patches and 'thPosition' in d:
        say('patch numbers', [(patches[t][0], 208 - patches[t][1] if bottom else patches[t][1]) for t in sorted(patches)] == [PLACES[i] for i in BY_TAG[bottom]])
    for o in d.get('patchObservations') or []:
        if o.get('minerals') and not any(c[0] == 'minerals' for c in out):
            at = {(patches[int(k)][0], 208 - patches[int(k)][1] if bottom else patches[int(k)][1]): v for k, v in o['minerals'].items()}
            say('minerals', at == {**dict.fromkeys(RICH, 1800), **dict.fromkeys(POOR, 900)}, o['gameLoop'])
        if 'rawOrder' in o: order[o['gameLoop']] = {t: i for i, t in enumerate(o['rawOrder'])}
    for l in order:
        if l + 1 not in order: continue
        if l == 1: say('unit list: turned twice when the enemy goes', turned_twice(order[l], order[l + 1]), l)
        else: say('unit list: to the front or not', front_or_not(order[l], order[l + 1]), l)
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
    harvests(workers, goal, order, say)
    if name.startswith('production-ramp'): new_workers(workers, min(loops), d['thPosition'], bottom, say)
    if 'facing' in rows[0]: turns_at_the_nexus(workers, say)
    alone = re.match(r'(?:gate1|gather)-(8w-p0-long|12w-p0|16w-p0-long|24w-p0-long|36w-p0-long)-(?:top|bot)-', name)
    if alone:
        number = {t: BY_TAG[bottom][i] for i, t in enumerate(sorted(patches))}
        for way, targets, before in trips(workers, patches):
            sent = len(targets) > 1
            if not sent and before:
                patch, (x, y) = min(targets), before[1]
                right, up = x - patches[patch][0], (patches[patch][1] - y) * (1 if bottom else -1)
                if number[patch] in FAR_SIDE: out.append(['FAR SIDE', (number[patch], way, FAR_SIDE[number[patch]](right, up), len(before[0]) > 1), name])
            say('%d workers: sent on during a trip' % len(workers), sent)
            if len(targets) == 1: out.append(['LONGEST', ((len(workers), number[min(targets)]), way), name])
            out += [['WALK', (len(workers), bottom, way), name], ['WAY', (len(workers), bottom, way), name]]
    judge_turns(lambda first: at_their_turn(loops, order, workers, patches, goal, docked, cargo, first), say)
    turns = None if name.startswith('sweep') else at_their_turn(loops, order, workers, patches, goal, docked, cargo)
    for l, taken, others, forced_from in choices(d, loops, workers, patches, goal, docked, turns):
        if forced_from:
            judge_forced(taken, others, forced_from, lambda finding, holds: say(finding, holds, l), lambda i, right: say('idea: ' + i, right, l))
            continue
        judge(taken, others, name.startswith('sweep'), lambda finding, holds: say(finding, holds, l), lambda i, right: say('idea: ' + i, right, l),
              'bottom' if bottom else 'top')
        if name.startswith('sweep'): out += [['BOUND', ('bottom' if bottom else 'top', *b), name] for b in bounds(taken, others)]
    names = {t: BY_TAG[bottom][i] for i, t in enumerate(sorted(patches))}
    for l, key, sent in sent_on_together(loops, workers, goal, docked, bottom, names):
        to = [p for _, p in sent]
        for i, p in enumerate(to):
            for q in to[i + 1:]: say('together: two patches', p != q, l)
        out.append(['TOGETHER', (key, sent, '%s loop %d' % (name, l)), name])
    for tag, rs in workers.items():
        mined, late = None, None
        sent_on_again(rs, goal, say)
        drops(rs, d['thPosition'], say)
        if not name.startswith('reroute-'):   # there the recorder sends all workers to one patch
            for times, l in times_sent_on(rs, goal):
                if times >= 12: say('sent on 12 times in one trip', times == 12, l)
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


def whole_games():
    """The names of the wrong decisions in whole-game-faults.txt against the recordings."""
    with open(os.path.join(HERE, 'whole-game-faults.txt')) as f: rows = [l.strip().split(' | ') for l in f if l.startswith(('patch |', 'stay or leave |'))]
    out, games = [], {}
    for _, rec, _, _, _, _ in rows:
        if rec in games: continue
        with open(os.path.join(HERE, 'noenemy', rec + '-run1.json')) as f: d = json.load(f)
        if d.get('opponentRemoved') is not True: return [('LIVE ENEMY', False, rec)]
        bottom = d['thPosition'][1] < 104
        games[rec] = ({(o['gameLoop'], str(o['tag'])): (round(o['x'] * 4096), round(o['y'] * 4096)) for o in d['observations']},
                      {o['gameLoop']: [str(t) for t in o['rawOrder']] for o in d['patchObservations'] if 'rawOrder' in o},
                      {p: tuple(round(c * 4096) for c in ((PLACES[p][0], 208 - PLACES[p][1]) if bottom else PLACES[p])) for p in range(8)})
    patch = lambda what, who: int(m.group(1)) if (m := re.search(who + r' P(\d)', what)) else None
    for kind, rec, loop, tag, what, name in rows:
        at, turns, places = games[rec]
        l, mine = int(loop[5:]), patch(what, 'SC2')
        if name == 'blocked line, #927':
            out.append(('whole games: a blocked line', any(is_blocked(at[l, tag], p, places) for p in (mine, patch(what, 'EM'))), '%s %s %s' % (rec, loop, what)))
        turn = turns[l].index
        follows = any(o[1:3] == [rec, loop] and o[3] != tag and turn(o[3]) < turn(tag) and patch(o[4], 'EM') == mine for o in rows)
        out.append(('whole games: follows from another', follows == (name == FOLLOWS), '%s %s %s' % (rec, loop, what)))
    return out


def main():
    with open(HELD) as f: files = [l.strip() for l in f if l.strip() and not l.startswith('#')]
    with mp.Pool(min(8, os.cpu_count() or 1)) as pool: cases = [c for found in pool.map(read, files, chunksize=6) for c in found]
    cases += mean_walks([c[1] for c in cases if c[0] == 'WALK']) + longest([c[1] for c in cases if c[0] == 'LONGEST']) + far_side([c[1] for c in cases if c[0] == 'FAR SIDE']) + one_rank([c[1:] for c in cases if c[0] == 'BOUND']) + launches_apart([c[1:] for c in cases if c[0] == 'WAY']) + launches_alike([c[1] for c in cases if c[0] == 'TOGETHER'])
    cases += whole_games()
    wrong = ['a live enemy in ' + c[2] for c in cases if c[0] == 'LIVE ENEMY']
    for finding, (proves, held, against) in {**FACTS, **{'idea: ' + i: v for i, v in IDEAS.items()}}.items():
        mine = [c for c in cases if c[0] == finding]
        no = [c[2] for c in mine if not c[1]]
        print('%-34s %5d for, %3d against. %s' % (finding, len(mine) - len(no), len(no), proves))
        if '--show' in sys.argv and not finding.startswith('idea'): print('\n'.join('      against: ' + c for c in no))
        if (len(mine) - len(no), len(no)) != (held, against):
            wrong.append('%s: %d for and %d against, written here are %d and %d' % (finding, len(mine) - len(no), len(no), held, against))
    if wrong: sys.exit('NOT AS WRITTEN:\n' + '\n'.join(wrong))


if __name__ == '__main__': main()
