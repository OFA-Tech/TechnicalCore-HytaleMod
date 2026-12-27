package net.ofatech.technicalcore.domain.pipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.machine.ItemMatch;

/**
 * What may pass a face. Without entries everything passes. An entry is an id, {@code #Family=Value} for an item tag or
 * {@code #Name} for a resource type. An entry may have an amount: a push face fills the block up to it, a pull face
 * leaves it behind. Amounts are in the units the pipe counts, such as millilitres.
 *
 * <p>A pulling face may also give each of its entries a set amount: the whole typed set is exported, or nothing is.
 * Positive set amounts on one pulling face are the lines of one set; the set totals at most {@link #MAX_SET_TOTAL}
 * items, and a larger total is refused. Blank or zero leaves the entry out of the set.
 */
public final class Filter {
    public static final int MAX_IDS = 9;

    public static final int MAX_AMOUNT = 1_000_000_000;

    /** The most items a set on one pulling face may total. */
    public static final int MAX_SET_TOTAL = 256;

    public static final Filter NONE = new Filter(List.of(), false, Map.of(), Map.of(), Map.of(), Map.of());

    private final List<String> ids;
    private final boolean allBut;
    /** Only the entries that have one. */
    private final Map<String, Integer> amounts;
    /** Only the entries that have one: the set amount of each entry on a pulling face. */
    private final Map<String, Integer> setAmounts;
    /** For a tag entry, the item it was chosen from, so a screen can offer that item's other tags. */
    private final Map<String, String> sources;
    /** For a content entry, its content kind, which gives the unit its amount is shown in. */
    private final Map<String, String> kinds;

    private Filter(
            List<String> ids,
            boolean allBut,
            Map<String, Integer> amounts,
            Map<String, Integer> setAmounts,
            Map<String, String> sources,
            Map<String, String> kinds) {
        ids = List.copyOf(ids);
        Guard.inRange(ids.size(), 0, MAX_IDS, "number of ids");
        ids.forEach(id -> Guard.notBlank(id, "id"));
        Map<String, Integer> kept = new HashMap<>(amounts);
        kept.keySet().retainAll(ids);
        kept.values().forEach(amount -> Guard.inRange(amount, 0, MAX_AMOUNT, "amount"));
        kept.values().removeIf(amount -> amount == 0);
        Map<String, Integer> keptSets = new HashMap<>(setAmounts);
        keptSets.keySet().retainAll(ids);
        keptSets.values().forEach(amount -> Guard.inRange(amount, 0, MAX_AMOUNT, "set amount"));
        keptSets.values().removeIf(amount -> amount == 0);
        long total = keptSets.values().stream().mapToLong(Integer::longValue).sum();
        Guard.inRange(total, 0, MAX_SET_TOTAL, "total set amount");
        this.ids = ids;
        this.allBut = allBut;
        this.amounts = Map.copyOf(kept);
        this.setAmounts = Map.copyOf(keptSets);
        this.sources = keptFor(ids, sources);
        this.kinds = keptFor(ids, kinds);
    }

    private static Map<String, String> keptFor(List<String> ids, Map<String, String> notes) {
        Map<String, String> kept = new HashMap<>(notes);
        kept.keySet().retainAll(ids);
        kept.values().forEach(note -> Guard.notBlank(note, "note"));
        return Map.copyOf(kept);
    }

    /**
     * @param allBut whether everything but the ids passes, instead of only the ids
     */
    public static Filter of(List<String> ids, boolean allBut) {
        return new Filter(ids, allBut, Map.of(), Map.of(), Map.of(), Map.of());
    }

    /** @return the set amount of the entry, 0 for none; "all but these" answers none for a saved set amount too */
    public int setAmount(String entry) {
        return allBut ? 0 : setAmounts.getOrDefault(entry, 0);
    }

    /** @return this filter with the set amount of an entry it has; 0 takes the set amount away */
    public Filter withSetAmount(String entry, int amount) {
        Guard.inRange(amount, 0, MAX_AMOUNT, "set amount");
        Map<String, Integer> more = new HashMap<>(setAmounts);
        more.put(entry, amount);
        return new Filter(ids, allBut, amounts, more, sources, kinds);
    }

    public List<String> ids() {
        return ids;
    }

    public boolean allBut() {
        return allBut;
    }

    public boolean accepts(String id) {
        return accepts(id::equals);
    }

    /** @param matches whether what is asked about is named by this entry */
    public boolean accepts(Predicate<String> matches) {
        return ids.isEmpty() || ids.stream().anyMatch(matches) != allBut;
    }

    /** @return whether a {@code #} entry names this item */
    public static boolean tagged(String entry, ItemMatch.Subject item) {
        int split = entry.indexOf('=');
        return entry.startsWith("#")
                && (split < 0
                        ? item.hasResourceType(entry.substring(1))
                        : item.hasTag(entry.substring(1, split), entry.substring(split + 1)));
    }

    /** @return the amount of the entry, 0 for none; "all but these" has none */
    public int amount(String entry) {
        return allBut ? 0 : amounts.getOrDefault(entry, 0);
    }

    /** @return this filter with the amount for an entry it has; 0 takes the amount away */
    public Filter withAmount(String entry, int amount) {
        Guard.inRange(amount, 0, MAX_AMOUNT, "amount");
        Map<String, Integer> more = new HashMap<>(amounts);
        more.put(entry, amount);
        return new Filter(ids, allBut, more, setAmounts, sources, kinds);
    }

    /** @return the item a tag entry was chosen from, if known */
    public Optional<String> source(String entry) {
        return Optional.ofNullable(sources.get(entry));
    }

    /** @return this filter remembering the item an entry it has was chosen from */
    public Filter withSource(String entry, String item) {
        Map<String, String> more = new HashMap<>(sources);
        more.put(entry, item);
        return new Filter(ids, allBut, amounts, setAmounts, more, kinds);
    }

    /** @return the content kind of an entry, if known */
    public Optional<String> kind(String entry) {
        return Optional.ofNullable(kinds.get(entry));
    }

    /** @return this filter knowing the content kind of an entry it has */
    public Filter withKind(String entry, String kind) {
        Map<String, String> more = new HashMap<>(kinds);
        more.put(entry, kind);
        return new Filter(ids, allBut, amounts, setAmounts, sources, more);
    }

    /** @return the same entries and amounts, with the switch set */
    public Filter withAllBut(boolean other) {
        return new Filter(ids, other, amounts, setAmounts, sources, kinds);
    }

    /** @return a filter that also has this id, or this one if it has it already or is full */
    public Filter with(String id) {
        if (ids.contains(id) || ids.size() == MAX_IDS) {
            return this;
        }
        List<String> more = new ArrayList<>(ids);
        more.add(id);
        return new Filter(more, allBut, amounts, setAmounts, sources, kinds);
    }

    public Filter without(String id) {
        return new Filter(
                ids.stream().filter(other -> !other.equals(id)).toList(), allBut, amounts, setAmounts, sources, kinds);
    }

    /** @return whether it asks for certain ids, so its face comes before the others */
    boolean names() {
        return !ids.isEmpty() && !allBut;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Filter type
                && type.ids.equals(ids)
                && type.allBut == allBut
                && type.amounts.equals(amounts)
                && type.setAmounts.equals(setAmounts)
                && type.sources.equals(sources)
                && type.kinds.equals(kinds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ids, allBut, amounts, setAmounts, sources, kinds);
    }

    @Override
    public String toString() {
        return "Filter" + List.of(ids, allBut, amounts, setAmounts, sources, kinds);
    }
}
