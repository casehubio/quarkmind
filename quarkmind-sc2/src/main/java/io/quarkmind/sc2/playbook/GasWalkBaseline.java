package io.quarkmind.sc2.playbook;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.util.List;

@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"opponentRemoved", "enemySeen", "enemyKilled"})
public record GasWalkBaseline(
        String playbook,
        String race,
        String sc2Build,
        String recordedAt,
        int loopCount,
        List<GasWalkSnapshot> loops,
        List<CalibrationBaseline.GeyserPosition> geyserPositions,
        float[] basePosition
) {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    @JsonCreator
    public GasWalkBaseline(
            @JsonProperty("playbook") String playbook,
            @JsonProperty("race") String race,
            @JsonProperty("sc2Build") String sc2Build,
            @JsonProperty("recordedAt") String recordedAt,
            @JsonProperty("loopCount") int loopCount,
            @JsonProperty("loops") List<GasWalkSnapshot> loops,
            @JsonProperty("geyserPositions") List<CalibrationBaseline.GeyserPosition> geyserPositions,
            @JsonProperty("basePosition") float[] basePosition
    ) {
        this.playbook = playbook;
        this.race = race;
        this.sc2Build = sc2Build;
        this.recordedAt = recordedAt;
        this.loopCount = loopCount;
        this.loops = loops;
        this.geyserPositions = geyserPositions;
        this.basePosition = basePosition;
    }

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (IOException e) {
            throw new RuntimeException("Failed to serialise gas walk baseline", e);
        }
    }

    public static GasWalkBaseline fromJson(String json) {
        try {
            return MAPPER.readValue(json, GasWalkBaseline.class);
        } catch (IOException e) {
            throw new RuntimeException("Failed to deserialise gas walk baseline", e);
        }
    }
}
