package net.ofatech.technicalcore.domain.pipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.ofatech.technicalcore.domain.guard.Guard;

/** What may pass a face. Without ids everything passes. */
public final class Filter {
    public static final int MAX_IDS = 9;

    public static final Filter NONE = new Filter(List.of(), false);

    private final List<String> ids;
    private final boolean allBut;

    private Filter(List<String> ids, boolean allBut) {
        ids = List.copyOf(ids);
        Guard.inRange(ids.size(), 0, MAX_IDS, "number of ids");
        ids.forEach(id -> Guard.notBlank(id, "id"));
        this.ids = ids;
        this.allBut = allBut;
    }

    /**
     * @param allBut whether everything but the ids passes, instead of only the ids
     */
    public static Filter of(List<String> ids, boolean allBut) {
        return new Filter(ids, allBut);
    }

    public List<String> ids() {
        return ids;
    }

    public boolean allBut() {
        return allBut;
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

    @Override
    public boolean equals(Object other) {
        return other instanceof Filter type && type.ids.equals(ids) && type.allBut == allBut;
    }

    @Override
    public int hashCode() {
        return Objects.hash(ids, allBut);
    }

    @Override
    public String toString() {
        return "Filter" + List.of(ids, allBut);
    }
}
