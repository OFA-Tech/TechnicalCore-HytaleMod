package net.ofatech.technicalcore.domain.energy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.save.SaveFormat;

/**
 * What a cable saves.
 *
 * @param share its part of the energy in the line, in joules
 * @param closed the faces a player closed
 * @param perDegree for a heat pipe the joules that made it one degree warmer when it was saved, otherwise 0
 */
public record CableData(long share, Set<Face> closed, long perDegree) {

    public static final SaveFormat<CableData> FORMAT = new SaveFormat<>(
            cable -> {
                Map<String, Object> values = new HashMap<>();
                values.put("Energy", cable.share);
                values.put(
                        "Closed", cable.closed.stream().map(Face::name).sorted().toList());
                if (cable.perDegree > 0) {
                    values.put("PerDegree", cable.perDegree);
                }
                return values;
            },
            values -> new CableData(
                    ((Number) values.get("Energy")).longValue(),
                    ((List<?>) values.get("Closed"))
                            .stream().map(face -> Face.valueOf((String) face)).collect(Collectors.toSet()),
                    values.get("PerDegree") instanceof Number perDegree ? perDegree.longValue() : 0),
            // Version 2 names the kind of power, which an older jar would take for electricity.
            List.of(java.util.function.UnaryOperator.identity()));

    public CableData(long share, Set<Face> closed) {
        this(share, closed, 0);
    }

    /**
     * @param cable the block as it is now
     * @return the energy it may start with: a pipe is never hotter than when it was saved, and heat does not turn into
     *     another kind of power when the block changed its kind
     */
    public long shareIn(Cable cable, boolean heat) {
        if (heat != perDegree > 0) {
            return 0;
        }
        return heat && cable.capacity() < perDegree ? Shares.multiplyDivide(share, cable.capacity(), perDegree) : share;
    }

    public CableData {
        closed = Set.copyOf(closed);
        if (share < 0) {
            throw new DomainException("A cable cannot hold " + share + " joules");
        }
    }
}
