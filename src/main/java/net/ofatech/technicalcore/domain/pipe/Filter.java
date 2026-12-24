package net.ofatech.technicalcore.domain.pipe;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * What may pass a face. Without ids everything passes.
 *
 * @param allBut whether everything but the ids passes, instead of only the ids
 */
public record Filter(List<String> ids, boolean allBut) {

    public static final int MAX_IDS = 9;

    public static final Filter NONE = new Filter(List.of(), false);

    public Filter {
        ids = List.copyOf(ids);
        Guard.inRange(ids.size(), 0, MAX_IDS, "number of ids");
        ids.forEach(id -> Guard.notBlank(id, "id"));
    }

    public boolean accepts(String id) {
        return ids.isEmpty() || ids.contains(id) != allBut;
    }

    /** @return whether it asks for certain ids, so its face comes before the others */
    boolean names() {
        return !ids.isEmpty() && !allBut;
    }
}
