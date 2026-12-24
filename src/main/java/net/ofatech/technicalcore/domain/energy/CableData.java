package net.ofatech.technicalcore.domain.energy;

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
 */
public record CableData(long share, Set<Face> closed) {

    public static final SaveFormat<CableData> FORMAT = new SaveFormat<>(
            cable -> Map.of(
                    "Energy",
                    cable.share,
                    "Closed",
                    cable.closed.stream().map(Face::name).sorted().toList()),
            values -> new CableData(
                    ((Number) values.get("Energy")).longValue(),
                    ((List<?>) values.get("Closed"))
                            .stream().map(face -> Face.valueOf((String) face)).collect(Collectors.toSet())),
            List.of());

    public CableData {
        closed = Set.copyOf(closed);
        if (share < 0) {
            throw new DomainException("A cable cannot hold " + share + " joules");
        }
    }
}
