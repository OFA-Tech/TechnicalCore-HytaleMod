package net.ofatech.technicalcore.application.machine;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;

/** What machines and their pipes both ask of the listed recipes, so pipes bring nothing a machine will never use. */
public final class ListedRecipes {

    private ListedRecipes() {}

    /** The most that upgrades can make of a tank. */
    static final long LARGEST_PERCENT = 1_000;

    /**
     * @param percent how large the tanks are
     * @return whether the empty tanks hold everything the recipe takes and everything it pours
     */
    static boolean hasTanksFor(MachineType machine, RecipeType type, long percent) {
        return takes(machine, type.used(), percent)
                && couldPour(
                        machine,
                        type.made().stream()
                                .map(made -> new MachineTanks.Output(
                                        made.kind(), new TankData(made.content(), made.amount())))
                                .toList(),
                        percent);
    }

    static long capacity(MachineType.TankSlot slot, long percent) {
        return Math.clamp(slot.capacity() * percent / 100, 1, TankData.MOST);
    }

    static boolean couldPour(MachineType machine, List<MachineTanks.Output> made, long percent) {
        List<Tank> out = machine.tanks().stream()
                .filter(slot -> !slot.input())
                .map(slot -> new Tank(slot.kind(), capacity(slot, percent), TankData.EMPTY))
                .toList();
        return new MachineTanks(List.of(), out, content -> 0).couldHold(made);
    }

    /** One input tank for each content: the largest need goes to the largest tank of its kind. */
    private static boolean takes(MachineType machine, List<ContentAmount> used, long percent) {
        Map<List<String>, Long> totals = used.stream()
                .collect(Collectors.groupingBy(
                        each -> List.of(each.kind(), each.content()), Collectors.summingLong(ContentAmount::amount)));
        return totals.keySet().stream().map(List::getFirst).distinct().allMatch(kind -> {
            List<Long> wanted = totals.entrySet().stream()
                    .filter(total -> total.getKey().getFirst().equals(kind))
                    .map(Map.Entry::getValue)
                    .sorted(Comparator.reverseOrder())
                    .toList();
            List<Long> tanks = machine.tanks().stream()
                    .filter(slot -> slot.input() && slot.kind().equals(kind))
                    .map(slot -> capacity(slot, percent))
                    .sorted(Comparator.reverseOrder())
                    .toList();
            return wanted.size() <= tanks.size()
                    && IntStream.range(0, wanted.size()).allMatch(i -> wanted.get(i) <= tanks.get(i));
        });
    }

    /** @return the items one job can make, or null if a result has no item */
    static <S> List<S> results(RecipeType type, BlockHost<S> host) {
        return results(type.results(), host);
    }

    /** @return the items, or null if one has none */
    static <S> List<S> results(List<RecipeType.Result> wanted, BlockHost<S> host) {
        List<S> results = wanted.stream()
                .map(result -> {
                    ItemMatch what = result.what();
                    String item = what.by() == ItemMatch.By.ITEM
                            ? what.name()
                            : host.preferred(what.name(), what.form()).orElse(null);
                    return item == null ? null : host.stack(item, result.count());
                })
                .toList();
        return results.stream().anyMatch(Objects::isNull) ? null : results;
    }

    public static <S> List<PipeRecipes.Candidate<S>> candidates(
            AddonLists lists,
            MachineType machine,
            BiPredicate<ItemMatch, S> matches,
            BlockHost<S> host,
            BlockHost.Tanks tanks,
            Predicate<List<S>> couldFit) {
        return lists.runnableRecipes().entrySet().stream()
                .filter(listed -> listed.getValue().bench().equals(machine.bench())
                        && !tanks.refused().contains(listed.getKey())
                        && hasTanksFor(machine, listed.getValue(), tanks.percent()))
                .map(listed -> new PipeRecipes.Candidate<S>(AddonLists.RECIPES, listed.getKey(), () -> {
                    RecipeType type = listed.getValue();
                    List<S> results = results(type, host);
                    return results == null || !couldFit.test(results)
                            ? null
                            : type.ingredients().stream()
                                    .map(ingredient -> need(ingredient, matches, host))
                                    .toList();
                }))
                .toList();
    }

    private static <S> PipeRecipes.Need<S> need(
            RecipeType.Ingredient ingredient, BiPredicate<ItemMatch, S> matches, BlockHost<S> host) {
        ItemMatch what = ingredient.what();
        String item = null;
        ItemMatch kind = what;
        if (what.by() == ItemMatch.By.ITEM) {
            item = what.name();
        } else if (what.by() == ItemMatch.By.MATERIAL) {
            item = host.preferred(what.name(), what.form()).orElse(null);
            // A material matches in any case, so these name the same kind.
            kind = ItemMatch.material(
                    what.name().toLowerCase(Locale.ROOT), what.form().toLowerCase(Locale.ROOT));
        }
        return new PipeRecipes.Need<>(
                kind,
                stack -> matches.test(what, stack),
                item == null ? null : host.stack(item, 1),
                ingredient.count(),
                what.by() == ItemMatch.By.ITEM);
    }
}
