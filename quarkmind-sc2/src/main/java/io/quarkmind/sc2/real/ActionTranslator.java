package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.unit.Tag;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.intent.AbilityIntent;
import io.quarkmind.sc2.intent.AttackIntent;
import io.quarkmind.sc2.intent.BlinkIntent;
import io.quarkmind.sc2.intent.BuildIntent;
import io.quarkmind.sc2.intent.BuildingBornIntent;
import io.quarkmind.sc2.intent.BuildingDiedIntent;
import io.quarkmind.sc2.intent.Intent;
import io.quarkmind.sc2.intent.MorphIntent;
import io.quarkmind.sc2.intent.MoveIntent;
import io.quarkmind.sc2.intent.MuleCalldownIntent;
import io.quarkmind.sc2.intent.ResearchIntent;
import io.quarkmind.sc2.intent.TrainIntent;
import io.quarkmind.sc2.intent.UnitDiedIntent;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Translates domain Intent objects into ResolvedCommands for dispatch via ActionInterface.
 *
 * Pure static functions — no CDI, no instance state. All methods are static because
 * this class is called directly by SC2BotAgent: ActionTranslator.translate(intents).
 * Mirrors ObservationTranslator in design.
 *
 * mapBuildAbility and mapTrainAbility are package-private so ActionTranslatorTest
 * can call them directly without reflection.
 */
public final class ActionTranslator {

    private static final Logger log = Logger.getLogger(ActionTranslator.class);

    private ActionTranslator() {}

    public static List<ResolvedCommand> translate(List<Intent> intents) {
        List<ResolvedCommand> commands = new ArrayList<>();
        for (Intent intent : intents) {
            try {
                ResolvedCommand cmd = switch (intent) {
                    case BuildIntent        b -> build(b);
                    case TrainIntent        t -> train(t);
                    case AttackIntent       a -> attack(a);
                    case MoveIntent         m -> move(m);
                    case BlinkIntent        b -> blink(b);
                    case MuleCalldownIntent m -> muleCalldown(m);
                    case ResearchIntent    r -> research(r);
                    case MorphIntent        m -> morph(m);
                    case AbilityIntent      a -> null;
                    case UnitDiedIntent     d -> null;
                    case BuildingBornIntent b -> null;
                    case BuildingDiedIntent b -> null;
                };
                if (cmd != null) commands.add(cmd);
            } catch (Exception e) {
                log.warnf("[SC2] Failed to translate intent %s: %s", intent, e.getMessage());
            }
        }
        return commands;
    }

    private static ResolvedCommand build(BuildIntent intent) {
        Abilities ability = mapBuildAbility(intent.buildingType());
        if (ability == null) {
            log.warnf("[SC2] No build ability for BuildingType.%s — intent skipped",
                      intent.buildingType());
            return null;
        }
        return new ResolvedCommand(
            toTag(intent.unitTag()),
            ability,
            Optional.of(toOcraft(intent.location()))
        );
    }

    private static ResolvedCommand train(TrainIntent intent) {
        Abilities ability = mapTrainAbility(intent.unitType());
        if (ability == null) {
            log.warnf("[SC2] No train ability for UnitType.%s — intent skipped",
                      intent.unitType());
            return null;
        }
        return new ResolvedCommand(
            toTag(intent.buildingTag()),
            ability,
            Optional.empty()
        );
    }

    private static ResolvedCommand attack(AttackIntent intent) {
        return new ResolvedCommand(
            toTag(intent.unitTag()),
            Abilities.ATTACK,
            Optional.of(toOcraft(intent.targetLocation()))
        );
    }

    private static ResolvedCommand move(MoveIntent intent) {
        return new ResolvedCommand(
            toTag(intent.unitTag()),
            Abilities.MOVE,
            Optional.of(toOcraft(intent.targetLocation()))
        );
    }

    private static ResolvedCommand blink(BlinkIntent intent) {
        log.warnf("[ACTION] Blink not yet implemented for real SC2 — dropping intent for unit %s", intent.unitTag());
        return null;
    }

    private static ResolvedCommand muleCalldown(MuleCalldownIntent intent) {
        log.warnf("[ACTION] MULE calldown not yet wired to real SC2 OC ability — dropping intent for building %s", intent.buildingTag());
        return null;
    }

    private static ResolvedCommand research(ResearchIntent intent) {
        Abilities ability = mapResearchAbility(intent.upgradeType());
        if (ability == null) {
            log.warnf("[SC2] No research ability for UpgradeType.%s — intent skipped", intent.upgradeType());
            return null;
        }
        return new ResolvedCommand(toTag(intent.buildingTag()), ability, Optional.empty());
    }

    private static ResolvedCommand morph(MorphIntent intent) {
        BuildingType targetType = BuildingType.valueOf(intent.targetName());
        Abilities    ability    = mapBuildAbility(targetType);
        if (ability == null) {
            log.warnf("[SC2] No morph ability for BuildingType.%s — intent skipped", targetType);
            return null;
        }
        return new ResolvedCommand(toTag(intent.unitTag()), ability, Optional.empty());
    }


    private static Tag toTag(String tagStr) {
        return Tag.of(Long.parseLong(tagStr));
    }

    private static com.github.ocraft.s2client.protocol.spatial.Point2d toOcraft(
            io.quarkmind.domain.Point2d p) {
        return com.github.ocraft.s2client.protocol.spatial.Point2d.of(p.x(), p.y());
    }

    static Abilities mapBuildAbility(BuildingType type) {
        return switch (type) {
            // Protoss
            case NEXUS              -> Abilities.BUILD_NEXUS;
            case PYLON              -> Abilities.BUILD_PYLON;
            case GATEWAY            -> Abilities.BUILD_GATEWAY;
            case CYBERNETICS_CORE   -> Abilities.BUILD_CYBERNETICS_CORE;
            case ASSIMILATOR        -> Abilities.BUILD_ASSIMILATOR;
            case ROBOTICS_FACILITY  -> Abilities.BUILD_ROBOTICS_FACILITY;
            case STARGATE           -> Abilities.BUILD_STARGATE;
            case FORGE              -> Abilities.BUILD_FORGE;
            case TWILIGHT_COUNCIL   -> Abilities.BUILD_TWILIGHT_COUNCIL;
            case PHOTON_CANNON      -> Abilities.BUILD_PHOTON_CANNON;
            case SHIELD_BATTERY     -> Abilities.BUILD_SHIELD_BATTERY;
            case DARK_SHRINE        -> Abilities.BUILD_DARK_SHRINE;
            case TEMPLAR_ARCHIVES   -> null;
            case FLEET_BEACON       -> Abilities.BUILD_FLEET_BEACON;
            case ROBOTICS_BAY       -> Abilities.BUILD_ROBOTICS_BAY;
            // Terran
            case COMMAND_CENTER     -> Abilities.BUILD_COMMAND_CENTER;
            case ORBITAL_COMMAND    -> Abilities.MORPH_ORBITAL_COMMAND;
            case PLANETARY_FORTRESS -> Abilities.MORPH_PLANETARY_FORTRESS;
            case SUPPLY_DEPOT       -> Abilities.BUILD_SUPPLY_DEPOT;
            case BARRACKS           -> Abilities.BUILD_BARRACKS;
            case ENGINEERING_BAY    -> Abilities.BUILD_ENGINEERING_BAY;
            case ARMORY             -> Abilities.BUILD_ARMORY;
            case MISSILE_TURRET     -> Abilities.BUILD_MISSILE_TURRET;
            case BUNKER             -> Abilities.BUILD_BUNKER;
            case SENSOR_TOWER       -> Abilities.BUILD_SENSOR_TOWER;
            case GHOST_ACADEMY      -> Abilities.BUILD_GHOST_ACADEMY;
            case FACTORY            -> Abilities.BUILD_FACTORY;
            case STARPORT           -> Abilities.BUILD_STARPORT;
            case FUSION_CORE        -> Abilities.BUILD_FUSION_CORE;
            case REFINERY           -> Abilities.BUILD_REFINERY;
            // Zerg
            case HATCHERY           -> Abilities.BUILD_HATCHERY;
            case LAIR               -> Abilities.MORPH_LAIR;
            case HIVE               -> Abilities.MORPH_HIVE;
            case SPAWNING_POOL      -> Abilities.BUILD_SPAWNING_POOL;
            case EVOLUTION_CHAMBER  -> Abilities.BUILD_EVOLUTION_CHAMBER;
            case ROACH_WARREN       -> Abilities.BUILD_ROACH_WARREN;
            case BANELING_NEST      -> Abilities.BUILD_BANELING_NEST;
            case SPINE_CRAWLER      -> Abilities.BUILD_SPINE_CRAWLER;
            case SPORE_CRAWLER      -> Abilities.BUILD_SPORE_CRAWLER;
            case HYDRALISK_DEN      -> Abilities.BUILD_HYDRALISK_DEN;
            case LURKER_DEN         -> null;
            case INFESTATION_PIT    -> Abilities.BUILD_INFESTATION_PIT;
            case SPIRE              -> Abilities.BUILD_SPIRE;
            case GREATER_SPIRE      -> Abilities.MORPH_GREATER_SPIRE;
            case NYDUS_NETWORK      -> Abilities.BUILD_NYDUS_NETWORK;
            case NYDUS_CANAL        -> null;
            case ULTRALISK_CAVERN   -> Abilities.BUILD_ULTRALISK_CAVERN;
            case EXTRACTOR          -> Abilities.BUILD_EXTRACTOR;
            default                 -> null;
        };
    }

    static Abilities mapTrainAbility(UnitType type) {
        return switch (type) {
            case PROBE        -> Abilities.TRAIN_PROBE;
            case ZEALOT       -> Abilities.TRAIN_ZEALOT;
            case STALKER      -> Abilities.TRAIN_STALKER;
            case IMMORTAL     -> Abilities.TRAIN_IMMORTAL;
            case COLOSSUS     -> Abilities.TRAIN_COLOSSUS;
            case CARRIER      -> Abilities.TRAIN_CARRIER;
            case DARK_TEMPLAR -> Abilities.TRAIN_DARK_TEMPLAR;
            case HIGH_TEMPLAR -> Abilities.TRAIN_HIGH_TEMPLAR;
            case OBSERVER     -> Abilities.TRAIN_OBSERVER;
            case VOID_RAY     -> Abilities.TRAIN_VOIDRAY; // ocraft: no underscore
            // Archon requires two Templar — single-tag TrainIntent cannot express this
            case ARCHON       -> null;
            // Zerg and Terran types exist for scouting recognition, not Protoss training
            case ADEPT       -> Abilities.TRAIN_ADEPT;
            case SENTRY      -> Abilities.TRAIN_SENTRY;
            case PHOENIX     -> Abilities.TRAIN_PHOENIX;
            case ORACLE      -> Abilities.TRAIN_ORACLE;
            case TEMPEST     -> Abilities.TRAIN_TEMPEST;
            case WARP_PRISM  -> Abilities.TRAIN_WARP_PRISM;
            case MARINE      -> Abilities.TRAIN_MARINE;
            case MARAUDER    -> Abilities.TRAIN_MARAUDER;
            case REAPER      -> Abilities.TRAIN_REAPER;
            case GHOST       -> Abilities.TRAIN_GHOST;
            case SCV         -> Abilities.TRAIN_SCV;
            case MEDIVAC     -> Abilities.TRAIN_MEDIVAC;
            case SIEGE_TANK  -> Abilities.TRAIN_SIEGE_TANK;
            case THOR        -> Abilities.TRAIN_THOR;
            case VIKING      -> Abilities.TRAIN_VIKING_FIGHTER;
            case RAVEN       -> Abilities.TRAIN_RAVEN;
            case BANSHEE     -> Abilities.TRAIN_BANSHEE;
            case BATTLECRUISER -> Abilities.TRAIN_BATTLECRUISER;
            case HELLION     -> Abilities.TRAIN_HELLION;
            case CYCLONE     -> Abilities.TRAIN_CYCLONE;
            case LIBERATOR   -> Abilities.TRAIN_LIBERATOR;
            case WIDOW_MINE  -> null;
            case DRONE       -> Abilities.TRAIN_DRONE;
            case QUEEN       -> Abilities.TRAIN_QUEEN;
            case OVERLORD    -> Abilities.TRAIN_OVERLORD;
            case ZERGLING    -> Abilities.TRAIN_ZERGLING;
            case ROACH       -> Abilities.TRAIN_ROACH;
            case HYDRALISK   -> Abilities.TRAIN_HYDRALISK;
            case MUTALISK    -> Abilities.TRAIN_MUTALISK;
            case CORRUPTOR   -> Abilities.TRAIN_CORRUPTOR;
            case INFESTOR    -> Abilities.TRAIN_INFESTOR;
            case SWARM_HOST  -> null;
            case VIPER       -> Abilities.TRAIN_VIPER;
            case ULTRALISK   -> Abilities.TRAIN_ULTRALISK;
            default          -> null;
        };
    }

    /**
     * The research ability of an upgrade, checked against the installed game's stableid.json; none has been ordered in real
     * SC2 yet (#643). Null for Anabolic Synthesis: the game has it as 263, the ocraft library does not have it.
     */
    static Abilities mapResearchAbility(io.quarkmind.domain.UpgradeType type) {
        return switch (type) {
            // Terran
            case STIMPACK                         -> Abilities.RESEARCH_STIMPACK;
            case COMBAT_SHIELD                    -> Abilities.RESEARCH_COMBAT_SHIELD;
            case CONCUSSIVE_SHELLS                -> Abilities.RESEARCH_CONCUSSIVE_SHELLS;
            case BANSHEE_CLOAK                    -> Abilities.RESEARCH_BANSHEE_CLOAKING_FIELD;
            case BANSHEE_SPEED                    -> Abilities.RESEARCH_BANSHEE_HYPER_FLIGHT_ROTORS;
            case BATTLECRUISER_SPECIALIZATIONS    -> Abilities.RESEARCH_BATTLECRUISER_WEAPON_REFIT;
            case SMART_SERVOS                     -> Abilities.RESEARCH_TERRAN_TRANSFORMATION_SERVOS;
            case HI_SEC_AUTO_TRACKING             -> Abilities.RESEARCH_HISEC_AUTOTRACKING;
            case TERRAN_BUILDING_ARMOR            -> Abilities.RESEARCH_TERRAN_STRUCTURE_ARMOR_UPGRADE;
            case HIGH_CAPACITY_BARRELS            -> Abilities.RESEARCH_INFERNAL_PREIGNITER;
            case LIBERATOR_RANGE                  -> Abilities.RESEARCH_LIBERATOR_BALLISTIC_RANGE;
            case MEDIVAC_SPEED_BOOST              -> Abilities.RESEARCH_MEDIVAC_RAPID_REIGNITION_SYSTEM;
            case RAVEN_CORVID_REACTOR             -> Abilities.RESEARCH_RAVEN_CORVID_REACTOR;
            case PERSONAL_CLOAKING                -> Abilities.RESEARCH_PERSONAL_CLOAKING;
            case DRILL_CLAWS                      -> Abilities.RESEARCH_DRILLING_CLAWS;
            case TERRAN_INFANTRY_WEAPONS_1        -> Abilities.RESEARCH_TERRAN_INFANTRY_WEAPONS_LEVEL1;
            case TERRAN_INFANTRY_WEAPONS_2        -> Abilities.RESEARCH_TERRAN_INFANTRY_WEAPONS_LEVEL2;
            case TERRAN_INFANTRY_WEAPONS_3        -> Abilities.RESEARCH_TERRAN_INFANTRY_WEAPONS_LEVEL3;
            case TERRAN_INFANTRY_ARMORS_1         -> Abilities.RESEARCH_TERRAN_INFANTRY_ARMOR_LEVEL1;
            case TERRAN_INFANTRY_ARMORS_2         -> Abilities.RESEARCH_TERRAN_INFANTRY_ARMOR_LEVEL2;
            case TERRAN_INFANTRY_ARMORS_3         -> Abilities.RESEARCH_TERRAN_INFANTRY_ARMOR_LEVEL3;
            case TERRAN_VEHICLE_WEAPONS_1         -> Abilities.RESEARCH_TERRAN_VEHICLE_WEAPONS_LEVEL1;
            case TERRAN_VEHICLE_WEAPONS_2         -> Abilities.RESEARCH_TERRAN_VEHICLE_WEAPONS_LEVEL2;
            case TERRAN_VEHICLE_WEAPONS_3         -> Abilities.RESEARCH_TERRAN_VEHICLE_WEAPONS_LEVEL3;
            case TERRAN_SHIP_WEAPONS_1            -> Abilities.RESEARCH_TERRAN_SHIP_WEAPONS_LEVEL1;
            case TERRAN_SHIP_WEAPONS_2            -> Abilities.RESEARCH_TERRAN_SHIP_WEAPONS_LEVEL2;
            case TERRAN_SHIP_WEAPONS_3            -> Abilities.RESEARCH_TERRAN_SHIP_WEAPONS_LEVEL3;
            case TERRAN_VEHICLE_AND_SHIP_ARMORS_1 -> Abilities.RESEARCH_TERRAN_VEHICLE_AND_SHIP_PLATING_LEVEL1;
            case TERRAN_VEHICLE_AND_SHIP_ARMORS_2 -> Abilities.RESEARCH_TERRAN_VEHICLE_AND_SHIP_PLATING_LEVEL2;
            case TERRAN_VEHICLE_AND_SHIP_ARMORS_3 -> Abilities.RESEARCH_TERRAN_VEHICLE_AND_SHIP_PLATING_LEVEL3;
            case CYCLONE_LOCK_ON_UPGRADE          -> Abilities.RESEARCH_MAGFIELD_LAUNCHERS;   // its old name; id 769 today
            // Zerg
            case ZERGLING_SPEED                   -> Abilities.RESEARCH_ZERGLING_METABOLIC_BOOST;
            case ZERGLING_ATTACK_SPEED            -> Abilities.RESEARCH_ZERGLING_ADRENAL_GLANDS;
            case GLIAL_RECONSTITUTION             -> Abilities.RESEARCH_GLIAL_REGENERATION;
            case TUNNELING_CLAWS                  -> Abilities.RESEARCH_TUNNELING_CLAWS;
            case CENTRIFUGAL_HOOKS                -> Abilities.RESEARCH_CENTRIFUGAL_HOOKS;
            case BURROW                           -> Abilities.RESEARCH_BURROW;
            case OVERLORD_SPEED                   -> Abilities.RESEARCH_PNEUMATIZED_CARAPACE;
            case GROOVED_SPINES                   -> Abilities.RESEARCH_GROOVED_SPINES;
            case MUSCULAR_AUGMENTS                -> Abilities.RESEARCH_MUSCULAR_AUGMENTS;
            case NEURAL_PARASITE                  -> Abilities.RESEARCH_NEURAL_PARASITE;
            case INFESTOR_ENERGY                  -> Abilities.RESEARCH_PATHOGEN_GLANDS;
            case CHITINOUS_PLATING                -> Abilities.RESEARCH_CHITINOUS_PLATING;
            case ZERG_MELEE_WEAPONS_1             -> Abilities.RESEARCH_ZERG_MELEE_WEAPONS_LEVEL1;
            case ZERG_MELEE_WEAPONS_2             -> Abilities.RESEARCH_ZERG_MELEE_WEAPONS_LEVEL2;
            case ZERG_MELEE_WEAPONS_3             -> Abilities.RESEARCH_ZERG_MELEE_WEAPONS_LEVEL3;
            case ZERG_MISSILE_WEAPONS_1           -> Abilities.RESEARCH_ZERG_MISSILE_WEAPONS_LEVEL1;
            case ZERG_MISSILE_WEAPONS_2           -> Abilities.RESEARCH_ZERG_MISSILE_WEAPONS_LEVEL2;
            case ZERG_MISSILE_WEAPONS_3           -> Abilities.RESEARCH_ZERG_MISSILE_WEAPONS_LEVEL3;
            case ZERG_GROUND_ARMORS_1             -> Abilities.RESEARCH_ZERG_GROUND_ARMOR_LEVEL1;
            case ZERG_GROUND_ARMORS_2             -> Abilities.RESEARCH_ZERG_GROUND_ARMOR_LEVEL2;
            case ZERG_GROUND_ARMORS_3             -> Abilities.RESEARCH_ZERG_GROUND_ARMOR_LEVEL3;
            case ZERG_FLYER_WEAPONS_1             -> Abilities.RESEARCH_ZERG_FLYER_ATTACK_LEVEL1;
            case ZERG_FLYER_WEAPONS_2             -> Abilities.RESEARCH_ZERG_FLYER_ATTACK_LEVEL2;
            case ZERG_FLYER_WEAPONS_3             -> Abilities.RESEARCH_ZERG_FLYER_ATTACK_LEVEL3;
            case ZERG_FLYER_ARMORS_1              -> Abilities.RESEARCH_ZERG_FLYER_ARMOR_LEVEL1;
            case ZERG_FLYER_ARMORS_2              -> Abilities.RESEARCH_ZERG_FLYER_ARMOR_LEVEL2;
            case ZERG_FLYER_ARMORS_3              -> Abilities.RESEARCH_ZERG_FLYER_ARMOR_LEVEL3;
            case ANABOLIC_SYNTHESIS               -> null;
            // Protoss
            case WARP_GATE_RESEARCH               -> Abilities.RESEARCH_WARP_GATE;
            case BLINK                            -> Abilities.RESEARCH_BLINK;
            case CHARGE                           -> Abilities.RESEARCH_CHARGE;
            case ADEPT_PIERCING                   -> Abilities.RESEARCH_ADEPT_RESONATING_GLAIVES;
            case PSI_STORM                        -> Abilities.RESEARCH_PSI_STORM;
            case EXTENDED_THERMAL_LANCE           -> Abilities.RESEARCH_EXTENDED_THERMAL_LANCE;
            case DARK_TEMPLAR_BLINK               -> Abilities.RESEARCH_SHADOW_STRIKE;
            case PHOENIX_RANGE                    -> Abilities.RESEARCH_PHOENIX_ANION_PULSE_CRYSTALS;
            case PROTOSS_GROUND_WEAPONS_1         -> Abilities.RESEARCH_PROTOSS_GROUND_WEAPONS_LEVEL1;
            case PROTOSS_GROUND_WEAPONS_2         -> Abilities.RESEARCH_PROTOSS_GROUND_WEAPONS_LEVEL2;
            case PROTOSS_GROUND_WEAPONS_3         -> Abilities.RESEARCH_PROTOSS_GROUND_WEAPONS_LEVEL3;
            case PROTOSS_GROUND_ARMORS_1          -> Abilities.RESEARCH_PROTOSS_GROUND_ARMOR_LEVEL1;
            case PROTOSS_GROUND_ARMORS_2          -> Abilities.RESEARCH_PROTOSS_GROUND_ARMOR_LEVEL2;
            case PROTOSS_GROUND_ARMORS_3          -> Abilities.RESEARCH_PROTOSS_GROUND_ARMOR_LEVEL3;
            case PROTOSS_AIR_WEAPONS_1            -> Abilities.RESEARCH_PROTOSS_AIR_WEAPONS_LEVEL1;
            case PROTOSS_AIR_WEAPONS_2            -> Abilities.RESEARCH_PROTOSS_AIR_WEAPONS_LEVEL2;
            case PROTOSS_AIR_WEAPONS_3            -> Abilities.RESEARCH_PROTOSS_AIR_WEAPONS_LEVEL3;
            case PROTOSS_AIR_ARMORS_1             -> Abilities.RESEARCH_PROTOSS_AIR_ARMOR_LEVEL1;
            case PROTOSS_AIR_ARMORS_2             -> Abilities.RESEARCH_PROTOSS_AIR_ARMOR_LEVEL2;
            case PROTOSS_AIR_ARMORS_3             -> Abilities.RESEARCH_PROTOSS_AIR_ARMOR_LEVEL3;
            case PROTOSS_SHIELDS_1                -> Abilities.RESEARCH_PROTOSS_SHIELDS_LEVEL1;
            case PROTOSS_SHIELDS_2                -> Abilities.RESEARCH_PROTOSS_SHIELDS_LEVEL2;
            case PROTOSS_SHIELDS_3                -> Abilities.RESEARCH_PROTOSS_SHIELDS_LEVEL3;
        };
    }

    private static boolean abilityIdsSet;

    /**
     * SC2 has renumbered some abilities; the library corrects its ids for a build ("Base96883") when asked. Only once per
     * JVM: a second correction would shift the shifted ids again.
     */
    static synchronized void useAbilityIdsOf(String baseBuild) {
        String digits = baseBuild == null ? "" : baseBuild.replaceAll("\\D", "");
        if (abilityIdsSet) {return;}
        if (digits.isEmpty()) {
            log.warnf("[SC2] Unknown build '%s' — ability ids are not corrected, some research orders may fail", baseBuild);
            return;
        }
        Abilities.remapForBuild(Integer.valueOf(digits));
        abilityIdsSet = true;
    }
}
