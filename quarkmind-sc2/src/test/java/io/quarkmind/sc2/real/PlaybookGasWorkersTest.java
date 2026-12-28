package io.quarkmind.sc2.real;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Unit;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SC2 hands out its units in no fixed order. Taking the first three for each gas building sent a worker of the first one to the
 * second in four launches of six, so "6w" recordings held 5 gas workers (#899).
 */
class PlaybookGasWorkersTest {

    private static Unit unit(String tag, UnitType type) {return new Unit(tag, type, new Point2d(0, 0), 20, 20, 20, 20, 0, 0);}

    private static Unit probe(String tag) {return unit(tag, UnitType.PROBE);}

    @Test
    void aSecondGasBuildingGetsThreeOtherWorkers() {
        var sent = new HashSet<String>();
        var first = PlaybookSC2Adapter.gasWorkers(List.of(probe("5"), probe("1"), probe("3"), probe("4"), probe("2"), probe("6")), UnitType.PROBE, sent);
        var second = PlaybookSC2Adapter.gasWorkers(List.of(probe("3"), probe("1"), probe("6"), probe("2"), probe("5"), probe("4")), UnitType.PROBE, sent);

        assertThat(first).containsExactly("1", "2", "3");
        assertThat(second).containsExactly("4", "5", "6");
    }

    @Test
    void theOrderIsThatOfTheTagsAsNumbersAndOnlyWorkersAreTaken() {
        var mine = List.of(probe("10"), unit("1", UnitType.ZEALOT), probe("9"));

        assertThat(PlaybookSC2Adapter.gasWorkers(mine, UnitType.PROBE, new HashSet<>())).containsExactly("9", "10");
        assertThat(PlaybookSC2Adapter.gasWorkers(mine, UnitType.PROBE, new HashSet<>(Set.of("9")))).containsExactly("10");
    }
}
