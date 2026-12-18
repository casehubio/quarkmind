package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Extracts SC2's exact sin/cos values by reading unit positions from a Galaxy
 * script that creates Probes at (angle, sin(angle)) and Zealots at (angle, cos(angle)).
 * Uses the unit-position-encoding technique — no banks needed.
 */
@Tag("sc2")
class SinTableExtractorTest {

    @Test
    void extractSinCosTable() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                "StarCraft II not installed");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(
                System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port = Integer.getInteger("starcraft.sc2.port", 8170);
        transport.mapName = "SinExtract";
        transport.difficultyStr = "VERY_EASY";
        transport.aiRaceStr = "RANDOM";
        transport.botRaceStr = "PROTOSS";
        transport.connectRetryCount = 60;
        transport.connectRetryIntervalMs = 5000;
        boolean skipLaunch = Boolean.getBoolean("starcraft.sc2.skip-launch");
        if (skipLaunch) {
            transport.connect();
        } else {
            transport.connect();
        }
        transport.createGame();
        transport.joinGame();

        TreeMap<Integer, Integer> sinTable = new TreeMap<>();
        TreeMap<Integer, Integer> cosTable = new TreeMap<>();
        CountDownLatch latch = new CountDownLatch(1);
        int[] frameCount = {0};

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo info) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                frameCount[0]++;
                ObservationRaw raw = obs.getRaw().orElseThrow();

                for (var u : raw.getUnits()) {
                    if (u.getAlliance() != Alliance.SELF) continue;
                    if (!(u.getType() instanceof Units type)) continue;

                    float x = u.getPosition().getX();
                    float y = u.getPosition().getY();
                    int angleDeg = Math.round(x) - 20;
                    if (angleDeg < 0 || angleDeg > 90) continue;

                    if (type == Units.PROTOSS_PROBE) {
                        sinTable.put(angleDeg, Math.round((y - 60.0f) * 4096));
                    } else if (type == Units.PROTOSS_ZEALOT) {
                        cosTable.put(angleDeg, Math.round((y - 90.0f) * 4096));
                    }
                }

                if (sinTable.size() >= 91 && cosTable.size() >= 91) {
                    latch.countDown();
                    throw new InterruptedException("done");
                }
                if (frameCount[0] >= 100) {
                    System.out.printf("Giving up after %d frames: %d sin, %d cos%n",
                            frameCount[0], sinTable.size(), cosTable.size());
                    latch.countDown();
                    throw new InterruptedException("giving up");
                }
            }

            @Override
            public void onGameEnd(GameResult result) { latch.countDown(); }
        });

        latch.await(120, TimeUnit.SECONDS);
        System.out.printf("Extracted %d sin values, %d cos values (after %d frames)%n",
                sinTable.size(), cosTable.size(), frameCount[0]);

        String outPath = "src/test/resources/sc2-sin-cos-exact.csv";
        try (PrintWriter out = new PrintWriter(new FileWriter(outPath))) {
            out.println("angle_deg,sin_fp,cos_fp");
            for (int deg = 0; deg <= 90; deg++) {
                Integer s = sinTable.get(deg);
                Integer c = cosTable.get(deg);
                if (s != null && c != null) {
                    out.printf("%d,%d,%d%n", deg, s, c);
                    System.out.printf("  sin(%d°) = %d (%.6f)  cos(%d°) = %d (%.6f)%n",
                            deg, s, s / 4096.0, deg, c, c / 4096.0);
                }
            }
        }
        System.out.printf("Wrote to %s%n", outPath);
    }
}
