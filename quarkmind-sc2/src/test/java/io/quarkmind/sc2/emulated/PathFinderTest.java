package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** SC2's path finder in the game code (#916). */
class PathFinderTest {

    /**
     * The game code and {@code profiler/path-finder.py} are one path finder: on every loop of every recorded walk, 15163 of them, both
     * steer for the same point and end the step on the same fp. So all that {@code compare-walks.py --check} holds for the script,
     * every exact walk and every finding about SC2, holds for the game too. Without an enemy only, as the script reads them.
     */
    @Test
    void steersAndStepsAsTheScriptOnEveryRecordedLoop(@TempDir Path dir) throws Exception {
        Path steps  = dir.resolve("steps.txt");
        var  script = ProfilerScript.run("compare-walks.py", "--steps", steps.toString());
        assertEquals(0, script.exitCode(), script.output());
        List<String> lines = Files.readAllLines(steps), different = lines.parallelStream().flatMap(l -> differences(l).stream()).toList();
        assertEquals(List.of(), different.stream().limit(20).toList(), different.size() + " loops differ");
        assertEquals(15163, lines.size(), "walks");
    }

    /** base, h for home, first patch, patch | per loop: SC2's place, the aim, the end of the step (0 0: not made by one step from here). */
    private static List<String> differences(String line) {
        String[]     head   = line.substring(0, line.indexOf('|')).split(" ");
        int[][]      loops  = Arrays.stream(line.substring(line.indexOf('|') + 1).split(";"))
                                    .map(l -> Arrays.stream(l.split(" ")).mapToInt(Integer::parseInt).toArray()).toArray(int[][]::new);
        boolean      bottom = head[0].equals("bottom"), home = head[1].equals("h");
        int          first  = Integer.parseInt(head[2]), patch = Integer.parseInt(head[3]);
        PathFinder   to     = home ? TorchesAIE.home(bottom) : TorchesAIE.toPatch(bottom, patch);
        PathFinder.Walk walk = home || first == patch ? to.walk() : TorchesAIE.toPatch(bottom, first).walk();
        List<String> out    = new ArrayList<>();
        int          vx     = 0, vy = 0;
        for (int i = 0; i < loops.length; i++) {
            int[] l = loops[i];
            if (i == 1 && !home && first != patch) {walk = to.walk();}   // sent on after its first step
            if (i > 0) {
                vx = l[0] - loops[i - 1][0];
                vy = l[1] - loops[i - 1][1];
            }
            int[] aim = walk.aim(l[0], l[1], (long) vx * vx + (long) vy * vy);
            if (aim[0] != l[2] || aim[1] != l[3]) {out.add("%s loop %d: aim %s, script (%d, %d)".formatted(line.substring(0, 30), i, Arrays.toString(aim), l[2], l[3]));}
            if (l[4] == 0) {continue;}
            boolean same = false;
            for (int op : new int[]{1, -1}) {
                int[] v = SimulatedWorker.displacement(l[0], l[1], vx, vy, new int[]{l[2], l[3]}, op, to.patches());
                same |= l[0] + v[0] == l[4] && l[1] + v[1] == l[5];
            }
            if (!same) {out.add("%s loop %d: no step ends at the script's (%d, %d)".formatted(line.substring(0, 30), i, l[4], l[5]));}
        }
        return out;
    }
}
