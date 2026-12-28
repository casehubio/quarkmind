package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Building;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.Unit;
import io.quarkmind.domain.UnitType;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

class ZergRaceModel implements RaceModel {

    static final int INITIAL_WORKERS   = 12;
    static final int INITIAL_SUPPLY    = 14;
    static final int MAX_LARVA         = 3;
    static final int MAX_INJECT_LARVA  = 19;
    static final long LARVA_REGEN_LOOPS = 245L;
    static final double INJECT_COST_ENERGY = 25.0;
    static final int    INJECT_LARVA_COUNT = 4;

    private final Map<String, Deque<String>> hatcheryLarvaTags = new HashMap<>();
    private final Map<String, Long>    hatcheryNextLarvaLoop = new HashMap<>();
    private final Map<String, Deque<String>> eggTagByBuilding = new HashMap<>();
    private final Map<String, Double>  queenEnergyMap        = new HashMap<>();
    private       int                  larvaTagCounter;


    @Override
    public void seedInitialState(final PlayerState state, final List<Resource> geysers, final Point2d basePosition) {
        final float bx = basePosition.x(), by = basePosition.y();
        hatcheryLarvaTags.clear();
        hatcheryNextLarvaLoop.clear();
        eggTagByBuilding.clear();
        queenEnergyMap.clear();
        larvaTagCounter = 0;

        state.setMinerals(SC2Data.INITIAL_MINERALS);
        state.setVespene(SC2Data.INITIAL_VESPENE);
        state.setSupply(INITIAL_SUPPLY);
        state.setSupplyUsed(SC2Data.INITIAL_SUPPLY_USED);

        for (int i = 0; i < INITIAL_WORKERS; i++) {
            final int hp = SC2Data.maxHealth(UnitType.DRONE);
            state.addUnit(new Unit("drone-" + i, UnitType.DRONE,
                                   new Point2d(bx + 1 + i * 0.5f, by + 1), hp, hp, 0, 0, 0, 0));
        }

        final String hatcheryTag = "hatchery-0";
        state.addBuilding(new Building(hatcheryTag, BuildingType.HATCHERY,
                                       basePosition,
                                       SC2Data.maxBuildingHealth(BuildingType.HATCHERY),
                                       SC2Data.maxBuildingHealth(BuildingType.HATCHERY),
                                       true));
        seedLarvaForHatchery(state, hatcheryTag, MAX_LARVA);

        final int overlordHp = SC2Data.maxHealth(UnitType.OVERLORD);
        state.addUnit(new Unit("overlord-0", UnitType.OVERLORD,
                               new Point2d(bx + 6, by + 6), overlordHp, overlordHp, 0, 0, 0, 0));

        geysers.add(new Resource("geyser-0", new Point2d(bx + 7, by - 3), 2250));
        geysers.add(new Resource("geyser-1", new Point2d(bx - 3, by + 7), 2250));
    }

    @Override
    public double tickPassive(final PlayerState state, final long gameLoop) {
        for (final Building b : state.buildings()) {
            if (!townHallTypes().contains(b.type()) || !b.isComplete()) {continue;}
            final String        tag  = b.tag();
            final Deque<String> tags = hatcheryLarvaTags.getOrDefault(tag, new ArrayDeque<>());
            if (tags.size() >= MAX_LARVA) {continue;}
            final long nextLoop = hatcheryNextLarvaLoop.getOrDefault(tag, 0L);
            if (gameLoop >= nextLoop) {
                seedLarvaForHatchery(state, tag, 1);
                hatcheryNextLarvaLoop.put(tag, gameLoop + LARVA_REGEN_LOOPS);
            }
        }

        final List<Unit> unitsSnapshot = List.copyOf(state.units());

        for (final Unit u : unitsSnapshot) {
            if (u.type() != UnitType.QUEEN) {continue;}
            final double energy = queenEnergyMap.getOrDefault(u.tag(), INJECT_COST_ENERGY);
            queenEnergyMap.put(u.tag(), Math.min(200.0,
                                                 energy + SC2Data.CASTER_ENERGY_REGEN_PER_LOOP * SC2Data.LOOPS_PER_TICK));
        }

        for (final Unit queen : unitsSnapshot) {
            if (queen.type() != UnitType.QUEEN) {continue;}
            final double energy = queenEnergyMap.getOrDefault(queen.tag(), 0.0);
            if (energy < INJECT_COST_ENERGY) {continue;}
            final Building nearest = nearestTownHall(queen.position(), state.buildings());
            if (nearest == null) {continue;}
            final String tag     = nearest.tag();
            final int    current = hatcheryLarvaTags.getOrDefault(tag, new ArrayDeque<>()).size();
            final int    toAdd   = Math.min(MAX_INJECT_LARVA, current + INJECT_LARVA_COUNT) - current;
            if (toAdd > 0) {seedLarvaForHatchery(state, tag, toAdd);}
            queenEnergyMap.put(queen.tag(), energy - INJECT_COST_ENERGY);
        }
        return 0;
    }


    private void seedLarvaForHatchery(final PlayerState state, final String hatcheryTag, final int count) {
        Building hatch = null;
        for (final Building b : state.buildings()) {
            if (b.tag().equals(hatcheryTag)) {
                hatch = b;
                break;
            }
        }
        final Point2d       pos  = hatch != null ? hatch.position() : new Point2d(8, 8);
        final Deque<String> tags = hatcheryLarvaTags.computeIfAbsent(hatcheryTag, k -> new ArrayDeque<>());
        for (int i = 0; i < count; i++) {
            final String tag = "larva-" + larvaTagCounter++;
            final int    hp  = SC2Data.maxHealth(UnitType.LARVA);
            state.addUnit(new Unit(tag, UnitType.LARVA, pos, hp, hp, 0, 0, 0, 0));
            tags.add(tag);
        }
    }

    private Building nearestTownHall(final Point2d pos, final List<Building> buildings) {
        Building nearest = null;
        double minDist = Double.MAX_VALUE;
        for (final Building b : buildings) {
            if (!townHallTypes().contains(b.type()) || !b.isComplete()) continue;
            final double dx = pos.x() - b.position().x();
            final double dy = pos.y() - b.position().y();
            final double d = dx * dx + dy * dy;
            if (d < minDist) { minDist = d; nearest = b; }
        }
        return nearest;
    }

    @Override
    public ProductionDecision canProduce(final PlayerStateView view, final String buildingTag,
                                         final UnitType unitType) {
        if (unitType == UnitType.QUEEN) {return ProductionDecision.PROCEED;}
        final Deque<String> tags = hatcheryLarvaTags.get(buildingTag);
        if (tags != null && !tags.isEmpty()) {return ProductionDecision.PROCEED;}
        return ProductionDecision.BLOCKED;
    }

    @Override
    public void onProductionCommitted(final PlayerState state, final String buildingTag,
                                      final UnitType unitType, final Supplier<String> tagSupplier) {
        if (unitType == UnitType.QUEEN) {return;}
        final Deque<String> tags = hatcheryLarvaTags.get(buildingTag);
        if (tags != null && !tags.isEmpty()) {
            state.removeUnit(tags.poll());
        }

        final Building hatchery = state.buildings().stream()
                                       .filter(b -> b.tag().equals(buildingTag))
                                       .findFirst().orElse(null);
        final Point2d eggPos = (hatchery != null) ? hatchery.position() : new Point2d(9, 9);
        final String  eggTag = tagSupplier.get();
        final int     eggHp  = SC2Data.maxHealth(UnitType.EGG);
        state.addUnit(new Unit(eggTag, UnitType.EGG, eggPos, eggHp, eggHp, 0, 0, 0, 0));
        eggTagByBuilding.computeIfAbsent(buildingTag, k -> new ArrayDeque<>()).add(eggTag);
    }

    @Override
    public void onUnitSpawned(final PlayerState state, final UnitType type,
                              final String unitTag, final String buildingTag) {
        final Deque<String> eggs = eggTagByBuilding.get(buildingTag);
        if (eggs != null) {
            final String eggTag = eggs.poll();
            if (eggTag != null) state.removeUnit(eggTag);
            if (eggs.isEmpty()) eggTagByBuilding.remove(buildingTag);
        }
        // Overlord supply tracking moved to EmulatedGame.startTraining via SC2Data.unitSupplyProvided
        if (type == UnitType.QUEEN)    queenEnergyMap.put(unitTag, INJECT_COST_ENERGY);
    }

    @Override
    public void onBuildingComplete(final PlayerState state, final BuildingType type, final String tag) {
        if (townHallTypes().contains(type)) {
            seedLarvaForHatchery(state, tag, MAX_LARVA);
            hatcheryNextLarvaLoop.remove(tag);
        }
    }


    @Override
    public int trainCount(final UnitType type) { return type == UnitType.ZERGLING ? 2 : 1; }

    private static final Set<BuildingType> TOWN_HALLS =
        Set.of(BuildingType.HATCHERY, BuildingType.LAIR, BuildingType.HIVE);


    @Override
    public boolean parallelProduction()                {return true;}

    @Override public UnitType workerType()             { return UnitType.DRONE; }

    @Override
    public double miningEfficiencyFactor() {return 1.0;}

    @Override public Set<BuildingType> townHallTypes() { return TOWN_HALLS; }

    int larvaCount(final String hatcheryTag) {
        final Deque<String> tags = hatcheryLarvaTags.get(hatcheryTag);
        return tags != null ? tags.size() : 0;
    }
    double queenEnergy(final String queenTag) { return queenEnergyMap.getOrDefault(queenTag, 0.0); }
    void setQueenEnergyForTesting(final String queenTag, final double energy) { queenEnergyMap.put(queenTag, energy); }
    boolean eggPendingForBuilding(final String buildingTag) {
        final Deque<String> q = eggTagByBuilding.get(buildingTag);
        return q != null && !q.isEmpty();
    }


}
