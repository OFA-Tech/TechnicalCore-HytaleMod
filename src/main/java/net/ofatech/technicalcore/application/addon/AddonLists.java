package net.ofatech.technicalcore.application.addon;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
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

/** Everything other mods can add to. */
public final class AddonLists {

    private final ClashesApi clashes;
    private final Log log;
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

    private final PipeRules pipeRules;

    public AddonLists(ClashesApi clashes, Log log) {
        this.clashes = clashes;
        this.log = log;
        machines = list("machines", "Machines", "machine");
        sources = list("sources", "Sources of power", "source");
        stores = list("stores", "Stores of power", "store");
        lines = list("lines", "Lines for power", "line");
        fuels = list("fuels", "Fuels", "fuel");
        upgrades = list("upgrades", "Machine upgrades", "upgrade");
        recipes = list("recipes", "Recipes", "recipe");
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
        return new AddonListService<>(
                clashes.table("technicalcore:" + key, Text.key("technicalcore.lists." + key, name)),
                kind,
                log,
                changes::incrementAndGet,
                reserved);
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
        return ((AddonListService<FuelType>) fuels)
                .ranked().stream()
                        .filter(fuel -> fuel.what().matches(item))
                        .min(Comparator.comparing(fuel -> fuel.what().by()));
    }

    public AddonList<RecipeType> recipes() {
        return recipes;
    }

    /** @return what the listed recipes of a machine take, so pipes can bring it */
    public Stream<RecipeType.Ingredient> ingredients(MachineType machine) {
        return recipes.all().values().stream()
                .filter(recipe -> recipe.bench().equals(machine.bench()))
                .flatMap(recipe -> recipe.ingredients().stream());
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
