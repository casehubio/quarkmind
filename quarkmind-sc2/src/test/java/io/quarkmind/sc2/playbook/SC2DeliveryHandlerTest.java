package io.quarkmind.sc2.playbook;

import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.emulated.EmulatedGame;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SC2DeliveryHandlerTest {

    private EmulatedGame game;
    private SC2DeliveryHandler handler;

    @BeforeEach
    void setUp() {
        game = new EmulatedGame();
        game.reset();
        handler = new SC2DeliveryHandler(game);
    }

    @Test
    void trainAction_producesTrainIntent() {
        var data = Map.<String, Object>of("action", "train", "train", "PROBE");
        var outcome = handler.execute("train-0", data, null);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.result()).containsEntry("unit", "PROBE");

        int trainTicks = SC2Data.trainTimeInTicks(UnitType.PROBE) + 1;
        for (int i = 0; i < trainTicks; i++) game.tick();

        long probes = game.snapshot().myUnits().stream()
            .filter(u -> u.type() == UnitType.PROBE).count();
        assertThat(probes).isGreaterThan(12);
    }

    @Test
    void buildAction_producesStepOutcome() {
        for (int i = 0; i < 30; i++) game.tick();
        var data = Map.<String, Object>of("action", "build", "build", "PYLON");
        var outcome = handler.execute("build-0", data, null);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.result()).containsEntry("building", "PYLON");
    }

    @Test
    void assertAction_passesWhenConditionMet() {
        var expect = Map.<String, Object>of("units",
            Map.of("PROBE", Map.of("min", 12)));
        var data = Map.<String, Object>of("action", "assert", "expect", expect);
        var outcome = handler.execute("assert-0", data, null);
        assertThat(outcome.success()).isTrue();
    }

    @Test
    void assertAction_throwsWhenConditionFails() {
        var expect = Map.<String, Object>of("units",
            Map.of("PROBE", Map.of("min", 100)));
        var data = Map.<String, Object>of("action", "assert", "expect", expect);
        assertThatThrownBy(() -> handler.execute("assert-0", data, null))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("expected >=100");
    }

    @Test
    void assertAction_buildingsMin_throwsWhenConditionFails() {
        var expect = Map.<String, Object>of("buildings",
                                            Map.of("GATEWAY", Map.of("min", 1)));
        var data = Map.<String, Object>of("action", "assert", "expect", expect);
        assertThatThrownBy(() -> handler.execute("assert-bld-0", data, null))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("GATEWAY");
    }

    @Test
    void assertAction_buildingsMin_passesWhenConditionMet() {
        var expect = Map.<String, Object>of("buildings",
                                            Map.of("NEXUS", Map.of("min", 1)));
        var data    = Map.<String, Object>of("action", "assert", "expect", expect);
        var outcome = handler.execute("assert-bld-1", data, null);
        assertThat(outcome.success()).isTrue();
    }

    @Test
    void assertAction_upgrades_throwsWhenUpgradeMissing() {
        var expect = Map.<String, Object>of("upgrades",
                                            Map.of("WarpGateResearch", true));
        var data = Map.<String, Object>of("action", "assert", "expect", expect);
        assertThatThrownBy(() -> handler.execute("assert-upg-0", data, null))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("WarpGateResearch");
    }


    @Test
    void unknownAction_fails() {
        var data = Map.<String, Object>of("action", "dance");
        var outcome = handler.execute("dance-0", data, null);
        assertThat(outcome.success()).isFalse();
    }

    @Test
    void abilityAction_chronoBoost_succeeds() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        var outcome = handler.execute("chrono-1",
                                      Map.of("action", "ability", "ability", "CHRONO_BOOST", "target", "NEXUS"), null);
        assertThat(outcome.success()).isTrue();
    }

    @Test
    void abilityAction_chronoBoost_multipleSucceeds() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        handler.execute("chrono-1",
                        Map.of("action", "ability", "ability", "CHRONO_BOOST", "target", "NEXUS"), null);
        var outcome = handler.execute("chrono-2",
                                      Map.of("action", "ability", "ability", "CHRONO_BOOST", "target", "NEXUS"), null);
        assertThat(outcome.success()).isTrue();
    }

    @Test
    void abilityAction_unknownAbility_fails() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        var outcome = handler.execute("unknown-1",
                                      Map.of("action", "ability", "ability", "UNKNOWN", "target", "NEXUS"), null);
        assertThat(outcome.success()).isFalse();
    }

    @Test
    void calldownAction_mule_failsWithoutOC() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.TERRAN));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        var outcome = handler.execute("mule-1",
                                      Map.of("action", "calldown", "calldown", "MULE"), null);
        assertThat(outcome.success()).isFalse();
    }


    @Test
    void morphAction_failsWhenInsufficientMinerals() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.TERRAN));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        // Terran starts with 50 minerals, OC costs 150 — should fail
        var data = Map.<String, Object>of("action", "morph",
                                          "morph", "OrbitalCommand", "source", "COMMAND_CENTER");
        var outcome = handler.execute("morph-0", data, null);
        assertThat(outcome.success()).isFalse();
    }

    @Test
    void morphAction_succeedsWithSufficientResources() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.TERRAN));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        // Accumulate minerals: 12 SCVs mining — need 150 for OC
        for (int i = 0; i < 40; i++) game.tick();
        var data = Map.<String, Object>of("action", "morph",
                                          "morph", "OrbitalCommand", "source", "COMMAND_CENTER");
        var outcome = handler.execute("morph-0", data, null);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.result()).containsEntry("morph", "OrbitalCommand");
    }

    @Test
    void morphTheGameRefusesFails() {
        // Protoss with enough minerals, but no Command Center: only the game can refuse this
        for (int i = 0; i < 40; i++) game.tick();
        var outcome = handler.execute("morph-0",
                                      Map.of("action", "morph", "morph", "OrbitalCommand", "source", "COMMAND_CENTER"), null);
        assertThat(outcome.success()).isFalse();
        assertThat(outcome.toString()).contains("rejected by the game");
    }

@Test
    void morphAction_buildingMorph_noSourceBuilding_fails() {
        rich();
        var outcome = handler.execute("morph-0", Map.of("action", "morph", "morph", "Lair", "source", "HATCHERY"), null);   // Protoss has no Hatchery
        assertThat(outcome.success()).isFalse();
        assertThat(outcome.toString()).contains("rejected by the game");
    }

@Test
    void morphAction_unitMorph_noSourceUnit_fails() {
        rich();
        var outcome = handler.execute("morph-0", Map.of("action", "morph", "morph", "Baneling", "source", "ZERGLING"), null);   // nor a Zergling
        assertThat(outcome.success()).isFalse();
        assertThat(outcome.toString()).contains("rejected by the game");
    }

@Test
    void morphAction_buildingMorph_succeeds() {
        game.setPlayerRaceModel(io.quarkmind.sc2.emulated.RaceModelFactory.forRace(io.quarkmind.domain.Race.ZERG));
        game.reset();
        handler = new SC2DeliveryHandler(game);
        rich();
        var outcome = handler.execute("morph-0", Map.of("action", "morph", "morph", "Lair", "source", "HATCHERY"), null);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.result()).containsEntry("morph", "Lair");
    }

/** Enough of everything, so that only a missing source can be the reason for a refusal. */
    private void rich() {
        game.setMineralsForHarness(1000);
        game.setVespeneForHarness(1000);
    }
}
