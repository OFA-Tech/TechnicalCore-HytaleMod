package net.ofatech.technicalcore.domain.machine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Finds recipes that make metal from nothing. A bar and a crushed ore are worth one bar, and an ore two, because the
 * crusher doubles it. Any other item costs what its cheapest recipe puts into it, and an item with no recipe is free.
 */
public final class MetalLoops {

    private static final Pattern METAL =
            Pattern.compile("Ingredient_Bar_(\\w+)|Ore_([A-Za-z]+)|TechnicalCore_Crushed_(\\w+)_Ore");

    /** Hytale's recipe that would turn one copper bar into two once the crusher doubles ore. */
    public static final String SICKLE = "Salvage_Tool_Sickle_Copper";

    public static final String SICKLE_ORE = "Ore_Copper";

    private MetalLoops() {}

    /** @param item an item id, or {@code #} and a resource type */
    public record Part(String item, double count) {}

    /** @param salvage it takes an item apart, so it says nothing about what that item's parts cost */
    public record Entry(String id, List<Part> in, List<Part> out, boolean salvage) {}

    /**
     * @param resources which items each resource type stands for
     * @return the ids of the recipes that give more of a metal than what they take is worth, sorted
     */
    public static Set<String> find(List<Entry> recipes, Map<String, Set<String>> resources) {
        Set<String> metals = new TreeSet<>();
        for (Entry recipe : recipes) {
            for (Part part : recipe.out()) {
                String metal = metal(part.item());
                if (metal != null) {
                    metals.add(metal);
                }
            }
        }
        Set<String> found = new TreeSet<>();
        for (String metal : metals) {
            Map<String, Double> costs = costs(recipes, resources, metal);
            for (Entry recipe : recipes) {
                double taken = cost(recipe.in(), costs, resources);
                double given = 0;
                for (Part part : recipe.out()) {
                    given += part.count() * worth(part.item(), metal);
                }
                // What takes no metal is a source of it, not a loop.
                if (taken > 0 && given > taken + 1e-9) {
                    found.add(recipe.id());
                }
            }
        }
        return found;
    }

    private static String metal(String item) {
        var match = METAL.matcher(item);
        if (!match.matches()) {
            return null;
        }
        return match.group(1) != null ? match.group(1) : match.group(2) != null ? match.group(2) : match.group(3);
    }

    private static double worth(String item, String metal) {
        if (!metal.equals(metal(item))) {
            return 0;
        }
        return item.startsWith("Ore_") ? 2 : 1;
    }

    private static Map<String, Double> costs(List<Entry> recipes, Map<String, Set<String>> resources, String metal) {
        Map<String, Double> costs = new HashMap<>();
        List<Entry> others = new ArrayList<>();
        for (Entry recipe : recipes) {
            boolean other = false;
            for (Part part : recipe.out()) {
                if (worth(part.item(), metal) > 0) {
                    costs.put(part.item(), worth(part.item(), metal));
                } else {
                    if (!recipe.salvage()) {
                        costs.put(part.item(), Double.POSITIVE_INFINITY);
                        other = true;
                    }
                }
            }
            for (Part part : recipe.in()) {
                if (worth(part.item(), metal) > 0) {
                    costs.put(part.item(), worth(part.item(), metal));
                }
            }
            if (other) {
                others.add(recipe);
            }
        }
        // shortcut: stops after 100 rounds; only a chain of recipes longer than that would be priced too high.
        boolean changed = true;
        for (int round = 0; changed && round < 100; round++) {
            changed = false;
            for (Entry recipe : others) {
                double taken = cost(recipe.in(), costs, resources);
                for (Part part : recipe.out()) {
                    if (worth(part.item(), metal) == 0 && taken / part.count() < costs.get(part.item()) - 1e-9) {
                        costs.put(part.item(), taken / part.count());
                        changed = true;
                    }
                }
            }
        }
        return costs;
    }

    private static double cost(List<Part> parts, Map<String, Double> costs, Map<String, Set<String>> resources) {
        double sum = 0;
        for (Part part : parts) {
            double each = part.item().startsWith("#")
                    ? resources.getOrDefault(part.item().substring(1), Set.of()).stream()
                            .mapToDouble(item -> costs.getOrDefault(item, 0.0))
                            .min()
                            .orElse(0)
                    : costs.getOrDefault(part.item(), 0.0);
            sum += part.count() * each;
        }
        // Infinite when an item on the way has no price yet, or none at all.
        return sum;
    }
}
