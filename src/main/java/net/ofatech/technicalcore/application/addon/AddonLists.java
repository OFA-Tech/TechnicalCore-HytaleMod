package net.ofatech.technicalcore.application.addon;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/** Everything other mods can add to. */
public final class AddonLists {

    /** The names of the lists, and of the game's own things, in warnings. */
    public static final String MACHINES = "machines";

    public static final String RECIPES = "recipes";

    public static final String FUELS = "fuels";
    public static final String BENCH = "bench";
    public static final String ITEMS = "items";

    private final ClashesApi clashes;
    private final Log log;
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private final AtomicLong changes = new AtomicLong();
    private final AddonList<MachineType> machines;
    private final AddonList<SourceType> sources;
    private final AddonList<StoreType> stores;
    private final AddonList<LineType> lines;
    private final AddonList<FuelType> fuels;
    private final AddonList<UpgradeType> upgrades;
    private final AddonList<RecipeType> recipes;
    private final AddonList<ConverterType> converters;
    private final AddonList<PipeType> pipes;
    private final AddonList<TankType> tanks;
    private final AddonList<ContentKind> contentKinds;
    private final AddonList<ContentEnergy> contentEnergies;
    private final Map<String, Long> energyValues = new ConcurrentHashMap<>();
    /** Contents nothing priced, by the count of list changes at which that was seen. */
    private final Map<String, Long> unpriced = new ConcurrentHashMap<>();

    /** By id and by identity: a copy made elsewhere, or our object under another id, is not ours. */
    private final Map<String, RecipeType> ownContents = new ConcurrentHashMap<>();

    private final PipeRules pipeRules;
    private volatile Ranked rankedFuels;

    /** @param at the {@link #changes} this order was made at */
    private record Ranked(long at, List<Map.Entry<String, FuelType>> fuels) {}

    public AddonLists(ClashesApi clashes, Log log) {
        this.clashes = clashes;
        this.log = log;
        machines = list(MACHINES, "Machines", "machine");
        sources = list("sources", "Sources of power", "source");
        stores = list("stores", "Stores of power", "store");
        lines = list("lines", "Lines for power", "line");
        fuels = list(FUELS, "Fuels", "fuel");
        upgrades = list("upgrades", "Machine upgrades", "upgrade");
        recipes = list(RECIPES, "Recipes", "recipe", false, (modId, recipe) -> {
            // Closed until the energy check of the design's section 6 is reported.
            if (hasContents(recipe) && ownContents.values().stream().noneMatch(own -> own == recipe)) {
                throw new DomainException("Recipes with liquids or gases are not open to other mods yet");
            }
        });
        converters = list("converters", "Converters", "converter");
        pipes = list("pipes", "Pipes", "pipe");
        tanks = list("tanks", "Tanks", "tank");
        contentKinds = list("contentKinds", "Kinds of contents", "content kind", true);
        contentEnergies = list("contentEnergies", "Energy in contents", "content energy");
        pipeRules = new PipeRules(log);
    }

    private <T> AddonList<T> list(String key, String name, String kind) {
        return list(key, name, kind, false);
    }

    private <T> AddonList<T> list(String key, String name, String kind, boolean reserved) {
        return list(key, name, kind, reserved, (modId, entry) -> {});
    }

    private <T> AddonList<T> list(String key, String name, String kind, boolean reserved, BiConsumer<String, T> check) {
        return new AddonListService<>(
                clashes.table("technicalcore:" + key, Text.key("technicalcore.lists." + key, name)),
                kind,
                log,
                id -> {
                    changes.incrementAndGet();
                    forget(key, id);
                },
                reserved,
                check);
    }

    /** @return a number that is another one after every change to a list. Safe to read from any thread. */
    public long changes() {
        return changes.get();
    }

    public AddonList<MachineType> machines() {
        return machines;
    }

    public AddonList<SourceType> sources() {
        return sources;
    }

    public AddonList<StoreType> stores() {
        return stores;
    }

    public AddonList<LineType> lines() {
        return lines;
    }

    public AddonList<FuelType> fuels() {
        return fuels;
    }

    public AddonList<UpgradeType> upgrades() {
        return upgrades;
    }

    /** @return the fuel entry for an item: the most exact way of naming it wins, then the clash rule */
    public Optional<FuelType> fuel(ItemMatch.Subject item) {
        return rankedFuels().stream()
                .filter(fuel -> attempt(
                                FUELS,
                                fuel.getKey(),
                                () -> fuel.getValue().what().matches(item))
                        .orElse(false))
                .map(Map.Entry::getValue)
                .min(Comparator.comparing(fuel -> fuel.what().by()));
    }

    private List<Map.Entry<String, FuelType>> rankedFuels() {
        Ranked ranked = rankedFuels;
        long now = changes.get();
        if (ranked == null || ranked.at() != now) {
            ranked = new Ranked(now, ((AddonListService<FuelType>) fuels).ranked());
            rankedFuels = ranked;
        }
        return ranked.fuels();
    }

    public AddonList<RecipeType> recipes() {
        return recipes;
    }

    /** Not in the API: the only way in for a recipe with liquids or gases. */
    public Subscription addOwnRecipe(String entryId, int priority, RecipeType recipe) {
        ownContents.put(entryId, recipe);
        Subscription added = recipes.add("technicalcore", entryId, priority, () -> recipe);
        return () -> {
            ownContents.remove(entryId, recipe);
            added.close();
        };
    }

    /**
     * Any mod can reach the table under the list, so what runs is checked again. This guards against mistakes and
     * shortcuts, not against hostile code in the same server.
     *
     * @return the listed recipes that may run
     */
    public Map<String, RecipeType> runnableRecipes() {
        Map<String, RecipeType> runnable = new LinkedHashMap<>();
        recipes.all().forEach((id, recipe) -> {
            if (hasContents(recipe) && ownContents.get(id) != recipe) {
                warnOnce(
                        RECIPES,
                        id,
                        "closed",
                        "Recipe " + id + " does not run: recipes with liquids or gases"
                                + " are not open to other mods yet");
                return;
            }
            Stream.concat(recipe.used().stream(), recipe.made().stream())
                    .map(ContentAmount::kind)
                    .filter(kind -> contentKinds.find(kind).isEmpty())
                    .forEach(kind -> warnOnce(
                            RECIPES,
                            id,
                            "kind " + kind,
                            "Recipe " + id + " names a kind of contents nobody added: " + kind));
            runnable.put(id, recipe);
        });
        return runnable;
    }

    private static boolean hasContents(RecipeType recipe) {
        return !recipe.used().isEmpty() || !recipe.made().isEmpty();
    }

    /** Logs a warning the first time for each entry and kind of message, until the entry changes. */
    public void warnOnce(String list, String id, String kind, String message) {
        if (warned.add(key(list, id) + kind)) {
            log.warn(message);
        }
    }

    private void forget(String list, String id) {
        warned.removeIf(key -> key.startsWith(key(list, id)));
    }

    private static String key(String list, String id) {
        return list + "\n" + id.toLowerCase(Locale.ROOT) + "\n";
    }

    /** @return empty if the work threw, so one bad recipe or fuel costs only itself */
    public <T> Optional<T> attempt(String list, String id, Supplier<T> work) {
        try {
            return Optional.ofNullable(work.get());
        } catch (RuntimeException | Error e) {
            skip(list, id, e);
            return Optional.empty();
        }
    }

    public void skip(String list, String id, Throwable e) {
        RuleCalls.rethrowIfTheMachines(e);
        // Another error of the same entry is news, but a message can differ every time, so only a few are written.
        String message = String.valueOf(e.getMessage());
        message = message.substring(0, Math.min(message.length(), 200));
        String kind = "skipped " + e.getClass().getName() + " " + message;
        String skipped = key(list, id) + "skipped ";
        if (!warned.contains(key(list, id) + kind)
                && warned.stream().filter(k -> k.startsWith(skipped)).count() < 5) {
            warnOnce(list, id, kind, "Skipped " + list + " " + id + ": " + message);
        }
    }

    /** @return how long this item burns, a listed fuel before the game's own, 0 if it is none */
    public long burnMillis(ItemMatch.Subject item, double fuelQuality) {
        return fuel(item)
                .map(FuelType::burnMillis)
                .orElseGet(() -> item.hasResourceType("Fuel") ? Math.round(fuelQuality * 1_000) : 0);
    }

    public AddonList<ConverterType> converters() {
        return converters;
    }

    public AddonList<PipeType> pipes() {
        return pipes;
    }

    public AddonList<TankType> tanks() {
        return tanks;
    }

    public AddonList<ContentKind> contentKinds() {
        return contentKinds;
    }

    public AddonList<ContentEnergy> contentEnergies() {
        return contentEnergies;
    }

    /** @return joules a unit of the content carries, fixed by the first answer, or 0 if nothing says */
    public long energyValue(String content) {
        if (content == null) {
            return 0;
        }
        Long value = energyValues.get(content);
        if (value != null) {
            return value;
        }
        long now = changes.get();
        if (Long.valueOf(now).equals(unpriced.get(content))) {
            return 0;
        }
        value = energyValues.computeIfAbsent(
                content,
                id -> contentEnergies.find(id).map(ContentEnergy::joules).orElse(null));
        if (value == null) {
            unpriced.put(content, now);
            return 0;
        }
        return value;
    }

    /**
     * @param stationFuel whether the item is one of the game's fuels
     * @return whether a pipe may bring the source the item
     */
    public boolean sourceTakes(String type, String item, BooleanSupplier stationFuel) {
        return sources.find(type).map(source -> source.takes(item, stationFuel)).orElse(false);
    }

    public PipeRules pipeRules() {
        return pipeRules;
    }
}
