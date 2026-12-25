package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.spatial.Point2d;
import com.github.ocraft.s2client.protocol.unit.Tag;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.intent.AttackIntent;
import io.quarkmind.sc2.intent.BuildIntent;
import io.quarkmind.sc2.intent.MoveIntent;
import io.quarkmind.sc2.intent.ResearchIntent;
import io.quarkmind.sc2.intent.TrainIntent;
import io.quarkmind.domain.UpgradeType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ActionTranslatorTest {

    // ─── Group 1: Ability maps ────────────────────────────────────────────────

    @Test
    void allProtossBuildAbilitiesMapCorrectly() {
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.NEXUS))
            .isEqualTo(Abilities.BUILD_NEXUS);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.PYLON))
            .isEqualTo(Abilities.BUILD_PYLON);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.GATEWAY))
            .isEqualTo(Abilities.BUILD_GATEWAY);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.CYBERNETICS_CORE))
            .isEqualTo(Abilities.BUILD_CYBERNETICS_CORE);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.ASSIMILATOR))
            .isEqualTo(Abilities.BUILD_ASSIMILATOR);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.ROBOTICS_FACILITY))
            .isEqualTo(Abilities.BUILD_ROBOTICS_FACILITY);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.STARGATE))
            .isEqualTo(Abilities.BUILD_STARGATE);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.FORGE))
            .isEqualTo(Abilities.BUILD_FORGE);
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.TWILIGHT_COUNCIL))
            .isEqualTo(Abilities.BUILD_TWILIGHT_COUNCIL);
    }

    @Test
    void unknownBuildingTypeHasNullBuildAbility() {
        assertThat(ActionTranslator.mapBuildAbility(BuildingType.UNKNOWN)).isNull();
    }

    @Test
    void allProtossTrainAbilitiesMapCorrectly() {
        assertThat(ActionTranslator.mapTrainAbility(UnitType.PROBE))
            .isEqualTo(Abilities.TRAIN_PROBE);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.ZEALOT))
            .isEqualTo(Abilities.TRAIN_ZEALOT);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.STALKER))
            .isEqualTo(Abilities.TRAIN_STALKER);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.IMMORTAL))
            .isEqualTo(Abilities.TRAIN_IMMORTAL);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.COLOSSUS))
            .isEqualTo(Abilities.TRAIN_COLOSSUS);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.CARRIER))
            .isEqualTo(Abilities.TRAIN_CARRIER);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.DARK_TEMPLAR))
            .isEqualTo(Abilities.TRAIN_DARK_TEMPLAR);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.HIGH_TEMPLAR))
            .isEqualTo(Abilities.TRAIN_HIGH_TEMPLAR);
        assertThat(ActionTranslator.mapTrainAbility(UnitType.OBSERVER))
            .isEqualTo(Abilities.TRAIN_OBSERVER);
        // Note: ocraft spells this TRAIN_VOIDRAY (no underscore), not TRAIN_VOID_RAY
        assertThat(ActionTranslator.mapTrainAbility(UnitType.VOID_RAY))
            .isEqualTo(Abilities.TRAIN_VOIDRAY);
    }

    @Test
    void archonTrainAbilityIsNullBecauseItRequiresTwoTemplar() {
        // ARCHON is formed by merging two High or Dark Templar — the single-tag
        // TrainIntent model cannot express a two-unit merge. Log warn and skip.
        assertThat(ActionTranslator.mapTrainAbility(UnitType.ARCHON)).isNull();
    }

    @Test
    void unknownUnitTypeHasNullTrainAbility() {
        assertThat(ActionTranslator.mapTrainAbility(UnitType.UNKNOWN)).isNull();
    }

    // ─── Group 2: Intent dispatch ─────────────────────────────────────────────

    @Test
    void buildIntentProducesPositionTargetedCommandWithCorrectTagAbilityAndLocation() {
        var intent = BuildIntent.of("456", BuildingType.GATEWAY,
                                    new io.quarkmind.domain.Point2d(30f, 40f));

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).hasSize(1);
        var cmd = commands.get(0);
        assertThat(cmd.tag()).isEqualTo(Tag.of(456L));
        assertThat(cmd.ability()).isEqualTo(Abilities.BUILD_GATEWAY);
        assertThat(cmd.target()).contains(Point2d.of(30f, 40f));
    }

    @Test
    void trainIntentProducesCommandWithCorrectTagAndAbilityAndNoPosition() {
        var intent = new TrainIntent("789", UnitType.PROBE);

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).hasSize(1);
        var cmd = commands.get(0);
        assertThat(cmd.tag()).isEqualTo(Tag.of(789L));
        assertThat(cmd.ability()).isEqualTo(Abilities.TRAIN_PROBE);
        assertThat(cmd.target()).isEmpty();
    }

    @Test
    void attackIntentProducesAttackCommandAtTargetLocation() {
        var intent = new AttackIntent("111", new io.quarkmind.domain.Point2d(50f, 60f));

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).hasSize(1);
        var cmd = commands.get(0);
        assertThat(cmd.tag()).isEqualTo(Tag.of(111L));
        assertThat(cmd.ability()).isEqualTo(Abilities.ATTACK);
        assertThat(cmd.target()).contains(Point2d.of(50f, 60f));
    }

    @Test
    void moveIntentProducesMoveCommandAtTargetLocation() {
        var intent = new MoveIntent("222", new io.quarkmind.domain.Point2d(10f, 20f));

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).hasSize(1);
        var cmd = commands.get(0);
        assertThat(cmd.tag()).isEqualTo(Tag.of(222L));
        assertThat(cmd.ability()).isEqualTo(Abilities.MOVE);
        assertThat(cmd.target()).contains(Point2d.of(10f, 20f));
    }

    // ─── Group 3: Error and edge cases ───────────────────────────────────────

    @Test
    void archonTrainIntentProducesNoCommandAndDoesNotThrow() {
        // ARCHON merge is not expressible as a single-tag TrainIntent.
        // The translator logs a warning and returns an empty list — no crash.
        var intent = new TrainIntent("333", UnitType.ARCHON);

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).isEmpty();
    }

    @Test
    void unknownBuildingTypeProducesNoCommand() {
        var intent = BuildIntent.of("444", BuildingType.UNKNOWN,
                                    new io.quarkmind.domain.Point2d(0f, 0f));

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).isEmpty();
    }

    @Test
    void malformedTagProducesNoCommandAndDoesNotThrow() {
        // Tags must be numeric (Long). A non-numeric tag is logged and skipped —
        // one bad intent must not abort the rest of the frame's dispatch.
        var intent = BuildIntent.of("not-a-number", BuildingType.PYLON,
                                     new io.quarkmind.domain.Point2d(0f, 0f));

        var commands = ActionTranslator.translate(List.of(intent));

        assertThat(commands).isEmpty();
    }

    @Test
    void validAndInvalidIntentsMixed_onlyValidOnesProduceCommands() {
        var valid   = BuildIntent.of("100", BuildingType.PYLON,
                                     new io.quarkmind.domain.Point2d(15f, 25f));
        var archon  = new TrainIntent("200", UnitType.ARCHON);         // null ability
        var badTag  = new MoveIntent("oops", new io.quarkmind.domain.Point2d(0f, 0f)); // bad tag

        var commands = ActionTranslator.translate(List.of(valid, archon, badTag));

        assertThat(commands).hasSize(1);
        assertThat(commands.get(0).ability()).isEqualTo(Abilities.BUILD_PYLON);
        assertThat(commands.get(0).tag()).isEqualTo(Tag.of(100L));
    }

    @Test
    void emptyIntentListProducesEmptyCommandList() {
        assertThat(ActionTranslator.translate(List.of())).isEmpty();
    }

// ─── Research (#643) ──────────────────────────────────────────────────────

    /** The library has no ability for it. It is logged and skipped. */
    private static final java.util.Set<UpgradeType> WITHOUT_ABILITY = java.util.EnumSet.of(UpgradeType.ANABOLIC_SYNTHESIS);

    /** Numbers from the stableid.json of the installed game, Base96883. */
    @Test
    void renumberedAbilitiesHaveTheIdsOfTheGame_alsoWhenAskedTwice() {
        ActionTranslator.useAbilityIdsOf("Base96883");
        ActionTranslator.useAbilityIdsOf("Base96883");

        assertThat(ActionTranslator.mapResearchAbility(UpgradeType.SMART_SERVOS).getAbilityId()).isEqualTo(766);
        assertThat(ActionTranslator.mapResearchAbility(UpgradeType.CYCLONE_LOCK_ON_UPGRADE).getAbilityId()).isEqualTo(769);
        assertThat(ActionTranslator.mapResearchAbility(UpgradeType.HIGH_CAPACITY_BARRELS).getAbilityId()).isEqualTo(761);
        assertThat(ActionTranslator.mapResearchAbility(UpgradeType.DRILL_CLAWS).getAbilityId()).isEqualTo(764);
    }

    @Test
    void everyOtherUpgradeHasAResearchAbilityOfItsOwn() {
        var seen = new java.util.HashMap<Abilities, UpgradeType>();
        for (UpgradeType type : UpgradeType.values()) {
            Abilities ability = ActionTranslator.mapResearchAbility(type);
            if (WITHOUT_ABILITY.contains(type)) {
                assertThat(ability).as(type.name()).isNull();
                continue;
            }
            assertThat(ability).as(type.name()).isNotNull();
            assertThat(ability.name()).startsWith("RESEARCH_");
            assertThat(seen.put(ability, type)).as("%s is used twice", ability).isNull();
        }
    }

    @Test
    void theLevelOfAnUpgradeIsTheLevelOfItsAbility() {
        for (UpgradeType type : UpgradeType.values()) {
            if (type.name().matches(".*_[123]")) {
                char level = type.name().charAt(type.name().length() - 1);
                assertThat(ActionTranslator.mapResearchAbility(type).name()).as(type.name()).endsWith("LEVEL" + level);
            }
        }
    }

    @Test
    void infernalPreigniterIsTheHellionUpgrade() {
        assertThat(ActionTranslator.mapResearchAbility(UpgradeType.HIGH_CAPACITY_BARRELS))
                .isEqualTo(Abilities.RESEARCH_INFERNAL_PREIGNITER);
    }

    @Test
    void researchIntentOrdersTheBuildingWithoutATarget() {
        var commands = ActionTranslator.translate(List.of(new ResearchIntent("321", UpgradeType.WARP_GATE_RESEARCH)));

        assertThat(commands).hasSize(1);
        assertThat(commands.get(0).tag()).isEqualTo(Tag.of(321L));
        assertThat(commands.get(0).ability()).isEqualTo(Abilities.RESEARCH_WARP_GATE);
        assertThat(commands.get(0).target()).isEmpty();
        assertThat(commands.get(0).targetUnitTag()).isEmpty();
    }

    @Test
    void researchWithoutAnAbilityProducesNoCommand() {
        assertThat(ActionTranslator.translate(List.of(new ResearchIntent("321", UpgradeType.ANABOLIC_SYNTHESIS)))).isEmpty();
    }
}
