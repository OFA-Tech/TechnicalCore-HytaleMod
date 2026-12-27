package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.Spread;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/** What the pipe screen decides, without the game. */
final class FilterEdit {

    private FilterEdit() {}

    /** @return whether the entry editor has something to show */
    static boolean entryOpen(PipeFace setting, String entry) {
        return setting != null && filters(setting) && setting.filter().ids().contains(entry);
    }

    /** @return whether the face moves things, so that a filter means something */
    static boolean filters(PipeFace setting) {
        return setting.mode() == FaceMode.PULL || setting.mode() == FaceMode.PUSH;
    }

    /** @return whether there are entries to show, and to switch between "only" and "all but" */
    static boolean hasEntries(PipeFace setting) {
        return filters(setting) && !setting.filter().ids().isEmpty();
    }

    /** @return the name of an entry's slot, or null to leave the item's own */
    static String label(String id, int amount, long perUnit) {
        if (amount > 0) {
            return id + " (" + Contents.shown(amount, perUnit) + ")";
        }
        return id.startsWith("#") ? id : null;
    }

    /** @return the full bucket of a liquid, or the id itself */
    static String shownAs(String id, List<Bucket> buckets) {
        return buckets.stream()
                .filter(bucket -> bucket.liquid().equals(id))
                .map(Bucket::full)
                .findFirst()
                .orElse(id);
    }

    /** @return whether the click is for the chosen entry and the face no longer has it */
    static boolean gone(String action, Filter filter, String entry) {
        return forEntry(action) && !filter.ids().contains(entry);
    }

    static boolean forEntry(String action) {
        return action.startsWith("Entry") || action.equals("SetAmount") || action.equals("SetSetAmount");
    }

    /** @return what is now in the place the chosen entry had */
    static String following(Filter before, Filter after, String chosen) {
        return after.ids().get(before.ids().indexOf(chosen));
    }

    /** @return the entry in that place, or null; the client may send any number */
    static String entryAt(Filter filter, Integer slot) {
        return slot != null && slot >= 0 && slot < filter.ids().size()
                ? filter.ids().get(slot)
                : null;
    }

    /**
     * @param entry the chosen entry, for the buttons that work on it
     * @param held the id of the item in the player's hand, or null for none
     * @param liquidIn the liquid of a full bucket, or the id it was given
     * @param choices what the chosen entry can turn into
     * @return the face after a click
     */
    static Result<PipeFace> changed(
            PipeFace seen,
            String action,
            String entry,
            Integer slot,
            String typed,
            Supplier<String> held,
            UnaryOperator<String> liquidIn,
            Supplier<List<String>> choices,
            Function<String, Optional<ContentKind>> kinds) {
        Filter filter = seen.filter();
        return switch (action) {
            case "Mode" -> Result.success(seen.next());
            case "Up" -> Result.success(seen.withPriority(Math.min(PipeFace.MAX_PRIORITY, seen.priority() + 1)));
            case "Down" -> Result.success(seen.withPriority(Math.max(-PipeFace.MAX_PRIORITY, seen.priority() - 1)));
            case "Spread" -> {
                Spread[] all = Spread.values();
                yield Result.success(seen.withSpread(all[(seen.spread().ordinal() + 1) % all.length]));
            }
            case "EntryKind" -> Result.success(seen.withFilter(next(filter, entry, choices.get())));
            case "EntryRemove" -> Result.success(seen.withFilter(filter.without(entry)));
            case "SetAmount" -> {
                OptionalInt amount = amount(typed, perUnit(filter, entry, kinds));
                yield amount.isPresent()
                        ? Result.success(seen.withFilter(filter.withAmount(entry, amount.getAsInt())))
                        : Result.failure(Error.conflict("Machine.NotAnAmount", "This is not an amount"));
            }
            case "SetSetAmount" -> {
                OptionalInt amount = amount(typed, perUnit(filter, entry, kinds));
                if (amount.isEmpty()) {
                    yield Result.failure(Error.conflict("Machine.NotAnAmount", "This is not an amount"));
                }
                try {
                    yield Result.success(seen.withFilter(filter.withSetAmount(entry, amount.getAsInt())));
                } catch (DomainException e) {
                    // A set total above MAX_SET_TOTAL is refused, the old value stays and nothing throws.
                    yield Result.failure(Error.conflict("Machine.SetTooMuch", "A set holds at most 256 items"));
                }
            }
            case "AllBut" -> Result.success(seen.withFilter(filter.withAllBut(!filter.allBut())));
            case "Remove" -> {
                String gone = entryAt(filter, slot);
                yield Result.success(gone == null ? seen : seen.withFilter(filter.without(gone)));
            }
            case "AddHeld" -> {
                String item = held.get();
                if (item == null) {
                    yield Result.failure(Error.conflict("Machine.EmptyHand", "You hold no item"));
                }
                String id = liquidIn.apply(item);
                Filter more = filter.with(id);
                yield more.ids().contains(id)
                        // A full bucket stands for its liquid.
                        ? Result.success(
                                seen.withFilter(id.equals(item) ? more : more.withKind(id, ContentKind.LIQUIDS)))
                        : Result.failure(Error.conflict("Machine.FilterFull", "This filter is full"));
            }
            default -> Result.success(seen);
        };
    }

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
            result = result.withSetAmount(turned, only.setAmount(id));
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
