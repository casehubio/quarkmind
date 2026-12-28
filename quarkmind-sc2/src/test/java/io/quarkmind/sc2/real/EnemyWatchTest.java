package io.quarkmind.sc2.real;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EnemyWatchTest {

    private static EnemyWatch townHall(String type) {
        var watch = new EnemyWatch();
        for (int loop = 22; loop < 300; loop++) {watch.see(loop, 1, type);}
        return watch;
    }

    @Test
    void oneTownHallAloneIsNoLiveEnemy() {
        for (String type : Set.of("PROTOSS_NEXUS", "TERRAN_COMMAND_CENTER", "ZERG_HATCHERY")) {
            assertThat(townHall(type).alive()).isNull();
        }
    }

    @Test
    void aUnitIsStillSeenOnTheLoopAfterItsKill() {
        var watch = townHall("TERRAN_COMMAND_CENTER");
        watch.see(290, 2, "TERRAN_SCV");
        watch.see(291, 2, "TERRAN_SCV");
        assertThat(watch.alive()).isNull();
        assertThat(watch.killed()).isEqualTo(List.of(List.of("TERRAN_SCV", 290, 291)));
        assertThat(watch.types()).containsExactly("TERRAN_COMMAND_CENTER", "TERRAN_SCV");
    }

    @Test
    void aUnitSeenOnAThirdLoopIsALiveEnemy() {
        var watch = townHall("TERRAN_COMMAND_CENTER");
        for (int loop = 290; loop < 293; loop++) {watch.see(loop, 2, "TERRAN_SCV");}
        assertThat(watch.alive()).contains("TERRAN_SCV", "290", "292");
    }

    @Test
    void aUnitThatChangesItsTypeIsStillTheSameUnit() {
        var watch = townHall("ZERG_HATCHERY");
        watch.see(245, 2, "ZERG_LARVA");
        watch.see(246, 2, "ZERG_EGG");
        watch.see(247, 2, "ZERG_EGG");
        assertThat(watch.alive()).contains("ZERG_EGG");
    }

    @Test
    void aSecondTownHallIsALiveEnemy() {
        var watch = townHall("PROTOSS_NEXUS");
        for (int loop = 30; loop < 33; loop++) {watch.see(loop, 2, "PROTOSS_NEXUS");}
        assertThat(watch.alive()).isNotNull();
    }

    @Test
    void nothingSeenIsNoProof() {
        assertThat(new EnemyWatch().alive()).contains("no enemy town hall");
    }
}
