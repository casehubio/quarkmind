package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.unit.Alliance;
import com.github.ocraft.s2client.protocol.unit.Unit;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What a recorder sees of the enemy, loop by loop. {@link QuarkusSC2Transport} kills everything but one town hall on every
 * loop. SC2 carries a kill out one loop later: a probe trained by the loop 290 is seen on 290 and 291 and then gone. That does
 * not change our workers' ways (check-recordings.py: launches against different races are equal on every loop). A unit seen for
 * longer was not killed: then the recording has a live enemy and is no evidence (hard gate in CLAUDE.md).
 */
class EnemyWatch {

    private static final Set<String> TOWN_HALLS = Set.of("PROTOSS_NEXUS", "TERRAN_COMMAND_CENTER", "ZERG_HATCHERY");

    private record Seen(String type, int first, int last) {}

    private final Map<Long, Seen> units = new LinkedHashMap<>();

    /** To be called on every loop of the recording, with all units SC2 shows. */
    void look(int loop, Collection<Unit> all) {
        for (Unit u : all) {
            if (u.getAlliance() == Alliance.ENEMY) {see(loop, u.getTag().getValue(), u.getType().toString());}
        }
    }

    void see(int loop, long tag, String type) {
        units.merge(tag, new Seen(type, loop, loop), (a, b) -> new Seen(b.type(), a.first(), loop));
    }

    Set<String> types() {
        var types = new TreeSet<String>();
        units.values().forEach(s -> types.add(s.type()));
        return types;
    }

    /** The units that were killed: type, first and last loop on which each was seen. */
    List<List<Object>> killed() {
        return units.values().stream().filter(s -> !stayed(s)).map(s -> List.<Object>of(s.type(), s.first(), s.last())).toList();
    }

    private static boolean stayed(Seen s) {return s.last() > s.first() + 1;}

    /** Null when nothing but one town hall was there for longer than a kill takes, else what was. */
    String alive() {
        var stayed = units.values().stream().filter(EnemyWatch::stayed).toList();
        if (stayed.isEmpty()) {return "no enemy town hall was seen: was the map revealed, was every loop watched?";}
        if (stayed.size() == 1 && TOWN_HALLS.contains(stayed.get(0).type())) {return null;}
        return stayed.toString();
    }
}
