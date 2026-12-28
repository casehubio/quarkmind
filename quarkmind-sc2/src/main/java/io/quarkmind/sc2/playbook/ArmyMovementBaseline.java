package io.quarkmind.sc2.playbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Baseline of per-tick army unit positions recorded from SC2.
 * Written by PlaybookSC2RecorderTest, consumed by position calibration tests.
 */
@com.fasterxml.jackson.annotation.JsonIgnoreProperties({"opponentRemoved", "enemySeen", "enemyKilled"})
public record ArmyMovementBaseline(
    String playbook,
    String race,
    String sc2Build,
    String recordedAt,
    int tickCount,
    float[] spawnPosition,
    float[] moveTarget,
    List<ArmyPositionSnapshot> snapshots) {

    private static final ObjectMapper MAPPER = new ObjectMapper()
        .enable(SerializationFeature.INDENT_OUTPUT);

    public static ArmyMovementBaseline create(String playbook, String race, String sc2Build,
                                               float[] spawnPos, float[] moveTarget,
                                               List<ArmyPositionSnapshot> snapshots) {
        return new ArmyMovementBaseline(playbook, race, sc2Build,
            Instant.now().toString(), snapshots.size(), spawnPos, moveTarget, snapshots);
    }

    public String toJson() throws IOException {
        return MAPPER.writeValueAsString(this);
    }

    public static ArmyMovementBaseline fromJson(String json) throws IOException {
        return MAPPER.readValue(json, ArmyMovementBaseline.class);
    }

    public static ArmyMovementBaseline fromJson(Path path) throws IOException {
        return fromJson(Files.readString(path));
    }

    public void writeTo(Path path) throws IOException {
        Files.writeString(path, toJson());
    }
}
