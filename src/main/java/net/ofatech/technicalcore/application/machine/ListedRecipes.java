package net.ofatech.technicalcore.application.machine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/** What machines and their pipes both ask of the listed recipes, so pipes bring nothing a machine will never use. */
public final class ListedRecipes {

    private ListedRecipes() {}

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

    /** @return whether a listed recipe this machine can run through pipes takes the offered item */
    public static <S> boolean pipeBrings(
            AddonLists lists,
            MachineType machine,
            S offered,
            int inputs,
            BiPredicate<ItemMatch, S> matches,
            BlockHost<S> host,
            ItemStacks<S> items) {
        for (var listed : lists.recipes().all().entrySet()) {
            RecipeType type = listed.getValue();
            if (!type.bench().equals(machine.bench())) {
                continue;
            }
            try {
                if (results(type, host) == null
                        || type.ingredients().stream()
                                .noneMatch(ingredient -> matches.test(ingredient.what(), offered))) {
                    continue;
                }
                if (fitsPipes(type, offered, inputs, matches, host, items)) {
                    return true;
                }
                lists.warnOnce(
                        listed.getKey(),
                        "Recipe " + listed.getKey() + " cannot run through pipes: it needs more input slots, or more "
                                + "of one item than a stack holds. Players can still fill the slots by hand");
            } catch (RuntimeException | Error e) {
                skip(lists, listed.getKey(), e);
            }
        }
        return false;
    }

    static void skip(AddonLists lists, String id, Throwable e) {
        RuleCalls.rethrowIfTheMachines(e);
        lists.warnOnce(id, "Skipped recipe " + id + ": " + e.getMessage());
    }

    /** A pipe gives one input slot to each item. */
    private static <S> boolean fitsPipes(
            RecipeType type,
            S offered,
            int inputs,
            BiPredicate<ItemMatch, S> matches,
            BlockHost<S> host,
            ItemStacks<S> items) {
        Map<ItemMatch, Integer> needs = new HashMap<>();
        type.ingredients().forEach(ingredient -> needs.merge(ingredient.what(), ingredient.count(), Integer::sum));
        if (needs.size() > inputs) {
            return false;
        }
        return needs.entrySet().stream().allMatch(need -> {
            ItemMatch what = need.getKey();
            S stack = what.by() == ItemMatch.By.ITEM
                    ? host.stack(what.name(), 1)
                    : matches.test(what, offered) ? offered : null;
            // shortcut: which item will fill a broad ingredient the pipe did not offer is unknown, so it passes
            return stack == null ? what.by() != ItemMatch.By.ITEM : need.getValue() <= items.maxCount(stack);
        });
    }
}
