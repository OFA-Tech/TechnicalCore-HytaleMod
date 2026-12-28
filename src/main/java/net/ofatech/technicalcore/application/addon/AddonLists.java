package net.ofatech.technicalcore.application.addon;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.energy.SunStrength;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.DiggerType;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.machine.UserType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.RuleCalls;
import net.ofatech.technicalcore.domain.signal.SignalType;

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
    private final AddonList<UserType> users;
    private final AddonList<DiggerType> diggers;
    private final AddonList<SignalType> signals;
    private volatile int signalReach = 16;
    private volatile int wirelessLoss = 10;
    private final Map<String, Smelting> smelting = new ConcurrentHashMap<>();
    private final AddonList<LineType> lines;
    private final AddonList<FuelType> fuels;
    private final AddonList<UpgradeType> upgrades;
    private final AddonList<RecipeType> recipes;
    private final AddonList<ConverterType> converters;
    private final AddonList<PipeType> pipes;
    private final AddonList<TankType> tanks;
    private final AddonList<ContentKind> contentKinds;
    private final AddonList<PowerKind> powerKinds;
    private final AddonList<ContentEnergy> contentEnergies;
    private final AddonList<SunStrength> sunStrengths;
    private final Map<String, Long> energyValues = new ConcurrentHashMap<>();
    /** Contents nothing priced, by the count of list changes at which that was seen. */
    private final Map<String, Long> unpriced = new ConcurrentHashMap<>();

    private final PipeRules pipeRules;
    private volatile Ranked rankedFuels;
    private final Map<String, Sun> suns = new ConcurrentHashMap<>();

    /** @param at the {@link #changes} the sun was asked at */
    private record Sun(long at, long asked, Sunlight light) {}

    public record Sunlight(double strength, boolean alwaysDay) {}

    /** @param at the {@link #changes} this order was made at */
    private record Ranked(long at, List<Map.Entry<String, FuelType>> fuels) {}

    private final Function<String, Optional<Double>> heating;

    public AddonLists(ClashesApi clashes, Log log) {
        this(clashes, log, liquid -> Optional.empty());
    }

    /** @param heating a liquid's higher heating value by volume, in MJ per litre, as it is now */
    public AddonLists(ClashesApi clashes, Log log, Function<String, Optional<Double>> heating) {
        this.heating = heating;
        this.clashes = clashes;
        this.log = log;
        machines = list(MACHINES, "Machines", "machine");
        sources = list("sources", "Sources of power", "source");
        stores = list("stores", "Stores of power", "store");
        users = list("users", "Users of power", "user");
        diggers = list("diggers", "Breakers and placers", "digger");
        signals = list("signals", "Signal blocks", "signal block");
        lines = list("lines", "Lines for power", "line");
        fuels = list(FUELS, "Fuels", "fuel");
        upgrades = list("upgrades", "Machine upgrades", "upgrade");
        recipes = list(RECIPES, "Recipes", "recipe", true);
        converters = list("converters", "Converters", "converter");
        pipes = list("pipes", "Pipes", "pipe");
        tanks = list("tanks", "Tanks", "tank");
        contentKinds = list("contentKinds", "Kinds of contents", "content kind", true);
        contentEnergies = list("contentEnergies", "Energy in contents", "content energy");
        powerKinds = list("powerKinds", "Kinds of power", "power kind", true);
        sunStrengths = list("sunStrengths", "Sun strength", "sun strength");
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
                id -> {
                    changes.incrementAndGet();
                    forget(key, id);
                },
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

    public AddonList<SignalType> signals() {
        return signals;
    }

    /** @return how far along each axis a machine reaches a signal block */
    public int signalReach() {
        return signalReach;
    }

    public void signalReach(int blocks) {
        signalReach = blocks;
    }

    /** @return how many percent of the power sent without cables are lost on the way */
    public int wirelessLoss() {
        return wirelessLoss;
    }

    public void wirelessLoss(int percent) {
        wirelessLoss = percent;
    }

    /**
     * @param pace what the registered recipes divided the real heat by
     * @param cannotMelt ore items left without a recipe for lack of real heat values
     */
    public record Smelting(int pace, List<String> cannotMelt) {}

    /** @return how this smelting machine's recipes were registered, or null for every other machine */
    public Smelting smelting(String machine) {
        return smelting.get(machine);
    }

    public void smelting(String machine, int pace, List<String> cannotMelt) {
        smelting.put(machine, new Smelting(pace, List.copyOf(cannotMelt)));
    }

    public AddonList<DiggerType> diggers() {
        return diggers;
    }

    public AddonList<UserType> users() {
        return users;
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

    /**
     * Any mod can reach the table under the list, so what runs is checked again. This guards against mistakes and
     * shortcuts, not against hostile code in the same server.
     *
     * @return the listed recipes that may run
     */
    public Map<String, RecipeType> runnableRecipes() {
        Map<String, RecipeType> runnable = new LinkedHashMap<>();
        recipes.all().forEach((id, recipe) -> {
            if (hasContents(recipe) && !((AddonListService<RecipeType>) recipes).added(id, recipe)) {
                warnOnce(
                        RECIPES,
                        id,
                        "closed",
                        "Recipe " + id + " does not run: a recipe with liquids or gases"
                                + " has to be added through the recipe list");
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

    public AddonList<PowerKind> powerKinds() {
        return powerKinds;
    }

    public AddonList<SunStrength> sunStrengths() {
        return sunStrengths;
    }

    /**
     * @param nanos a clock that never goes back
     * @return the world's sun answers, asked again after a second or a change of the lists
     */
    public Sunlight sunlight(String world, LongSupplier nanos) {
        long at = changes.get();
        long now = nanos.getAsLong();
        Sun last = suns.get(world);
        if (last == null || last.at() != at || now - last.asked() >= 1_000_000_000) {
            // Not inside compute: no lock of ours is held while the addon's code runs.
            last = new Sun(at, now, askSun(world, nanos));
            suns.put(world, last);
        }
        return last.light();
    }

    private Sunlight askSun(String world, LongSupplier nanos) {
        List<Map.Entry<String, SunStrength>> ranked = ((AddonListService<SunStrength>) sunStrengths).ranked();
        if (ranked.isEmpty()) {
            return new Sunlight(1, false);
        }
        Map.Entry<String, SunStrength> first = ranked.getFirst();
        String id = first.getKey();
        SunStrength sun = first.getValue();
        double strength = attempt("sunStrengths", id, () -> {
                    long start = nanos.getAsLong();
                    double answer = sun.of(world);
                    checkSunTime(nanos.getAsLong() - start);
                    // Said this way round, so that not a number fails too.
                    if (!(answer >= 0 && answer <= 100)) {
                        throw new DomainException("Its answer must be 0 to 100");
                    }
                    return answer;
                })
                .orElse(1.0);
        boolean alwaysDay = false;
        try {
            long start = nanos.getAsLong();
            boolean answer = sun.alwaysDay(world);
            checkSunTime(nanos.getAsLong() - start);
            alwaysDay = answer;
        } catch (RuntimeException | Error e) {
            RuleCalls.rethrowIfTheMachines(e);
            String message = String.valueOf(e.getMessage());
            warnOnce(
                    "sunStrengths",
                    id,
                    "alwaysDay",
                    "Skipped sunStrengths " + id + " alwaysDay: "
                            + message.substring(0, Math.min(message.length(), 200)));
        }
        return new Sunlight(strength, alwaysDay);
    }

    private static void checkSunTime(long elapsed) {
        if (elapsed > 10_000_000) {
            throw new DomainException("Too slow: its answer took more than 10 ms");
        }
    }

    public AddonList<ContentKind> contentKinds() {
        return contentKinds;
    }

    public AddonList<ContentEnergy> contentEnergies() {
        return contentEnergies;
    }

    /** @return joules a millilitre of the liquid gives as fuel now, or 0 if it does not burn */
    public long heatingValue(String liquid) {
        // Never rounded up, and no more than a tank's content may carry.
        return heating.apply(liquid)
                .map(value -> Math.min(
                        1_000_000, BigDecimal.valueOf(value).movePointRight(3).longValue()))
                .orElse(0L);
    }

    /**
     * A liquid fuel is worth at least its heating value, so nothing can make it cheap.
     *
     * @return joules a unit of the content carries, or 0 if nothing says
     */
    public long energyValue(String content) {
        return Math.max(listedEnergy(content), heatingValue(content));
    }

    private long listedEnergy(String content) {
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
