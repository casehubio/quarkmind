package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.sc2.replay.MapTerrainCache;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The emulator repeats itself: two fresh games with the same input do the same in one JVM (#843, physics doc §1b). It proves nothing about
 * SC2. Every comparison with a recording rests on it: a walk that is exact today must be exact tomorrow.
 *
 * <p>It was broken once, by a collection that was iterated in the order of {@code System.identityHashCode}. That order changes with every
 * object made, so the second game in a JVM differs while the first one of every run looks the same.
 */
class TwoFreshGamesTest {

    /** 12 workers, terrain and physics engine on: every worker in the same place on every loop, and the same minerals. */
    @Test
    void theSameGameTwiceIsTheSameOnEveryLoop() {
        List<String> first = play();
        assertThat(first).as("positions recorded").hasSizeGreaterThan(12 * 1000);
        assertThat(play()).isEqualTo(first);
    }

    /** The mesh for army units and transfers, where the fault was: a mesh built anew gives the same paths. */
    @Test
    void aMeshBuiltTwiceGivesTheSamePaths() {
        TerrainGrid  grid  = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid").orElseThrow();
        List<String> first = paths(grid);
        assertThat(first).as("paths with a corner in them").anyMatch(p -> p.split("Point2d").length > 3);
        assertThat(paths(grid)).isEqualTo(first);
    }

    private static List<String> play() {
        EmulatedGame game = OneWorkerEverySetUpTest.gameWithTerrainAndEngine(false);
        List<String> seen = new ArrayList<>();
        game.workerSimulation().setPerLoopCallback((loop, tag, pos, speed, task, target) -> seen.add(loop + " " + tag + " " + pos + " " + task));
        for (int t = 0; t < 60; t++) {
            game.tick();
            seen.add("minerals " + game.snapshot().minerals());
        }
        return seen;
    }

    private static List<String> paths(TerrainGrid grid) {
        NavMeshPathfinder pathfinder = new NavMeshPathfinder(NavMeshBuilder.build(grid), grid);
        Random            rng        = new Random(843);
        List<String>      paths      = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            Point2d from = new Point2d(20 + rng.nextFloat() * 120, 20 + rng.nextFloat() * 160);
            Point2d to   = new Point2d(20 + rng.nextFloat() * 120, 20 + rng.nextFloat() * 160);
            paths.add(String.valueOf(pathfinder.findPath(from, to)));
        }
        return paths;
    }
}
