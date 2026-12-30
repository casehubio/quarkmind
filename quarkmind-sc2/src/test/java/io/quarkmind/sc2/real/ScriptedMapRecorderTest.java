package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plays a map with a script of our own and writes down, loop by loop, our minerals and gas, by which the script shows its numbers (#857: which
 * random numbers order SC2's unit list). Gives no order to any unit.
 *
 * <ul>
 * <li>{@code -Dtrace.map=ListRandom-numbers} the map in {@code ~/.quarkmind/maps}, without its ending; also the name of the recording</li>
 * <li>{@code -Dtrace.loops=300}</li>
 * <li>{@code -Dstarcraft.sc2.recordings-dir=/some/folder}: always, such a game is no evidence on workers</li>
 * <li>{@code -Dstarcraft.sc2.list-order=true -Dstarcraft.sc2.list-all-until=300} for the unit list, see {@link ListOrder}</li>
 * </ul>
 */
@Tag("sc2")
class ScriptedMapRecorderTest {

    @Test
    void record() throws Exception {
        String map       = System.getProperty("trace.map", "ListRandom-numbers");
        int    loops     = Integer.getInteger("trace.loops", 300);
        var    rows      = new ArrayList<Map<String, Object>>();
        var    recording = SC2Recording.start("PROTOSS", map);
        recording.run(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var player = recording.transport.requestObservation().getObservation().getPlayerCommon();
                var row    = new LinkedHashMap<String, Object>();
                row.put("gameLoop", obs.getGameLoop());
                row.put("minerals", player.getMinerals());
                row.put("gas", player.getVespene());
                rows.add(row);
                if (rows.size() >= loops) {throw new InterruptedException("done");}
            }

            @Override
            public void onGameEnd(GameResult result) {}
        });
        assertEquals(loops, rows.size(), "the game ended early");
        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", map + "-seed" + System.getProperty("starcraft.sc2.random-seed"));
        out.put("map", map);
        out.put("observations", List.copyOf(rows));
        System.out.println("written: " + recording.write(out));
    }
}
