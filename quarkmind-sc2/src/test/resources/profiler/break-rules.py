#!/usr/bin/env python3
"""
Is every settled movement rule held by a test? Changes the emulator's rules one at a time, runs the tests that compare it
with SC2's recordings, and puts the source back. A change that leaves the tests green means the rule is not held.

  python3 break-rules.py             all rules, one Maven run each
  python3 break-rules.py braking     only the rules with this word in their name
  python3 break-rules.py --cmd "..." another command to run the tests; it must exit with 0 only when they pass

Run it after adding a rule, and add the rule here. Commit or stash first: it refuses to touch files with open changes.
"""
import os, subprocess, sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../../..'))
MAIN = 'quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/'
WORKER, BLEND, SIM = MAIN + 'SimulatedWorker.java', MAIN + 'VelocityBlend.java', MAIN + 'WorkerSimulation.java'
CONFIG = 'quarkmind-sc2/src/main/resources/application.properties'
TESTS = 'RecordedWalkReplayTest,LiveWorkerCycleTest,GameStartTest,LoneWalkTest,BrakeDecisionTest,ArrivalDecisionTest'
CMD = 'mvn -q -o test -pl quarkmind-sc2 -Dtest=' + TESTS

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
    ('corner clearance +1 fp', WORKER, 'int PATH_CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'int PATH_CLEARANCE_FP = 1025'),
    ('corner clearance -1 fp', WORKER, 'int PATH_CLEARANCE_FP = SC2Fixed.fromString("0.25")', 'int PATH_CLEARANCE_FP = 1023'),
    ('corner at exactly the clearance is clear', WORKER, 'ox * ox + oy * oy <= (long)', 'ox * ox + oy * oy < (long)'),
    ('corner point +1 fp', WORKER, 'WAYPOINT_SHIFT_FP = SC2Fixed.fromString("0.3125")', 'WAYPOINT_SHIFT_FP = 1281'),
    ('corner point -1 fp', WORKER, 'WAYPOINT_SHIFT_FP = SC2Fixed.fromString("0.3125")', 'WAYPOINT_SHIFT_FP = 1279'),
    ('nexus mesh: not an obstacle', WORKER, 'return townHall == null || !passesTooClose(x0, y0, x1, y1, townHall);', 'return true;'),
    ('nexus mesh: a half rounded towards the corner', MAIN + 'WalkingMesh.java', 'Long.signum(dy) * 2048L', 'Long.signum(dy) * 2047L'),
    ('nexus mesh: shortest way to a point', WORKER, 'if (best >= 0 && townHall != null) {best =', 'if (best < -9) {best ='),
    ('nexus mesh: point 1 fp nearer', MAIN + 'WalkingMesh.java', 'SC2Fixed.fromString("0.3125")', 'SC2Fixed.fromString("0.3125") - 1'),
    ('second look: on every loop', WORKER, '++loopsOnRoute % 2 == 1', '++loopsOnRoute % 2 >= 0'),
    ('second look: on even loops', WORKER, '++loopsOnRoute % 2 == 1', '++loopsOnRoute % 2 == 0'),
    ('second look: never', WORKER, '++loopsOnRoute % 2 == 1', '++loopsOnRoute < 0'),
    ('corner let go at a fixed 395', WORKER, '(stepSq == 0 ? SKIPPED_FROM_REST_FP * SKIPPED_FROM_REST_FP : stepSq)', '395L * 395'),
    ('corner let go 1 fp later', WORKER, 'SKIPPED_FROM_REST_FP : stepSq)) {', 'SKIPPED_FROM_REST_FP : Math.pow(Math.sqrt(stepSq) - 1, 2))) {'),
    ('corner points beside a corner cut short on the way home too', WORKER, 'return !home && clear(', 'return clear('),
    ('corner points beside a corner never cut short', WORKER, 'return !home && clear(', 'return false && clear('),
    ('diagonal point +1 fp', WORKER, 'DIAGONAL_SHIFT_FP = 906', 'DIAGONAL_SHIFT_FP = 907'),
    ('diagonal point -1 fp', WORKER, 'DIAGONAL_SHIFT_FP = 906', 'DIAGONAL_SHIFT_FP = 905'),
    ('diagonal point on both bases for P4', WORKER, 'if (opposite && awayX == awayY) {return null;}', ''),
    ('diagonal point always taken', WORKER, 'return point == 0 || point > 0 == corner > 0;', 'return true;'),
    ('route chosen by the line to the edge, not the centre', WORKER, 'if (clear(posX, posY, targetXFp, targetYFp)) {return STRAIGHT;}', 'if (clearToTarget(posX, posY)) {return STRAIGHT;}'),
    ('braking: no extra loop while braking', WORKER, '(braking ? 1 : 0)', '0'),
    ('braking: extra loop always', WORKER, '(braking ? 1 : 0)', '1'),
    ('braking: stopping point 1/256 further per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 129)'),
    ('braking: stopping point 1/256 nearer per loop', WORKER, 'velXFp * loops * 128)', 'velXFp * loops * 127)'),
    ('braking: speed cut instead of rounded', WORKER, 'long loops = VelocityBlend.lengthRounded(velXFp, velYFp)', 'long loops = (long) Math.hypot(velXFp, velYFp)'),
    ('patch choice ignores whether the dock is empty', SIM, '                .thenComparing(Candidate::emptyDock, Comparator.reverseOrder())\n', ''),
    ('patch choice ignores the distance', SIM, '                .thenComparingInt(Candidate::wholeDistance)\n', ''),
]


def main():
    args = sys.argv[1:]
    cmd = args.pop(args.index('--cmd') + 1) if '--cmd' in args else CMD
    words = [a for a in args if a != '--cmd']
    rules = [r for r in RULES if not words or any(w in r[0] for w in words)]
    if subprocess.run(['git', 'diff', '--quiet', 'HEAD', '--', WORKER, BLEND, SIM, CONFIG], cwd=ROOT).returncode:
        sys.exit('The emulator has open changes. Commit or stash them first.')
    green = lambda: subprocess.run(cmd, shell=True, cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
    if not green(): sys.exit('The tests fail without any change. Run: ' + cmd)
    loose = 0
    for name, file, old, new in rules:
        path = os.path.join(ROOT, file)
        with open(path, encoding='utf-8', newline='') as f: source = f.read()
        if source.count(old) != 1: sys.exit('%s: "%s" is in %s %d times, expected once' % (name, old.strip(), file, source.count(old)))
        try:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source.replace(old, new))
            held = not green()
        finally:
            with open(path, 'w', encoding='utf-8', newline='') as f: f.write(source)
        loose += not held
        print('%-50s %s' % (name, 'held' if held else 'NOT HELD'), flush=True)
    sys.exit('%d rules are not held by a test' % loose if loose else 0)


if __name__ == '__main__': main()
