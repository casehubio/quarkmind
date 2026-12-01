package io.quarkmind.sc2.playbook;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;

import java.util.List;

/**
 * Per-tick snapshot of army unit positions, recorded from SC2 or EmulatedGame.
 * Parallel to {@link WorkerCadenceSnapshot} but for non-worker units.
 */
public record ArmyPositionSnapshot(int tick, List<ArmyUnitSnapshot> units) {

    public record ArmyUnitSnapshot(String tag, UnitType type, float x, float y) {
        public Point2d position() { return new Point2d(x, y); }
    }
}
