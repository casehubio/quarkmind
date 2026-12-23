package io.quarkmind.sc2.real;

import SC2APIProtocol.Debug;
import SC2APIProtocol.Raw;
import SC2APIProtocol.Sc2Api;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The computer player must not influence a recording: all it has is killed, except one town hall, without which the game ends (#895). */
class RemoveOpponentTest {

    private static final int NEXUS = 59, PROBE = 84, PYLON = 60;

    private static Raw.Unit unit(long tag, int type, Raw.Alliance alliance) {
        return Raw.Unit.newBuilder().setTag(tag).setUnitType(type).setAlliance(alliance).build();
    }

    private static final List<Raw.Unit> UNITS = List.of(
            unit(1, NEXUS, Raw.Alliance.Self), unit(2, PROBE, Raw.Alliance.Self), unit(3, 341, Raw.Alliance.Neutral),
            unit(12, NEXUS, Raw.Alliance.Enemy), unit(10, PROBE, Raw.Alliance.Enemy), unit(11, NEXUS, Raw.Alliance.Enemy), unit(13, PYLON, Raw.Alliance.Enemy));

    @Test
    void sparesOneTownHallOfTheOpponent() {
        assertEquals(11, QuarkusSC2Transport.opponentTownHall(UNITS));
        assertEquals(0, QuarkusSC2Transport.opponentTownHall(UNITS.subList(0, 3)));
    }

    @Test
    void killsEverythingElseOfTheOpponentAndNothingOfOurs() {
        assertEquals(List.of(12L, 10L, 13L), QuarkusSC2Transport.opponentUnits(UNITS, 11));
    }

    @Test
    void aRecordersOwnKillCannotHitTheSparedTownHall() {
        var asked = Sc2Api.RequestDebug.newBuilder()
                .addDebug(Debug.DebugCommand.newBuilder().setKillUnit(Debug.DebugKillUnit.newBuilder().addTag(2).addTag(11)))
                .addDebug(Debug.DebugCommand.newBuilder().setGameState(Debug.DebugGameState.show_map)).build();
        var sent = QuarkusSC2Transport.sparing(asked, 11);
        assertEquals(List.of(2L), sent.getDebug(0).getKillUnit().getTagList());
        assertEquals(Debug.DebugGameState.show_map, sent.getDebug(1).getGameState());
    }

    @Test
    void aKillOfOnlyTheSparedTownHallIsNotSent() {
        var asked = Sc2Api.RequestDebug.newBuilder()
                .addDebug(Debug.DebugCommand.newBuilder().setKillUnit(Debug.DebugKillUnit.newBuilder().addTag(11))).build();
        assertEquals(0, QuarkusSC2Transport.sparing(asked, 11).getDebugCount());
    }
}
