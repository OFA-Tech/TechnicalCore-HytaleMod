package net.ofatech.technicalcore.infrastructure.platforms.hytale.recipe;

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent;
import com.hypixel.hytale.assetstore.map.DefaultAssetMap;
import com.hypixel.hytale.event.EventRegistry;
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.event.events.BootEvent;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.MetalLoops;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** Keeps ore doubling from looping: takes the ore out of the copper sickle's salvage and warns of other loops. */
public final class HytaleRecipes {

    private final AddonLists lists;
    private final Log log;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private volatile boolean booted;

    public HytaleRecipes(AddonLists lists, Log log) {
        this.lists = lists;
        this.log = log;
    }

    public void register(EventRegistry events) {
        events.register(LoadedAssetsEvent.class, CraftingRecipe.class, this::loaded);
        events.register(BootEvent.class, (BootEvent event) -> {
            booted = true;
            changed();
        });
    }

    private void loaded(LoadedAssetsEvent<String, CraftingRecipe, DefaultAssetMap<String, CraftingRecipe>> event) {
        changed();
    }

    private void changed() {
        // A later Hytale may change these classes, which must not stop the mod.
        try {
            closeSickle();
            // Before boot not all recipes are there, so a warning could be wrong.
            if (booted) {
                warnOfLoops();
            }
        } catch (RuntimeException | LinkageError e) {
            log.error("Could not check the recipes for loops that make metal", e);
        }
    }

    private void closeSickle() {
        var map = CraftingRecipe.getAssetMap();
        CraftingRecipe recipe = map.getAsset(MetalLoops.SICKLE);
        if (recipe == null) {
            return;
        }
        withoutOre(recipe).ifPresent(changed -> {
            String pack = map.getAssetPack(MetalLoops.SICKLE);
            if (changed.getOutputs().length == 0) {
                CraftingRecipe.getAssetStore().removeAssets(List.of(MetalLoops.SICKLE));
            } else {
                // Its own pack, so that a later load of the same pack is seen and changed again.
                CraftingRecipe.getAssetStore().loadAssets(pack, List.of(changed));
            }
        });
    }

    /** @return the recipe without the ore, or empty when it gives none */
    static Optional<CraftingRecipe> withoutOre(CraftingRecipe recipe) {
        MaterialQuantity[] outputs = Arrays.stream(recipe.getOutputs())
                .filter(output -> !MetalLoops.SICKLE_ORE.equals(output.getItemId()))
                .toArray(MaterialQuantity[]::new);
        MaterialQuantity primary = recipe.getPrimaryOutput();
        boolean primaryIsOre = primary != null && MetalLoops.SICKLE_ORE.equals(primary.getItemId());
        if (outputs.length == recipe.getOutputs().length && !primaryIsOre) {
            return Optional.empty();
        }
        if (primaryIsOre) {
            primary = outputs.length == 0 ? null : outputs[0];
        }
        return Optional.of(new Changed(recipe, primary, outputs));
    }

    /** Hytale gives no way to set the id of a recipe made in code. */
    private static final class Changed extends CraftingRecipe {

        private Changed(CraftingRecipe from, MaterialQuantity primary, MaterialQuantity[] outputs) {
            super(
                    from.getInput(),
                    primary,
                    outputs,
                    primary == null ? 1 : primary.getQuantity(),
                    from.getBenchRequirement(),
                    from.getTimeSeconds(),
                    from.isKnowledgeRequired(),
                    from.getRequiredMemoriesLevel());
            id = from.getId();
        }
    }

    private void warnOfLoops() {
        List<MetalLoops.Entry> entries = new ArrayList<>();
        CraftingRecipe.getAssetMap().getAssetMap().values().forEach(recipe -> entries.add(entry(recipe)));
        lists.recipes().all().forEach((id, recipe) -> entries.add(entry(id, recipe)));
        Map<String, Set<String>> resources = new HashMap<>();
        for (Item item : Item.getAssetMap().getAssetMap().values()) {
            if (item.getResourceTypes() != null) {
                for (var type : item.getResourceTypes()) {
                    resources
                            .computeIfAbsent(type.id, key -> ConcurrentHashMap.newKeySet())
                            .add(item.getId());
                }
            }
        }
        warn(entries, resources);
    }

    void warn(List<MetalLoops.Entry> entries, Map<String, Set<String>> resources) {
        for (String id : MetalLoops.find(entries, resources)) {
            if (warned.add(id)) {
                log.warn("Recipe " + id + " gives back more metal than it takes, so metal can be made from nothing");
            }
        }
    }

    private static MetalLoops.Entry entry(CraftingRecipe recipe) {
        var benches = recipe.getBenchRequirement();
        boolean salvage = benches != null && Arrays.stream(benches).anyMatch(bench -> "Salvagebench".equals(bench.id));
        MaterialQuantity[] outputs = recipe.getOutputs();
        MaterialQuantity primary = recipe.getPrimaryOutput();
        if (outputs.length == 0 && primary != null) {
            outputs = new MaterialQuantity[] {primary};
        }
        return new MetalLoops.Entry(recipe.getId(), parts(recipe.getInput()), parts(outputs), salvage);
    }

    private static List<MetalLoops.Part> parts(MaterialQuantity[] materials) {
        List<MetalLoops.Part> parts = new ArrayList<>();
        if (materials == null) {
            return parts;
        }
        for (MaterialQuantity material : materials) {
            String item = material.getItemId() != null
                    ? material.getItemId()
                    : material.getResourceTypeId() != null ? "#" + material.getResourceTypeId() : null;
            if (item != null) {
                parts.add(new MetalLoops.Part(item, material.getQuantity()));
            }
        }
        return parts;
    }

    private static MetalLoops.Entry entry(String id, RecipeType recipe) {
        List<MetalLoops.Part> in = new ArrayList<>();
        for (var ingredient : recipe.ingredients()) {
            if (ingredient.what().by() == ItemMatch.By.ITEM) {
                in.add(new MetalLoops.Part(ingredient.what().name(), ingredient.count()));
            }
        }
        List<MetalLoops.Part> out = new ArrayList<>();
        for (var result : recipe.results()) {
            if (result.what().by() == ItemMatch.By.ITEM) {
                out.add(new MetalLoops.Part(result.what().name(), result.count() * result.chance() / 1_000.0));
            }
        }
        return new MetalLoops.Entry(id, in, out, false);
    }
}
