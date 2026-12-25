package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;

/** What machines and their pipes both ask of the listed recipes, so pipes bring nothing a machine will never use. */
public final class ListedRecipes {

    private ListedRecipes() {}

    /** @return whether the machine has a tank, big enough with every upgrade, for each liquid or gas of the recipe */
    static boolean hasTanksFor(MachineType machine, RecipeType type) {
        return fit(machine, true, type.used()) && fit(machine, false, type.made());
    }

    private static boolean fit(MachineType machine, boolean input, List<ContentAmount> contents) {
        Map<List<String>, Long> totals = contents.stream()
                .collect(Collectors.groupingBy(
                        each -> List.of(each.kind(), each.content()), Collectors.summingLong(ContentAmount::amount)));
        return totals.entrySet().stream().allMatch(total -> {
            String kind = total.getKey().getFirst();
            List<MachineType.TankSlot> tanks = machine.tanks().stream()
                    .filter(tank -> tank.input() == input && tank.kind().equals(kind))
                    .toList();
            return totals.keySet().stream()
                                    .filter(key -> key.getFirst().equals(kind))
                                    .count()
                            <= tanks.size()
                    // Upgrades make a tank at most ten times as large.
                    && tanks.stream().anyMatch(tank -> (total.getValue() + 9) / 10 <= tank.capacity());
        });
    }

    /** @return the items one job can make, or null if a result has no item */
    static <S> List<S> results(RecipeType type, BlockHost<S> host) {
        List<S> results = type.results().stream()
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
            AddonLists lists, MachineType machine, BiPredicate<ItemMatch, S> matches, BlockHost<S> host) {
        return lists.recipes().all().entrySet().stream()
                .filter(listed ->
                        listed.getValue().bench().equals(machine.bench()) && hasTanksFor(machine, listed.getValue()))
                .map(listed -> new PipeRecipes.Candidate<S>(AddonLists.RECIPES, listed.getKey(), () -> {
                    RecipeType type = listed.getValue();
                    return results(type, host) == null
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
