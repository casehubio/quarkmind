package io.quarkmind.sc2.real;

import SC2APIProtocol.Raw;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SC2's own order of our workers and of the patches of one base, loop by loop, which the unit set of the client library does not keep, and
 * what is left in each patch. Same form as the recorders of the taken dock write it ({@code patchObservations}). Off unless asked for.
 *
 * <ul>
 * <li>{@code -Dstarcraft.sc2.list-order=true} record it (#925)</li>
 * <li>{@code -Dstarcraft.sc2.list-all-until=600} with it: before that loop also the whole list, every unit SC2 names ({@code everyUnit}), and
 *     type, side and place of each when it first shows ({@code firstSeen}) (#857)</li>
 * </ul>
 */
final class ListOrder {

    private static final Set<Integer> WORKERS = Set.of(84, 45, 104);   // probe, SCV, drone

    private final QuarkusSC2Transport       transport;
    private final List<Map<String, Object>> rows = new ArrayList<>();
    private final Set<Long>                 seen = new HashSet<>();

    ListOrder(QuarkusSC2Transport transport) {this.transport = transport;}

    /** Asks SC2 for the raw list of this loop; the game does not go on by that. */
    void look(int gameLoop, Collection<Long> patches) throws InterruptedException {
        if (!Boolean.getBoolean("starcraft.sc2.list-order")) {return;}
        var order     = new ArrayList<Long>();
        var minerals  = new LinkedHashMap<Long, Integer>();
        var everyUnit = new ArrayList<Long>();
        var firstSeen = new LinkedHashMap<Long, String>();
        for (var u : transport.requestObservation().getObservation().getRawData().getUnitsList()) {
            everyUnit.add(u.getTag());
            if (seen.add(u.getTag())) {firstSeen.put(u.getTag(), u.getUnitType() + " " + u.getAlliance() + " " + u.getPos().getX() + " " + u.getPos().getY());}
            if (patches.contains(u.getTag())) {
                minerals.put(u.getTag(), u.getMineralContents());
                order.add(u.getTag());
            } else if (u.getAlliance() == Raw.Alliance.Self && WORKERS.contains(u.getUnitType())) {order.add(u.getTag());}
        }
        var row = new LinkedHashMap<String, Object>();
        row.put("gameLoop", gameLoop);
        row.put("minerals", minerals);
        row.put("rawOrder", order);
        if (gameLoop < Integer.getInteger("starcraft.sc2.list-all-until", 0)) {
            row.put("everyUnit", everyUnit);
            if (!firstSeen.isEmpty()) {row.put("firstSeen", firstSeen);}
        }
        rows.add(row);
    }

    /** The recording with the list in it, if one was asked for. */
    LinkedHashMap<String, Object> addTo(Map<String, ?> recording) {
        var out = new LinkedHashMap<String, Object>(recording);
        if (!rows.isEmpty()) {out.put("patchObservations", rows);}
        return out;
    }
}
