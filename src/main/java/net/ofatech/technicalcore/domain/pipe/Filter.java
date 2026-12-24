package net.ofatech.technicalcore.domain.pipe;

import java.util.ArrayList;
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

    /** @return a filter that also has this id, or this one if it has it already or is full */
    public Filter with(String id) {
        if (ids.contains(id) || ids.size() == MAX_IDS) {
            return this;
        }
        List<String> more = new ArrayList<>(ids);
        more.add(id);
        return new Filter(more, allBut);
    }

    public Filter without(String id) {
        return new Filter(ids.stream().filter(other -> !other.equals(id)).toList(), allBut);
    }

    /** @return whether it asks for certain ids, so its face comes before the others */
    boolean names() {
        return !ids.isEmpty() && !allBut;
    }
}
