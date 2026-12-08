package io.quarkmind.sc2.playbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmNonDeterminismDiagnosticTest {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    @Test
    void trainOnlyIsDeterministic() {
        assertPlaybookDeterministic("playbooks/diag-train-only.yaml");
    }

    @Test
    void trainChronoIsDeterministic() {
        assertPlaybookDeterministic("playbooks/diag-train-chrono.yaml");
    }

    @Test
    void trainBuildIsDeterministic() {
        assertPlaybookDeterministic("playbooks/diag-train-build.yaml");
    }

    @Test
    void trainExpandIsDeterministic() {
        assertPlaybookDeterministic("playbooks/diag-train-expand.yaml");
    }

    @Test
    void trainMultiBuildsIsDeterministic() {
        assertPlaybookDeterministic("playbooks/diag-train-multibuilds.yaml");
    }

    @Test
    void twoBaseProductionIsDeterministic() {
        assertPlaybookDeterministic("playbooks/two-base-production.yaml");
    }

    private void assertPlaybookDeterministic(String playbook) {
        int[] minerals1 = runPlaybook(playbook, Race.PROTOSS);
        int[] minerals2 = runPlaybook(playbook, Race.PROTOSS);
        int[] minerals3 = runPlaybook(playbook, Race.PROTOSS);

        int firstDivergence = -1;
        for (int t = 0; t < minerals1.length; t++) {
            if (minerals1[t] != minerals2[t] || minerals2[t] != minerals3[t]) {
                if (firstDivergence < 0) {
                    firstDivergence = t;
                    System.out.printf("  [%s] FIRST divergence at tick %d: run1=%d run2=%d run3=%d%n",
                            playbook, t, minerals1[t], minerals2[t], minerals3[t]);
                }
            }
        }
        assertEquals(-1, firstDivergence,
                playbook + " diverged at tick " + firstDivergence);
    }

    private int[] runPlaybook(String playbookResource, Race race) {
        String yaml = SC2PlaybookRunner.loadResource(playbookResource);
        JsonNode root;
        try { root = YAML.readTree(yaml); } catch (Exception e) {
            throw new RuntimeException(e);
        }

        List<SC2PlaybookRunner.PlaybookStep> steps = SC2PlaybookRunner.parseSteps(root);
        int durationTicks = SC2PlaybookRunner.resolveDuration(root, steps);

        EmulatedGame game = new EmulatedGame();
        game.setPlayerRaceModel(RaceModelFactory.forRace(race));
        game.reset();
        SC2DeliveryHandler handler = new SC2DeliveryHandler(game);

        boolean[] fired = new boolean[steps.size()];
        int[] minerals = new int[durationTicks];

        for (int tick = 0; tick < durationTicks; tick++) {
            minerals[tick] = (int) game.snapshot().minerals();
            game.tick();
            game.processDeferredResearchIntents();

            int supplyUsed = (int) game.snapshot().supplyUsed();

            int reservedMinerals = 0;
            int reservedStepIndex = -1;
            for (int i = 0; i < steps.size(); i++) {
                SC2PlaybookRunner.PlaybookStep step = steps.get(i);
                if ("build".equals(step.action()) && step.supplyTrigger() > 0
                        && supplyUsed >= step.supplyTrigger() && !fired[i]) {
                    BuildingType bt = BuildingType.valueOf((String) step.params().get("build"));
                    int cost = SC2Data.mineralCost(bt);
                    if (cost >= SC2PlaybookRunner.RESERVATION_THRESHOLD) {
                        reservedMinerals = cost;
                        reservedStepIndex = i;
                        break;
                    }
                }
            }

            for (int i = 0; i < steps.size(); i++) {
                SC2PlaybookRunner.PlaybookStep step = steps.get(i);
                boolean canFire = step.shouldFire(tick, supplyUsed) && (!fired[i] || step.loop());
                if (canFire && reservedMinerals > 0
                        && game.snapshot().minerals() < reservedMinerals
                        && i != reservedStepIndex) {
                    if (step.loop() && "train".equals(step.action())) { continue; }
                    if ("build".equals(step.action()) && step.supplyTrigger() > 0 && !fired[i]) { continue; }
                }
                if (canFire) {
                    Map<String, Object> data = new HashMap<>(step.params());
                    data.put("action", step.action());
                    var outcome = handler.execute(step.action() + "-" + tick, data, null);
                    if (step.supplyTrigger() > 0) {
                        if (outcome.success()) { fired[i] = true; }
                    } else {
                        fired[i] = true;
                    }
                }
            }
        }
        return minerals;
    }
}
