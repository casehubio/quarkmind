package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * When a patch was mined, for recordings whose rows have gaps. The {@code sweep-*} files keep rows only round each arrival, so most
 * harvests end where no row shows it.
 */
final class RecordedHarvests {

    /** The cargo shows 46 loops after landing (physics doc §0, held by decision-facts.py). */
    private static final int LANDING_TO_CARGO = 46;

    private record Harvest(long patch, int cargoLoop) {}

    private final List<Harvest> byHolders = new ArrayList<>();

    RecordedHarvests(final JsonNode recording) {
        for (JsonNode trial : recording.path("trials")) {
            for (JsonNode holder : trial.path("holders")) {
                int landed = holder.path("arriveLoop").asInt(-1);
                if (landed >= 0) {byHolders.add(new Harvest(holder.get("patchTag").asLong(), landed + LANDING_TO_CARGO));}
            }
        }
    }

    /** The last loop, not after {@code loop}, on which a holder had its cargo out of this patch. Empty when no holder mined it. */
    OptionalInt lastByAHolder(final long patch, final int loop) {
        return byHolders.stream().filter(h -> h.patch == patch && h.cargoLoop <= loop).mapToInt(Harvest::cargoLoop).max();
    }

    /**
     * The loop on which a worker had its cargo. Only right for one that landed at a free patch, on a row that was recorded: one that
     * waited has its cargo 46 loops after the miner before it. So it is for all 96 harvests in the {@code sweep-*} files that end
     * between two rows; look again before reading other files with gaps.
     *
     * @param firstRowWithCargo the first row that shows it
     * @param rowBefore         the loop of the row before that one
     * @param landed            the loop on which the worker landed at the patch, null when no row shows it
     */
    static int cargoLoop(final int firstRowWithCargo, final int rowBefore, final Integer landed) {
        boolean endedBetweenRows = firstRowWithCargo > rowBefore + 1;
        return endedBetweenRows && landed != null ? landed + LANDING_TO_CARGO : firstRowWithCargo;
    }
}
