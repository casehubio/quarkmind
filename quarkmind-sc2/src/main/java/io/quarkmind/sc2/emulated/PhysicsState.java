package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;
import io.quarkmind.domain.UpgradeType;

import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Internal simulation state not exposed to external observers: production queues,
 * movement targets, and combat cooldowns. Contains both production scheduling state
 * (buildingQueues, pendingCompletions, buildingTrainingUntil, buildingCompletionAtLoop)
 * and movement/combat state (unitTargets, unitCooldowns, blinkCooldowns) — grouped here
 * because both categories are EmulatedGame internals that race model plugins never touch.
 *
 * <p>A PendingCompletion lambda captures the PlayerState and PhysicsState pair that was
 * in scope when it was registered. Never transfer a PendingCompletion between physics
 * objects — it references a specific player's pair.
 */
class PhysicsState {

    // Movement and combat
    final Map<String, Point2d> unitTargets    = new HashMap<>();
    final Map<String, Integer> unitCooldowns  = new HashMap<>();
    final Map<String, Integer> blinkCooldowns = new HashMap<>();

    // Production machinery
    final Map<String, Deque<UnitType>> buildingQueues           = new LinkedHashMap<>();
    final Map<String, Long>            buildingTrainingUntil    = new HashMap<>();
    final Map<String, Long>            buildingTrainingUntil2   = new HashMap<>();

    int activeTrainingCount(String buildingTag) {
        int count = buildingTrainingUntil.containsKey(buildingTag) ? 1 : 0;
        if (buildingTrainingUntil2.containsKey(buildingTag)) {count++;}
        return count;
    }

    final Map<String, Long>            buildingCompletionAtLoop = new HashMap<>();

    // Research queues — one upgrade at a time per building (mirrors SC2 research mechanic)
    final Map<String, UpgradeType> buildingResearching  = new HashMap<>();
    final Map<String, Long>        buildingResearchUntil = new HashMap<>();

    // In-flight completion callbacks
    final List<PendingCompletion> pendingCompletions = new ArrayList<>();

    void fireCompletions(long currentLoop) {
        pendingCompletions.removeIf(item -> {
            if (item.completesAtLoop() > currentLoop) {return false;}
            item.action().run();
            return true;
        });
    }

    void clear() {
        unitTargets.clear();
        unitCooldowns.clear();
        blinkCooldowns.clear();
        buildingQueues.clear();
        buildingTrainingUntil.clear();
        buildingTrainingUntil2.clear();
        buildingCompletionAtLoop.clear();
        buildingResearching.clear();
        buildingResearchUntil.clear();
        pendingCompletions.clear();
    }

    record PendingCompletion(long completesAtLoop, String entityTag, Runnable action) {}

    void cancelCompletionsForEntity(String tag) {
        pendingCompletions.removeIf(pc -> tag.equals(pc.entityTag()));
    }
}
