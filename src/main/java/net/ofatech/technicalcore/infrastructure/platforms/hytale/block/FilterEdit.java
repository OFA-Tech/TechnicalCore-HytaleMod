package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.Filter;

/** What the pipe screen does to one filter entry. */
final class FilterEdit {

    private FilterEdit() {}

    /** @return the entries that can stand for this item: itself, then its tags and resource types */
    static List<String> choices(String item, Map<String, String[]> tags, List<String> resourceTypes) {
        List<String> choices = new ArrayList<>();
        choices.add(item);
        tags.keySet().stream().sorted().forEach(key -> {
            for (String value : tags.get(key)) {
                choices.add("#" + key + "=" + value);
            }
        });
        resourceTypes.forEach(type -> choices.add("#" + type));
        return choices;
    }

    /** @return the filter with the entry turned into the next choice it does not have yet */
    static Filter next(Filter filter, String entry, List<String> choices) {
        for (int step = 1; step < choices.size(); step++) {
            String choice = choices.get((choices.indexOf(entry) + step) % choices.size());
            if (!filter.ids().contains(choice)) {
                Filter turned = replaced(filter, entry, choice);
                // The first choice is the item itself; a tag remembers it.
                return choice.startsWith("#") ? turned.withSource(choice, choices.getFirst()) : turned;
            }
        }
        return filter;
    }

    private static Filter replaced(Filter filter, String entry, String choice) {
        // Without the switch, because "all but these" answers no amounts.
        Filter only = filter.withAllBut(false);
        Filter result = Filter.of(
                only.ids().stream().map(id -> id.equals(entry) ? choice : id).toList(), false);
        for (String id : only.ids()) {
            String turned = id.equals(entry) ? choice : id;
            result = result.withAmount(turned, only.amount(id));
            if (!id.equals(entry)) {
                result = only.source(id).map(source(result, turned)).orElse(result);
                result = only.kind(id).map(kind(result, turned)).orElse(result);
            }
        }
        return result.withAllBut(filter.allBut());
    }

    private static Function<String, Filter> source(Filter filter, String entry) {
        return item -> filter.withSource(entry, item);
    }

    private static Function<String, Filter> kind(Filter filter, String entry) {
        return kind -> filter.withKind(entry, kind);
    }

    /** @return how many counted units make one shown unit of the entry's amount */
    static long perUnit(Filter filter, String entry, Function<String, Optional<ContentKind>> kinds) {
        return filter.kind(entry).flatMap(kinds).map(ContentKind::perUnit).orElse(1L);
    }

    /**
     * @param typed what the player typed, in shown units; nothing means no amount
     * @return the amount in counted units, or empty if the text is no amount
     */
    static OptionalInt amount(String typed, long perUnit) {
        if (typed == null || typed.length() > 20) {
            return OptionalInt.empty();
        }
        if (typed.isBlank()) {
            return OptionalInt.of(0);
        }
        try {
            BigDecimal counted = new BigDecimal(typed.strip().replace(',', '.')).multiply(BigDecimal.valueOf(perUnit));
            // Compared first: turning 1e999999999 into a whole number would take for ever.
            if (counted.signum() < 0 || counted.compareTo(BigDecimal.valueOf(Filter.MAX_AMOUNT)) > 0) {
                return OptionalInt.empty();
            }
            return OptionalInt.of(counted.intValueExact());
        } catch (ArithmeticException | NumberFormatException e) {
            return OptionalInt.empty();
        }
    }
}
