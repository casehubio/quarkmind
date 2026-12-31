package io.quarkmind.sc2.playbook;

import io.casehub.pages.playbook.DeliveryContext;
import io.casehub.pages.playbook.DeliveryHandler;
import io.casehub.pages.playbook.StepOutcome;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.GameState;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;
import io.quarkmind.domain.UpgradeType;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.domain.Unit;
import io.quarkmind.sc2.intent.AbilityIntent;
import io.quarkmind.sc2.intent.BuildIntent;
import io.quarkmind.sc2.intent.MoveIntent;
import io.quarkmind.sc2.intent.MorphIntent;
import io.quarkmind.sc2.intent.ResearchIntent;
import io.quarkmind.sc2.intent.TrainIntent;

import java.util.List;

import java.util.ArrayList;
import java.util.Map;

public class SC2DeliveryHandler implements DeliveryHandler {
    private static final org.jboss.logging.Logger log = org.jboss.logging.Logger.getLogger(SC2DeliveryHandler.class);


    private static final Map<String, BuildingType> MORPH_BUILDING_TARGETS = Map.of(
            "Lair", BuildingType.LAIR,
            "Hive", BuildingType.HIVE,
            "GreaterSpire", BuildingType.GREATER_SPIRE,
            "OrbitalCommand", BuildingType.ORBITAL_COMMAND,
            "PlanetaryFortress", BuildingType.PLANETARY_FORTRESS
                                                                                  );

    private static final Map<String, UnitType> MORPH_UNIT_TARGETS = Map.ofEntries(
            Map.entry("Baneling", UnitType.BANELING),
            Map.entry("Ravager", UnitType.RAVAGER),
            Map.entry("BroodLord", UnitType.BROOD_LORD),
            Map.entry("Lurker", UnitType.LURKER),
            Map.entry("Overseer", UnitType.OVERSEER),
            Map.entry("Archon", UnitType.ARCHON),
            Map.entry("Hellbat", UnitType.HELLBAT)
                                                                                 );
    private final EmulatedGame game;

    public SC2DeliveryHandler(EmulatedGame game) {
        this.game = game;
    }

    @Override
    public String name() { return "sc2"; }

    @Override
    public StepOutcome execute(String stepName, Map<String, Object> data, DeliveryContext ctx) {
        String action = (String) data.get("action");
        return switch (action) {
            case "train" -> doTrain(stepName, data);
            case "build" -> doBuild(stepName, data);
            case "research" -> doResearch(stepName, data);
            case "morph" -> doMorph(stepName, data);
            case "ability" -> doAbility(stepName, data);
            case "calldown" -> doCalldown(stepName, data);
            case "kill" -> doKill(stepName, data);
            case "spawn" -> doSpawn(stepName, data);
            case "move" -> doMove(stepName, data);
            case "assert" -> doAssert(stepName, data);
            default -> StepOutcome.fail(stepName, "Unknown SC2 action: " + action);
        };
    }

    private StepOutcome doTrain(String stepName, Map<String, Object> data) {
        UnitType unit = UnitType.valueOf((String) data.get("train"));
        int cost = SC2Data.mineralCost(unit);
        if ((int) game.snapshot().minerals() < cost) {
            return StepOutcome.fail(stepName, "insufficient minerals for " + unit);
        }
        if (game.snapshot().supplyUsed() + SC2Data.supplyCost(unit) > game.snapshot().supply()) {
            return StepOutcome.fail(stepName, "supply blocked for " + unit);
        }
        String tag = "pb-" + unit.name().toLowerCase();
        game.applyIntent(new TrainIntent(tag, unit));
        return StepOutcome.ok(stepName, Map.of("unit", unit.name()));
    }

    private StepOutcome doBuild(String stepName, Map<String, Object> data) {
        BuildingType bt = BuildingType.valueOf((String) data.get("build"));
        int mineralsBefore = (int) game.snapshot().minerals();
        int cost = SC2Data.mineralCost(bt);
        if (mineralsBefore < cost) {
            return StepOutcome.fail(stepName, "insufficient minerals for " + bt);
        }
        game.applyIntent(BuildIntent.of("pb-playbook", bt, new Point2d(30, 30)));
        return StepOutcome.ok(stepName, Map.of("building", bt.name()));
    }

    /**
     * Refused is what can never start: an upgrade that is done, or one of another race. What only lacks minerals, gas or its building waits in the
     * game and starts when it can (#482); the outcome then says {@code started=false}.
     */
    private StepOutcome doResearch(String stepName, Map<String, Object> data) {
        UpgradeType  ut       = UpgradeType.valueOf((String) data.get("research"));
        BuildingType building = SC2Data.researchedAt(ut);
        GameState    before   = game.snapshot();
        if (before.playerUpgrades().contains(ut.pythonName())) {
            return StepOutcome.fail(stepName, "already researched: " + ut);
        }
        if (building.race() != game.playerRaceModel().workerType().race()) {
            return StepOutcome.fail(stepName, "research of another race: " + ut + " needs " + building);
        }
        game.applyIntent(new ResearchIntent("pb-playbook", ut));
        GameState after   = game.snapshot();
        boolean   started = before.minerals() != after.minerals() || before.vespene() != after.vespene();   // it is paid for when it starts
        if (!started) {
            log.infof("[PLAYBOOK] %s: %s waits for minerals, gas or a free %s", stepName, ut, building);
        }
        return StepOutcome.ok(stepName, Map.of("upgrade", ut.name(), "started", started));
    }

    private StepOutcome doMorph(String stepName, Map<String, Object> data) {
        String       target = (String) data.get("morph");
        String       source = (String) data.get("source");
        BuildingType bt     = MORPH_BUILDING_TARGETS.get(target);
        if (bt == null) {
            try {
                bt = BuildingType.valueOf(target);
                log.warnf("[PLAYBOOK] Morph target '%s' not in map — resolved via valueOf()", target);
            } catch (IllegalArgumentException ignored) {}
        }
        if (bt != null) {
            int mCost = SC2Data.mineralCost(bt);
            int gCost = SC2Data.gasCost(bt);
            if ((int) game.snapshot().minerals() < mCost) {
                return StepOutcome.fail(stepName, "insufficient minerals for morph " + target);
            }
            if (game.snapshot().vespene() < gCost) {
                return StepOutcome.fail(stepName, "insufficient gas for morph " + target);
            }
        } else {
            UnitType ut = MORPH_UNIT_TARGETS.get(target);
            if (ut != null) {
                int mCost = SC2Data.mineralCost(ut);
                int gCost = SC2Data.gasCost(ut);
                if ((int) game.snapshot().minerals() < mCost) {
                    return StepOutcome.fail(stepName, "insufficient minerals for morph " + target);
                }
                if (game.snapshot().vespene() < gCost) {
                    return StepOutcome.fail(stepName, "insufficient gas for morph " + target);
                }
            }
        }
        GameState before = game.snapshot();
        game.applyIntent(MorphIntent.of("pb-" + source.toLowerCase(), source, target));
        GameState after = game.snapshot();
        if (before.myBuildings().equals(after.myBuildings()) && before.myUnits().equals(after.myUnits())) {
            return StepOutcome.fail(stepName, "morph rejected by the game: " + source + " to " + target);
        }
        return StepOutcome.ok(stepName, Map.of("morph", target));
    }


    private StepOutcome doAbility(String stepName, Map<String, Object> data) {
        String        ability    = (String) data.get("ability");
        String        targetType = (String) data.get("target");
        String        targetTag  = (targetType != null) ? "pb-" + targetType.toLowerCase() : null;
        String        casterTag  = (targetTag != null) ? targetTag : "pb-ability";
        AbilityIntent intent     = new AbilityIntent(casterTag, ability, targetTag);
        boolean       accepted   = game.applyAbility(intent);
        if (!accepted) {
            return StepOutcome.fail(stepName, "ability rejected: " + ability);
        }
        return StepOutcome.ok(stepName, Map.of("ability", ability));
    }

    private StepOutcome doCalldown(String stepName, Map<String, Object> data) {
        String        calldownType = (String) data.get("calldown");
        AbilityIntent intent       = new AbilityIntent("pb-orbital_command", "MULE_CALLDOWN", null);
        boolean       accepted     = game.applyAbility(intent);
        if (!accepted) {
            return StepOutcome.fail(stepName, "calldown rejected: " + calldownType);
        }
        return StepOutcome.ok(stepName, Map.of("calldown", calldownType));
    }

    private StepOutcome doKill(String stepName, Map<String, Object> data) {
        int count = Integer.parseInt((String) data.get("kill"));
        var workers = game.snapshot().myUnits().stream()
                          .filter(u -> SC2Data.isWorker(u.type()))
                          .limit(count)
                          .toList();
        for (var w : workers) {
            game.debugKillUnit(w.tag());
        }
        return StepOutcome.ok(stepName, Map.of("killed", workers.size()));
    }

    @SuppressWarnings("unchecked")
    private StepOutcome doSpawn(String stepName, Map<String, Object> data) {
        UnitType type = UnitType.valueOf((String) data.get("spawn"));
        List<Number> pos = (List<Number>) data.get("position");
        int count = data.containsKey("count") ? Integer.parseInt(String.valueOf(data.get("count"))) : 1;
        float x = pos != null ? pos.get(0).floatValue() : 15f;
        float y = pos != null ? pos.get(1).floatValue() : 10f;
        for (int i = 0; i < count; i++) {
            String tag = "army-" + type.name().toLowerCase() + "-" + i;
            game.debugSpawnUnit(tag, type, new Point2d(x + i * 1.5f, y));
        }
        return StepOutcome.ok(stepName, Map.of("unit", type.name(), "count", count));
    }

    private StepOutcome doMove(String stepName, Map<String, Object> data) {
        UnitType type = UnitType.valueOf((String) data.get("move"));
        @SuppressWarnings("unchecked")
        List<Number> target = (List<Number>) data.get("target");
        if (target == null || target.size() < 2) {
            return StepOutcome.fail(stepName, "move requires target: [x, y]");
        }
        Point2d targetPos = new Point2d(target.get(0).floatValue(), target.get(1).floatValue());
        List<Unit> matching = game.snapshot().myUnits().stream()
            .filter(u -> u.type() == type).toList();
        for (Unit u : matching) {
            game.applyIntent(new MoveIntent(u.tag(), targetPos));
        }
        return StepOutcome.ok(stepName, Map.of("moved", matching.size(), "target", targetPos.toString()));
    }

    @SuppressWarnings("unchecked")
    private StepOutcome doAssert(String stepName, Map<String, Object> data) {
        var expect = (Map<String, Object>) data.get("expect");
        if (expect == null) {return StepOutcome.ok(stepName, Map.of());}
        GameState state = game.snapshot();
        System.out.println("[PLAYBOOK] " + stepName
                           + " units=" + state.myUnits().size()
                           + " buildings=" + state.myBuildings().size()
                           + " minerals=" + (int) state.minerals()
                           + " vespene=" + state.vespene()
                           + " supply=" + (int) state.supplyUsed() + "/" + state.supply());
        var errors = new ArrayList<String>();

        if (expect.containsKey("units")) {
            var unitExpect = (Map<String, Map<String, Integer>>) expect.get("units");
            for (var entry : unitExpect.entrySet()) {
                UnitType ut = UnitType.valueOf(entry.getKey());
                int actual = (int) state.myUnits().stream()
                                        .filter(u -> u.type() == ut).count();
                var bounds = entry.getValue();
                if (bounds.containsKey("min") && actual < bounds.get("min")) {
                    errors.add(ut + " expected >=" + bounds.get("min") + " but was " + actual);
                }
                if (bounds.containsKey("max") && actual > bounds.get("max")) {
                    errors.add(ut + " expected <=" + bounds.get("max") + " but was " + actual);
                }
            }
        }

        if (expect.containsKey("buildings")) {
            var buildingExpect = (Map<String, Map<String, Integer>>) expect.get("buildings");
            for (var entry : buildingExpect.entrySet()) {
                BuildingType bt = BuildingType.valueOf(entry.getKey());
                int actual = (int) state.myBuildings().stream()
                                        .filter(b -> b.type() == bt).count();
                var bounds = entry.getValue();
                if (bounds.containsKey("min") && actual < bounds.get("min")) {
                    errors.add(bt + " expected >=" + bounds.get("min") + " but was " + actual);
                }
                if (bounds.containsKey("max") && actual > bounds.get("max")) {
                    errors.add(bt + " expected <=" + bounds.get("max") + " but was " + actual);
                }
            }
        }

        if (expect.containsKey("upgrades")) {
            var upgradeExpect = (Map<String, Object>) expect.get("upgrades");
            for (var entry : upgradeExpect.entrySet()) {
                boolean present = state.playerUpgrades().contains(entry.getKey());
                if (!present) {
                    errors.add("upgrade " + entry.getKey() + " expected but not researched");
                }
            }
        }

        if (expect.containsKey("minerals")) {
            var mineralBounds = (Map<String, Integer>) expect.get("minerals");
            int actual        = (int) state.minerals();
            if (mineralBounds.containsKey("min") && actual < mineralBounds.get("min")) {
                errors.add("minerals expected >=" + mineralBounds.get("min") + " but was " + actual);
            }
        }

        if (expect.containsKey("vespene")) {
            var vespeneBounds = (Map<String, Integer>) expect.get("vespene");
            int actual        = state.vespene();
            if (vespeneBounds.containsKey("min") && actual < vespeneBounds.get("min")) {
                errors.add("vespene expected >=" + vespeneBounds.get("min") + " but was " + actual);
            }
            if (vespeneBounds.containsKey("max") && actual > vespeneBounds.get("max")) {
                errors.add("vespene expected <=" + vespeneBounds.get("max") + " but was " + actual);
            }
        }

        if (!errors.isEmpty()) {
            throw new AssertionError(stepName + " checkpoint failed: " + String.join("; ", errors));
        }
        return StepOutcome.ok(stepName, Map.of("passed", true));
    }
}
