#!/usr/bin/env python3
"""
Is every settled movement rule held by a test? Changes the emulator's rules one at a time, runs the tests that compare it
with SC2's recordings, and puts the source back. A change that leaves the tests green means the rule is not held.
The tests read recordings without an enemy only, so "held" means: held by evidence. About 40 seconds for each rule.

  python3 break-rules.py             all rules, one Maven run each
  python3 break-rules.py braking     only the rules with this word in their name
  python3 break-rules.py --cmd "..." another command to run the tests, after compiling; it must exit with 0 only when they pass
  python3 break-rules.py --check     only looks whether every rule in the list is still found in the code
  python3 break-rules.py --part 0 4  every fourth rule: four clones of the repo side by side need about 15 minutes for all

Run it after adding, changing or removing a rule, and change the list here too. Commit or stash first: it refuses to touch
files with open changes.
"""
import os, subprocess, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../../..'))
MAIN = 'quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/'
WORKER, BLEND, SIM = MAIN + 'SimulatedWorker.java', MAIN + 'VelocityBlend.java', MAIN + 'WorkerSimulation.java'
FINDER, TRIANGLES, PUSH = MAIN + 'PathFinder.java', MAIN + 'GroundTriangles.java', MAIN + 'ClearancePush.java'
LINE = MAIN + 'LineToPatch.java'
CONFIG = 'quarkmind-sc2/src/main/resources/application.properties'
# The slow tests run only when the quick ones stay green: one red test is enough for "held", and "not held" needs them all.
QUICK = 'RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy,LiveWorkerCycleTest,GameStartTest,NextHarvestTest,LoneWalkTest,BrakeDecisionTest,TwoSentOnInOneLoopTest,NothingAcceptableLeftTest,SeenAtItsTurnTest'
SLOW = 'ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy,PathFinderTest'   # the last one alone reads walks sent on to another patch
RUN = "mvn -q -o surefire:test@default-test -pl quarkmind-sc2 -Dtest='%s' -Dquarkus.http.test-port=0"
CMD = RUN % QUICK + ' && ' + RUN % SLOW
COMPILE = 'mvn -q -o resources:resources compiler:compile %scompiler:testCompile -pl quarkmind-sc2'   # the recordings are copied once, no rule changes them
# Assumptions: no recording says which way is right, so nothing can hold them. Take one out when a recording does.
UNKNOWN = {'line that ends exactly at the clearance is clear': 'no recorded line ends exactly 1024 fp from a footprint'}

RULES = [
    ('steers for a place 1 fp beside the centre of the patch', FINDER, 'target  = new int[]{to.x(), to.y()};', 'target  = new int[]{to.x() + (to.kind() == Kind.PATCH ? 1 : 0), to.y()};'),
    ('steers for a place 1 fp beside the centre of the nexus', FINDER, 'target  = new int[]{to.x(), to.y()};', 'target  = new int[]{to.x() + (to.kind() == Kind.TOWN_HALL ? 1 : 0), to.y()};'),
    ('outline of the patch 1 fp further right', SIM, 'return new int[]{pcx, pcy};\n    }\n\n    private int[] depositTargetFp', 'return new int[]{pcx + 1, pcy};\n    }\n\n    private int[] depositTargetFp'),
    ('outline of the patch 1 fp further up', SIM, 'return new int[]{pcx, pcy};\n    }\n\n    private int[] depositTargetFp', 'return new int[]{pcx, pcy + 1};\n    }\n\n    private int[] depositTargetFp'),
    ('outline of the nexus 1 fp further right', SIM, 'w.setPath(pathTo(w.baseIndex, null));\n        return new int[]{bx, by};', 'w.setPath(pathTo(w.baseIndex, null));\n        return new int[]{bx + 1, by};'),
    ('outline of the nexus 1 fp further up', SIM, 'w.setPath(pathTo(w.baseIndex, null));\n        return new int[]{bx, by};', 'w.setPath(pathTo(w.baseIndex, null));\n        return new int[]{bx, by + 1};'),
    ('size: patch 1 fp wider to each side', CONFIG, 'geometry.patch-hw=1.0', 'geometry.patch-hw=1.000245'),
    ('size: patch 1 fp higher to each side', CONFIG, 'geometry.patch-hh=0.5', 'geometry.patch-hh=0.500245'),
    ('size: nexus 1 fp wider to each side', CONFIG, 'geometry.nexus-hw=2.5', 'geometry.nexus-hw=2.500245'),
    ('size: nexus 1 fp higher to each side', CONFIG, 'geometry.nexus-hh=2.5', 'geometry.nexus-hh=2.500245'),
    ('dock outline +1 fp', CONFIG, 'geometry.arrival-outline-radius=0.375', 'geometry.arrival-outline-radius=0.375245'),
    ('dock outline -1 fp', CONFIG, 'geometry.arrival-outline-radius=0.375', 'geometry.arrival-outline-radius=0.374756'),
    ('deposit outline +1 fp', CONFIG, 'geometry.worker-deposit-radius=0.375', 'geometry.worker-deposit-radius=0.375245'),
    ('deposit outline -1 fp', CONFIG, 'geometry.worker-deposit-radius=0.375', 'geometry.worker-deposit-radius=0.374756'),
    ('nexus corner cut +1 fp', CONFIG, 'geometry.nexus-chamfer=1.5', 'geometry.nexus-chamfer=1.500245'),
    ('nexus corner cut -1 fp', CONFIG, 'geometry.nexus-chamfer=1.5', 'geometry.nexus-chamfer=1.499756'),
    ('harvest one loop longer', CONFIG, 'mining-duration-loops=22.0', 'mining-duration-loops=23.0'),
    ('pause after harvest one loop longer', CONFIG, 'post-pickup-loops=8.0', 'post-pickup-loops=9.0'),
    ('top speed 719', BLEND, 'CAP   = 720', 'CAP   = 719'),
    ('acceleration 41', BLEND, 'ACCEL = 40', 'ACCEL = 41'),
    ('heading blend 16:14', BLEND, '15L * u[0]', '14L * u[0]'),
    ('low bit lost after every three bits of q', BLEND, '(16 - bit) / 2', '(16 - bit) / 3'),
    ('turns at once within 1535', BLEND, 'TURN_AT_ONCE = 1536', 'TURN_AT_ONCE = 1535'),
    ('turns at once within 1537', BLEND, 'TURN_AT_ONCE = 1536', 'TURN_AT_ONCE = 1537'),
    ('from rest no old heading', BLEND, 'if (vx == 0 && vy == 0 || left', 'if (left'),
    ('slow asked before near', BLEND, '|| leftAfterStep <= TURN_AT_ONCE)', '|| leftAfterStep <= TURN_AT_ONCE && (long) vx * vx + (long) vy * vy >= ONE)'),
    ('after a push faster than the top speed', BLEND, 'Math.min(CAP, length(vx, vy))', 'length(vx, vy)'),
    ('step longer by rounding not cut back', BLEND, 'if ((long) x * x + (long) y * y <= (long) CAP * CAP) {', 'if (true || x == y) {'),
    ('push: none', WORKER, 'for (int[] box : boxes) {end = ClearancePush.outOf(end[0], end[1], box);}', ''),
    ('push: search ends one place further in', PUSH, 'return new int[]{farX, farY};', 'return new int[]{nearX, nearY};'),
    ('push: bottom side also at the corner of the left', PUSH, 'if (x >= left) {p', 'if (true) {p'),
    ('push: too long a step not halved', WORKER, 'end[0] >> 1, end[1] >> 1', 'end[0], end[1]'),
    ('clearance +1 fp', FINDER, 'CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'CLEARANCE_FP = 1025'),
    ('clearance -1 fp', FINDER, 'CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'CLEARANCE_FP = 1023'),
    ('line that ends exactly at the clearance is clear', FINDER, 'square(b, p) <= (long)', 'square(b, p) < (long)'),
    ('path: nexus not an obstacle', FINDER, 'filter(f -> f != to)', 'filter(f -> f != to && f.kind() != Kind.TOWN_HALL)'),
    ('path: radius +1 fp', FINDER, 'SC2Fixed.fromString("0.3125")', '1281'),
    ('path: radius -1 fp', FINDER, 'SC2Fixed.fromString("0.3125")', '1279'),
    ('path: points rounded up', FINDER, '(unit[0] * RADIUS_FP >> 12)', '(unit[0] * RADIUS_FP + 4095 >> 12)'),
    ('path: points not pushed off the footprint', FINDER, 'pushed.getOrDefault(key(p), p)', 'p'),
    ('path: points not thinned', FINDER, 'if (out.isEmpty() || !near(p, out.getLast())) {out.add(p);}', 'out.add(p);'),
    ('path: not smoothed', FINDER, '{thin.remove(i);} else', '{i++;} else'),
    ('path: corners of the target do not count in a line to it', FINDER, 'if (passesWithin(c, a, b)) {return false;}', ''),
    ('path: they count from a place of entry too', FINDER, 'entries.contains(key(thin.get(i))) ? clear(from, next) : sees(from, next)', 'sees(from, next)'),
    ('path: points near the worker stay when it sets off', FINDER, 'while (!way.isEmpty() && near(', 'while (pos == null && near('),
    ('path: near points go on a new search too', FINDER, 'if (way.isEmpty() || to == null ||', 'if (true || to == null ||'),
    ('search: distance to the target ignored', FINDER, 'gone + distance(at, target)', 'gone'),
    ('mesh: triangle on the side of the target open', FINDER, ': middleOnSide(own, t))', ': false)'),
    ('mesh: target corners on the side of an earlier footprint stay', FINDER, 'home ? List.of() : cornersOnEarlierSides(layout, to)', 'List.of()'),
    ('mesh: ties on a circle the other way round', TRIANGLES, 'sign  = Long.signum(last == a', 'sign  = -Long.signum(last == a'),
    ('mesh: patches in the order of the list, not as SC2 made them', SIM, 'made.sort(Comparator.comparing(m -> new java.math.BigInteger(m.tag)));', ''),
    ('point let go at a fixed 395', FINDER, 'square(pos, way.getFirst()) <= lastStepSq', 'square(pos, way.getFirst()) < 395L * 395'),
    ('point exactly as far away as the last step was long is kept', FINDER, 'square(pos, way.getFirst()) <= lastStepSq', 'square(pos, way.getFirst()) < lastStepSq'),
    ('point let go 1 fp later', FINDER, 'square(pos, way.getFirst()) <= lastStepSq', 'square(pos, way.getFirst()) < Math.pow(Math.sqrt(lastStepSq) - 1, 2)'),
    ('last point: kept when the target is in sight', FINDER, 'atLast() && clear(pos, target)', 'pos == null'),
    ('any point: let go when the target is in sight', FINDER, 'atLast() && clear(pos, target)', '!way.isEmpty() && clear(pos, target)'),
    ('last point: no new search when it is near', FINDER, '} else if (!there && atLast()', '} else if (pos == null && atLast()'),
    ('looks again while walking: never', FINDER, 'if (!clear(pos, aim()) && !leadsPastThis(pos)) {', 'if (pos == null) {'),
    ('looks again: also takes a path that only leaves points out', FINDER, ' && !leadsPastThis(pos)) {', ') {'),
    ('braking: no extra loop while braking', WORKER, '(braking ? 1 : 0)', '0'),
    ('braking: extra loop always', WORKER, '(braking ? 1 : 0)', '1'),
    ('braking: stopping point 1/256 further per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 129)'),
    ('braking: stopping point 1/256 nearer per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 127)'),
    ('braking: speed cut instead of rounded', WORKER, 'long loops = VelocityBlend.lengthRounded(velXFp, velYFp)', 'long loops = (long) Math.hypot(velXFp, velYFp)'),
    ('handover: the patch is taken until the turn of the miner that has finished', SIM, 'currentLoop < miner.phaseEndLoop', 'true'),
    ('handover: the next one starts a loop after the cargo', SIM, 'miner -> currentLoop < miner.phaseEndLoop)', 'miner -> true) || currentLoop <= w.assignedPatch.lastMinedLoop'),
    ('handover: the patch is taken while the miner stands there', SIM, 'miner -> currentLoop < miner.phaseEndLoop)',
     'miner -> true) || currentLoop < w.assignedPatch.lastMinedLoop + 8'),
    ('handover: who landed last mines first', SIM, '.min(Comparator.comparingDouble(w -> w.landedLoop))', '.max(Comparator.comparingDouble(w -> w.landedLoop))'),
    ('sent on: stands for a loop first', SIM, 'if (isInsidePatchOutline(w.position, target.position)) {w.walkStartLoop', 'if (true) {w.walkStartLoop'),
    ('sent on: does not start from rest', SIM, 'rerouteCount++;\n', 'rerouteCount++; w.velXFp = 80;\n'),
    ('sent on: at the next patch already, there at once', SIM, '{w.walkStartLoop = currentLoop + 2;}', '{}'),
    ('sent on: a worker taken off still counts as sent on when it goes to a patch again', SIM, '        w.rerouted         = false;\n        if (w.baseIndex < 0', '        if (w.baseIndex < 0'),
    ('own turn: every other worker is seen as it stands now', SIM, '(miner.handledLoop == currentLoop ? currentLoop : currentLoop - 1)', 'currentLoop'),
    ('own turn: every other worker is seen as on the loop before', SIM, '(miner.handledLoop == currentLoop ? currentLoop : currentLoop - 1)', '(currentLoop - 1)'),
    ('own turn: a miner that has finished is still there', SIM, 'if (left <= 1) {', 'if (left < -999) {'),
    ('own turn: one that waits and has not begun counts with a whole harvest', SIM, 'if (other.waitingSinceLoop > 0) {', 'if (other.waitingSinceLoop > 0) {harvesterLr = Math.max(harvesterLr, 46);'),
    ('worth waiting: 24 loops left at most', SIM, 'WORTH_WAITING_LOOPS = 25.0', 'WORTH_WAITING_LOOPS = 24.0'),
    ('worth waiting: 26 loops left too', SIM, 'WORTH_WAITING_LOOPS = 25.0', 'WORTH_WAITING_LOOPS = 26.0'),
    ('two at the dock: who was sent to another patch does not count there', SIM, 'patches[i].workersThereOrSent() < occupants', 'patches[i].workersAtDock < occupants'),
    ('patch choice: a patch another worker was just sent to is free', SIM, 'if (sentThere > 0) {return false;}', ''),
    ('patch choice: not to a patch to which more workers belong', SIM, 'if (!twoPlus && !patches[i].isAcceptable()) continue;', 'if (!twoPlus && (!patches[i].isAcceptable() || patches[i].totalWorkers > self.totalWorkers + 1)) continue;'),
    ('patch choice ignores the number of workers', SIM, '                .thenComparingInt(Candidate::workersThereOrSent)\n', ''),
    ('patch choice: who was sent there does not count', SIM, 'new Candidate(i, acceptable, patches[i].workersThereOrSent(),', 'new Candidate(i, acceptable, patches[i].workersAtDock,'),
    ('patch choice: just mined counts also when nothing is acceptable', SIM, 'acceptable && patches[i].recentlyMined', 'patches[i].recentlyMined'),
    ('patch choice ignores the distance', SIM, '                .thenComparingInt(Candidate::wholeDistance)\n', ''),
    ('patch choice: a blocked line counts nothing', SIM, 'wholeDistance += 1;', 'wholeDistance += 0;'),
    ('patch choice: the own patch does not block the line', SIM, 'if (!patches[i].depleted) {centres[i]', 'if (!patches[i].depleted && i != currentPatch) {centres[i]'),
    ('patch choice: a line straight from a footprint into the target is blocked', LINE, ' && comesOutBeforeTheTarget(parts, i, target)', ''),
    ('patch choice: open ground between footprints that touch', LINE, 'parts[i].leaveOf) < 0) {return false;}', 'parts[i].leaveOf) < -1) {return false;}'),
]


def outdated(rules):
    """The rules whose text is not in the code exactly once."""
    wrong = []
    for name, file, old, _ in rules:
        with open(os.path.join(ROOT, file), encoding='utf-8', newline='') as f: n = f.read().count(old)
        if n != 1: wrong.append('%s: "%s" is in %s %d times, expected once' % (name, old.strip(), file, n))
    return wrong


def main():
    args = sys.argv[1:]
    cmd = args.pop(args.index('--cmd') + 1) if '--cmd' in args else CMD
    part = [int(args.pop(args.index('--part') + 1)) for _ in range(2)] if '--part' in args else [0, 1]
    words = [a for a in args if a not in ('--cmd', '--check', '--part')]
    rules = [r for r in RULES if not words or any(w in r[0] for w in words)][part[0]::part[1]]
    wrong = outdated(rules)
    if wrong: sys.exit('\n'.join(wrong))
    if '--check' in args:
        print('%d rules, all found in the code' % len(rules))
        return
    if subprocess.run(['git', 'diff', '--quiet', 'HEAD', '--'] + sorted({r[1] for r in RULES}), cwd=ROOT).returncode:
        sys.exit('The emulator has open changes. Commit or stash them first.')
    works = lambda command: subprocess.run(command, shell=True, cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
    if not works(COMPILE % 'resources:testResources '): sys.exit('The code does not compile without any change')
    if not works(cmd): sys.exit('The tests fail without any change. Run: ' + cmd)
    loose = 0
    for name, file, old, new in rules:
        path = os.path.join(ROOT, file)
        with open(path, encoding='utf-8', newline='') as f: source = f.read()
        try:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source.replace(old, new))
            compiles = works(COMPILE % '')
            held = compiles and not works(cmd)
        finally:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source)
        loose += not compiles or held == (name in UNKNOWN)
        print('%-60s %s' % (name, 'DOES NOT COMPILE, proves nothing' if not compiles else ('held' if held else 'NOT HELD') if name not in UNKNOWN else
                            'held now: take it out of UNKNOWN' if held else 'an assumption: ' + UNKNOWN[name]), flush=True)
    if not works(COMPILE % ''): sys.exit('The source is back, but does not compile: the classes in target/ are those of the last broken rule')
    sys.exit('%d rules are not as they should be' % loose if loose else 0)


if __name__ == '__main__': main()
