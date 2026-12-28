package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.sc2.replay.MapTerrainCache;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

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

    /**
     * The mesh for army units and transfers, where the fault was: built anew it has the same triangles in the same order. The order
     * decides in which triangle a path begins when the point lies on an edge between two.
     */
    @Test
    void aMeshBuiltTwiceHasTheSameTrianglesInTheSameOrder() {
        TerrainGrid  grid  = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid").orElseThrow();
        List<String> first = triangles(grid);
        assertThat(first).as("triangles").hasSizeGreaterThan(100);
        for (int again = 0; again < 3; again++) {assertThat(triangles(grid)).isEqualTo(first);}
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

    private static List<String> triangles(TerrainGrid grid) {
        return NavMeshBuilder.build(grid).triangles().stream().map(t -> t.a() + " " + t.b() + " " + t.c()).toList();
    }
}
