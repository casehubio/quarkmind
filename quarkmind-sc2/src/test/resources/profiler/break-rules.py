#!/usr/bin/env python3
"""
Is every settled movement rule held by a test? Changes the emulator's rules one at a time, runs the tests that compare it
with SC2's recordings, and puts the source back. A change that leaves the tests green means the rule is not held.
The tests read recordings without an enemy only, so "held" means: held by evidence. About 40 seconds for each rule.

  python3 break-rules.py             all rules, one Maven run each
  python3 break-rules.py braking     only the rules with this word in their name
  python3 break-rules.py --cmd "..." another command to run the tests; it must exit with 0 only when they pass
  python3 break-rules.py --check     only looks whether every rule in the list is still found in the code
  python3 break-rules.py --part 0 3  every third rule: three clones of the repo side by side need 11 minutes instead of 30

Run it after adding, changing or removing a rule, and change the list here too. Commit or stash first: it refuses to touch
files with open changes.
"""
import os, subprocess, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../../..'))
MAIN = 'quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/'
WORKER, BLEND, SIM = MAIN + 'SimulatedWorker.java', MAIN + 'VelocityBlend.java', MAIN + 'WorkerSimulation.java'
MESH, PUSH = MAIN + 'WalkingMesh.java', MAIN + 'ClearancePush.java'
CONFIG = 'quarkmind-sc2/src/main/resources/application.properties'
TESTS = ('RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy,LiveWorkerCycleTest,GameStartTest,LoneWalkTest,BrakeDecisionTest,'
         'ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy')
CMD = ('mvn -q -o resources:resources compiler:compile resources:testResources compiler:testCompile -pl quarkmind-sc2 && '
       "mvn -q -o surefire:test@default-test -pl quarkmind-sc2 -Dtest='" + TESTS + "' -Dquarkus.http.test-port=0")
# Assumptions: no recording says which way is right, so nothing can hold them. Take one out when a recording does.
UNKNOWN = {'line that ends exactly at the clearance is clear': 'no recorded line ends exactly 1024 fp from a footprint'}

RULES = [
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
    ('from rest no old heading', BLEND, 'vy == 0) {return d;}', 'vy == 0) {return new int[]{0, 0};}'),
    ('push: none', WORKER, 'if (neighbourBoxesFp == null) {return;}', 'if (true) {return;}'),
    ('push: search ends one place further in', PUSH, 'return new int[]{farX, farY};', 'return new int[]{nearX, nearY};'),
    ('corner clearance +1 fp', WORKER, 'int PATH_CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'int PATH_CLEARANCE_FP = 1025'),
    ('corner clearance -1 fp', WORKER, 'int PATH_CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'int PATH_CLEARANCE_FP = 1023'),
    ('line that ends exactly at the clearance is clear', WORKER, 'ox * ox + oy * oy <= (long)', 'ox * ox + oy * oy < (long)'),
    ('mesh: nexus not an obstacle', WORKER, 'return townHall == null || !passesTooClose(x0, y0, x1, y1, townHall);', 'return true;'),
    ('mesh: points 1 fp nearer', MESH, 'SC2Fixed.fromString("0.3125")', 'SC2Fixed.fromString("0.3125") - 1'),
    ('mesh: points 1 fp further', MESH, 'SC2Fixed.fromString("0.3125")', 'SC2Fixed.fromString("0.3125") + 1'),
    ('mesh: points cut, not rounded up', MESH, 'Math.abs(unit[0]) * SHIFT_FP + 4095', 'Math.abs(unit[0]) * SHIFT_FP'),
    ('mesh: shortest way to a point on the way out', WORKER, 'if (best >= 0 && townHall != null) {best =', 'if (best < -9) {best ='),
    ('mesh: first point first on the way home too', WORKER, 'if (best >= 0 && townHall != null) {best =', 'if (best >= 0) {best ='),
    ('mesh: no second point round the same corner', WORKER, 'heading = last ? nextRoundTheCorner(heading)', 'heading = last ? STRAIGHT'),
    ('mesh: second point also when its edge ends at the target', WORKER, '|| b.edgeEndsAtTarget ||', '||'),
    ('looks again while walking: never', WORKER, 'legWasClear && !legIsClear(posX, posY)', 'false'),
    ('corner let go at a fixed 395', WORKER, '(stepSq == 0 ? SKIPPED_FROM_REST_FP * SKIPPED_FROM_REST_FP : stepSq)', '395L * 395'),
    ('corner let go 1 fp later', WORKER, 'SKIPPED_FROM_REST_FP : stepSq)) {', 'SKIPPED_FROM_REST_FP : Math.pow(Math.sqrt(stepSq) - 1, 2))) {'),
    ('corner let go within 1024: never', WORKER, 'if (outlineChamferFp == 0 && leftSq <', 'if (outlineChamferFp < 0 && leftSq <'),
    ('corner let go within 1024: on the way home too', WORKER, 'if (outlineChamferFp == 0 && leftSq <', 'if (leftSq <'),
    ('corner let go on the way home by the line to the centre only', WORKER, '&& (outlineChamferFp == 0 || openToTheNexus(posX, posY));', ';'),
    ('diagonal point +1 fp', WORKER, 'VelocityBlend.normalise(4096, 4096))[0]', 'VelocityBlend.normalise(4096, 4096))[0] + 1'),
    ('diagonal point -1 fp', WORKER, 'VelocityBlend.normalise(4096, 4096))[0]', 'VelocityBlend.normalise(4096, 4096))[0] - 1'),
    ('diagonal point on both bases for P4', WORKER, 'if (opposite && awayX == awayY) {return null;}', ''),
    ('diagonal point always taken', WORKER, 'return point == 0 || point > 0 == corner > 0;', 'return true;'),
    ('route chosen by the line to the edge, not the centre', WORKER, 'if (clearToCentre(posX, posY)) {return STRAIGHT;}', 'if (clearToTarget(posX, posY)) {return STRAIGHT;}'),
    ('braking: no extra loop while braking', WORKER, '(braking ? 1 : 0)', '0'),
    ('braking: extra loop always', WORKER, '(braking ? 1 : 0)', '1'),
    ('braking: stopping point 1/256 further per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 129)'),
    ('braking: stopping point 1/256 nearer per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 127)'),
    ('braking: speed cut instead of rounded', WORKER, 'long loops = VelocityBlend.lengthRounded(velXFp, velYFp)', 'long loops = (long) Math.hypot(velXFp, velYFp)'),
    ('patch choice ignores whether the dock is empty', SIM, '                .thenComparing(Candidate::emptyDock, Comparator.reverseOrder())\n', ''),
    ('patch choice ignores the distance', SIM, '                .thenComparingInt(Candidate::wholeDistance)\n', ''),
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
    green = lambda: subprocess.run(cmd, shell=True, cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
    if not green(): sys.exit('The tests fail without any change. Run: ' + cmd)
    loose = 0
    for name, file, old, new in rules:
        path = os.path.join(ROOT, file)
        with open(path, encoding='utf-8', newline='') as f: source = f.read()
        try:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source.replace(old, new))
            held = not green()
        finally:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source)
        loose += held == (name in UNKNOWN)
        print('%-60s %s' % (name, ('held' if held else 'NOT HELD') if name not in UNKNOWN else
                            'held now: take it out of UNKNOWN' if held else 'an assumption: ' + UNKNOWN[name]), flush=True)
    sys.exit('%d rules are not as they should be' % loose if loose else 0)


if __name__ == '__main__': main()
