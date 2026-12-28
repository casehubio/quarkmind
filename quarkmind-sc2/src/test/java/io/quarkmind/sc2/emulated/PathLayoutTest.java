package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The path finder on bases that are not as SC2 made them on TorchesAIE: a patch mined out, resources and ground that become known
 * late, a base made up here. No recording shows such walks. Held here: it uses what stands there now, and every worker arrives.
 */
class PathLayoutTest {

    /** From here the line to P4 passes P7, and the worker steers for the point beside P7's corner (LoneWalkTest). */
    private static final int   X      = 525715, Y = 660958, P4 = 4, P7 = 7;
    private static final int[] BESIDE = {531574, 672650}, CENTRE = {532480, 673792};

    @Test
    void aPatchMinedOutIsNoLongerInTheWay() {
        assertArrayEquals(BESIDE, aim(simulation(1500), P4));
        assertArrayEquals(CENTRE, aim(simulation(0), P4));
    }

    /** The patch is mined out while the workers walk: the next walk counts without it. */
    @Test
    void aPatchMinedOutDuringTheGameIsGoneFromTheNextWalkOn() {
        WorkerSimulation sim = simulation(5);
        assertArrayEquals(BESIDE, aim(sim, P4));
        sim.placeAtDeposit("w", P7, X, Y);
        MineralPatch p7 = sim.worker("w").assignedPatch;
        for (int t = 0; !p7.isDepleted() && t < 20; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        assertTrue(p7.isDepleted());
        assertArrayEquals(CENTRE, aim(sim, P4));
    }

    /** Geysers and ground may be handed over after the town hall: the layout is made anew. */
    @Test
    void groundAndGeysersCountWheneverTheyBecomeKnown() {
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(false), TorchesAIE.patches(false));
        sim.onInitialWorkers(List.of("w"), TorchesAIE.nexus(false), "nexus");
        aim(sim, P4);
        sim.setGeysers(TorchesAIE.geysers(false));
        sim.setTerrainGrid(TorchesAIE.terrain());
        assertArrayEquals(BESIDE, aim(sim, P4));
    }

    /** The bases made up where the map gives no patches, wherever the town hall stands. Every way ends, from all sides. */
    @Test
    void everyWorkerArrivesOnAMadeUpBase() {
        Random rng = new Random(916);
        for (Point2d hall : List.of(new Point2d(40.5f, 40.5f), new Point2d(8f, 8f), new Point2d(100.3f, 57.7f))) {
            List<BaseLayout.Footprint> made = new ArrayList<>();
            for (Point2d p : MineralPatch.patchPositions(hall)) {made.add(BaseLayout.Footprint.patch(SC2Fixed.fromFloat(p.x()), SC2Fixed.fromFloat(p.y())));}
            made.add(BaseLayout.Footprint.townHall(SC2Fixed.fromFloat(hall.x()), SC2Fixed.fromFloat(hall.y())));
            BaseLayout layout = BaseLayout.of(made, null);
            for (int i = 0; i < 400; i++) {
                Point2d              from  = outside(made, hall, rng);
                BaseLayout.Footprint to    = layout.footprints().get(rng.nextInt(made.size()));
                SimulatedWorker      w     = new SimulatedWorker("w", from, 0);
                w.setTarget(new Point2d(SC2Fixed.toFloat(to.x()), SC2Fixed.toFloat(to.y())));
                if (to.kind() == BaseLayout.Kind.PATCH) {w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);}
                else {w.setOutline(WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP, WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP);}
                w.setPath(layout.to(to));
                boolean arrived = false;
                for (int loop = 0; loop < 400 && !arrived; loop++) {arrived = w.moveOneLoop();}
                assertTrue(arrived, "never arrives: " + from + " to " + to.kind() + " " + w.targetPosition);
            }
        }
    }

    /** A place around the town hall where a worker can stand: not on a footprint. */
    private static Point2d outside(List<BaseLayout.Footprint> made, Point2d hall, Random rng) {
        while (true) {
            double angle = rng.nextDouble() * 2 * Math.PI, far = 3.5 + rng.nextDouble() * 6;
            float  x     = hall.x() + (float) (far * Math.cos(angle)), y = hall.y() + (float) (far * Math.sin(angle));
            int    xFp   = SC2Fixed.fromFloat(x), yFp = SC2Fixed.fromFloat(y);
            if (made.stream().filter(f -> f.kind() == BaseLayout.Kind.PATCH)   // the town hall ends nearer than 3.5 tiles
                    .noneMatch(f -> Math.abs(xFp - f.x()) < WorkerSimulation.PATCH_HW_FP && Math.abs(yFp - f.y()) < WorkerSimulation.PATCH_HH_FP)) {return new Point2d(x, y);}
        }
    }

    /** Asking twice gives the same path finder: the mesh is built once for each target. */
    @Test
    void theMeshIsBuiltOnce() {
        assertSame(TorchesAIE.home(false), TorchesAIE.home(false));
    }

    private static int[] aim(WorkerSimulation sim, int patch) {
        sim.placeAtDeposit("w", patch, X, Y);
        return sim.worker("w").computeAim(X, Y);
    }

    /** The top base, with so many minerals left in P7. */
    private static WorkerSimulation simulation(int leftInP7) {
        List<Resource> patches = new ArrayList<>(TorchesAIE.patches(false));
        Resource       p7      = patches.get(P7);
        patches.set(P7, new Resource(p7.tag(), p7.position(), leftInP7, false));
        WorkerSimulation sim = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(false));
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(false), patches);
        sim.onInitialWorkers(List.of("w"), TorchesAIE.nexus(false), "nexus");
        return sim;
    }
}
