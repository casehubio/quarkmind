package io.quarkmind.sc2.playbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SC2PlaybookRunner {

    private static final Logger LOG = Logger.getLogger(SC2PlaybookRunner.class);

    private final SC2DeliveryHandler handler;
    private final EmulatedGame game;
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    static final int TICKS_PER_MINUTE =
        (int) (60 * SC2Data.GAME_LOOPS_PER_SECOND / SC2Data.LOOPS_PER_TICK);
    static final int RESERVATION_THRESHOLD = 350;


    public SC2PlaybookRunner(SC2DeliveryHandler handler, EmulatedGame game) {
        this.handler = handler;
        this.game = game;
    }

    public void execute(String resourcePath) {
        String   yaml = loadResource(resourcePath);
        JsonNode root;
        try {root = YAML.readTree(yaml);} catch (Exception e) {
            throw new RuntimeException("Failed to parse playbook YAML", e);
        }

        Race race = resolveRace(root);
        game.setPlayerRaceModel(RaceModelFactory.forRace(race));
        game.reset();

        List<PlaybookStep> steps         = parseSteps(root);
        int                durationTicks = resolveDuration(root, steps);
        boolean[]          fired         = new boolean[steps.size()];

        for (int tick = 0; tick < durationTicks; tick++) {
            game.tick();
            game.processDeferredResearchIntents();

            int supplyUsed = (int) game.snapshot().supplyUsed();

            int reservedMinerals  = 0;
            int reservedStepIndex = -1;
            for (int i = 0; i < steps.size(); i++) {
                PlaybookStep step = steps.get(i);
                if ("build".equals(step.action())
                    && step.supplyTrigger() > 0
                    && supplyUsed >= step.supplyTrigger()
                    && !fired[i]) {
                    BuildingType bt   = BuildingType.valueOf((String) step.params().get("build"));
                    int          cost = SC2Data.mineralCost(bt);
                    if (cost >= RESERVATION_THRESHOLD) {
                        reservedMinerals  = cost;
                        reservedStepIndex = i;
                        break;
                    }
                }
            }

            for (int i = 0; i < steps.size(); i++) {
                PlaybookStep step    = steps.get(i);
                boolean      canFire = step.shouldFire(tick, supplyUsed) && (!fired[i] || step.loop());
                if (canFire && reservedMinerals > 0
                    && game.snapshot().minerals() < reservedMinerals
                    && i != reservedStepIndex) {
                    if (step.loop() && "train".equals(step.action())) {
                        continue;
                    }
                    if ("build".equals(step.action()) && step.supplyTrigger() > 0 && !fired[i]) {
                        continue;
                    }
                }
                if (canFire) {
                    Map<String, Object> data = new HashMap<>(step.params());
                    data.put("action", step.action());
                    var outcome = handler.execute(step.action() + "-" + tick, data, null);
                    if (step.supplyTrigger() > 0) {
                        if (outcome.success()) {fired[i] = true;}
                    } else {
                        fired[i] = true;
                        if (!outcome.success() && !step.loop()) {
                            LOG.warnf("[PLAYBOOK] %s refused at tick %d and not tried again: %s",
                                      step.action(), tick, outcome.error());
                        }
                    }
                }
            }
        }
    }

    public record PlaybookStep(String action, Map<String, Object> params,
                        int fireTick, int supplyTrigger, boolean loop, int stopAtSupply) {
        public PlaybookStep(String action, Map<String, Object> params,
                            int fireTick, int supplyTrigger, boolean loop) {
            this(action, params, fireTick, supplyTrigger, loop, 0);
        }
        public boolean shouldFire(int tick, int supplyUsed) {
            if (stopAtSupply > 0 && supplyUsed >= stopAtSupply) return false;
            if (supplyTrigger > 0) return supplyUsed >= supplyTrigger;
            return loop ? tick >= fireTick : tick == fireTick;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<PlaybookStep> parseSteps(JsonNode root) {
        List<PlaybookStep> steps = new ArrayList<>();
        JsonNode stepsNode = root.get("steps");
        if (stepsNode == null || !stepsNode.isArray()) return steps;

        for (JsonNode stepNode : stepsNode) {
            String action = null;
            Map<String, Object> params = new HashMap<>();
            int fireTick = 0;
            int supplyTrigger = 0;
            boolean loop = false;
            int stopAtSupply = 0;

            var fields = stepNode.fields();
            while (fields.hasNext()) {
                var field = fields.next();
                String key = field.getKey();
                if ("at".equals(key)) {
                    String atVal = field.getValue().asText();
                    if (atVal.endsWith("supply")) {
                        supplyTrigger = Integer.parseInt(atVal.replace("supply", "").trim());
                    } else if (atVal.endsWith("ticks")) {
                        fireTick = Integer.parseInt(atVal.replace("ticks", "").trim());
                    } else {
                        fireTick = parseTimeTicks(atVal);
                    }
                } else if ("expect".equals(key)) {
                    params.put("expect", YAML.convertValue(field.getValue(), Map.class));
                } else if ("loop".equals(key)) {
                    loop = "continuous".equals(field.getValue().asText());
                } else if ("stop_at".equals(key)) {
                    String stopVal = field.getValue().asText();
                    if (stopVal.endsWith("supply")) {
                        stopAtSupply = Integer.parseInt(stopVal.replace("supply", "").trim());
                    }
                } else if (action == null) {
                    action = key;
                    params.put(key, parseParamValue(field.getValue()));
                } else {
                    params.put(key, parseParamValue(field.getValue()));
                }
            }
            if (action != null) steps.add(new PlaybookStep(action, params, fireTick, supplyTrigger, loop, stopAtSupply));
        }
        return steps;
    }

    private static Object parseParamValue(JsonNode node) {
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode elem : node) {
                if (elem.isNumber()) list.add(elem.numberValue());
                else list.add(elem.asText());
            }
            return list;
        }
        return node.asText();
    }

    static int parseTimeTicks(String timeStr) {
        timeStr = timeStr.trim();
        if (timeStr.endsWith("m")) {
            int minutes = Integer.parseInt(timeStr.replace("m", "").trim());
            return minutes * TICKS_PER_MINUTE;
        }
        if (timeStr.endsWith("s")) {
            int seconds = Integer.parseInt(timeStr.replace("s", "").trim());
            return (int) (seconds * SC2Data.GAME_LOOPS_PER_SECOND / SC2Data.LOOPS_PER_TICK);
        }
        return Integer.parseInt(timeStr);
    }

    public static Race resolveRace(JsonNode root) {
        JsonNode meta = root.get("meta");
        if (meta != null && meta.has("race")) {
            try { return Race.valueOf(meta.get("race").asText().toUpperCase()); }
            catch (IllegalArgumentException ignored) {}
        }
        if (meta != null && meta.has("labels") && meta.get("labels").isArray()) {
            for (JsonNode label : meta.get("labels")) {
                String upper = label.asText().toUpperCase();
                if ("PROTOSS".equals(upper) || "TERRAN".equals(upper) || "ZERG".equals(upper)) {
                    return Race.valueOf(upper);
                }
            }
        }
        return Race.PROTOSS;
    }

    public static int resolveDuration(JsonNode root, List<PlaybookStep> steps) {
        JsonNode meta = root.get("meta");
        if (meta != null && meta.has("duration")) {
            String dur = meta.get("duration").asText();
            if (dur.endsWith("ticks")) return Integer.parseInt(dur.replace("ticks", "").trim());
            return parseTimeTicks(dur);
        }
        int maxTick = steps.stream().mapToInt(PlaybookStep::fireTick).max().orElse(0);
        return maxTick > 0 ? maxTick + TICKS_PER_MINUTE : 5 * TICKS_PER_MINUTE;
    }

    public static String loadResource(String path) {
        try (InputStream is = SC2PlaybookRunner.class.getClassLoader().getResourceAsStream(path)) {
            if (is == null) throw new IllegalArgumentException("Playbook not found: " + path);
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load playbook: " + path, e);
        }
    }
}
