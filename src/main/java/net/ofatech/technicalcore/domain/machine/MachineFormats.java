package net.ofatech.technicalcore.domain.machine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Wiring;

/** How machines, generators and batteries are saved. */
public final class MachineFormats {

    /** The data is the charge in joules. */
    public static final SaveFormat<MachineBlock<Long>> BATTERY =
            // Version 2 names the kind of power, which an older jar would take for electricity.
            format(List.of(UnaryOperator.identity()), (energy, values) -> values.put("Energy", energy), values -> {
                long energy = number(values, "Energy");
                if (energy < 0) {
                    throw new DomainException("A battery cannot hold " + energy + " joules");
                }
                return energy;
            });

    /** A signal block's send frequency, or empty for a switch saved in the old battery format. */
    public static final SaveFormat<MachineBlock<String>> SIGNAL = format(
            List.of(UnaryOperator.identity(), UnaryOperator.identity(), UnaryOperator.identity()),
            (frequency, values) -> {
                if (frequency != null && !frequency.isEmpty()) {
                    values.put("Frequency", frequency);
                }
            },
            values -> {
                Object f = values.get("Frequency");
                return f == null ? "" : String.valueOf(f);
            });

    public static final SaveFormat<MachineBlock<GeneratorData>> GENERATOR = format(
            // Version 2 may hold a memory, which an older jar would drop, version 3 names the kind of power, version 4
            // is the trusted list `format` adds, version 5 may hold liquid fuel.
            List.of(UnaryOperator.identity(), UnaryOperator.identity(), UnaryOperator.identity()),
            (data, values) -> {
                values.put("BurnMillis", data.burnMillis());
                values.put("Energy", data.energy());
                values.put("Millijoules", data.millijoules());
                if (data.fuel().content() != null) {
                    values.put("Fuel", data.fuel().content());
                    values.put("FuelAmount", data.fuel().amount());
                }
            },
            values -> new GeneratorData(
                    number(values, "BurnMillis"),
                    number(values, "Energy"),
                    number(values, "Millijoules"),
                    values.get("Fuel") == null
                            ? TankData.EMPTY
                            : new TankData((String) values.get("Fuel"), number(values, "FuelAmount"))));

    private MachineFormats() {}

    /**
     * @param writeItem turns an item stack into something that can be saved
     * @param readItem must throw if it cannot read the item, so the machine is kept untouched
     */
    public static <S> SaveFormat<MachineBlock<MachineData<S>>> machine(
            Function<S, Object> writeItem, Function<Object, S> readItem) {
        return format(
                // Version 2 may hold contents in a job, version 3 in tanks, version 4 a memory and finished jobs. An
                // older jar would drop them, so it reads them as too new. Version 5 names the kind of power, version 6
                // may hold heat, version 7 sides, version 8 structure completion, version 9 run and wired switch
                // settings, version 10 the trusted list and version 11 the ControlCore frequency.
                List.of(
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity(),
                        UnaryOperator.identity()),
                (data, values) -> {
                    values.put("Tier", data.tier());
                    values.put("Upgrades", map(data.upgrades(), writeItem));
                    values.put("PaidForTier", map(data.paidForTier(), writeItem));
                    values.put("Energy", data.energy());
                    if (!data.jobs().isEmpty()) {
                        values.put(
                                "Jobs",
                                data.jobs().stream()
                                        .map(job -> job(job, writeItem))
                                        .toList());
                    }
                    if (!data.tanks().isEmpty()) {
                        values.put("Tanks", map(data.tanks(), MachineFormats::tank));
                    }
                    if (data.heat() > 0) {
                        values.put("Heat", data.heat());
                        values.put("HeatAt", data.heatCelsius());
                    }
                    if (!data.sides().isEmpty()) {
                        values.put("Sides", sides(data.sides()));
                    }
                    if (data.wiring().run() != Run.ALWAYS) {
                        values.put("Run", data.wiring().run().name());
                    }
                    BlockPos source = data.wiring().source();
                    if (source != null) {
                        values.put("Signal", Map.of("X", source.x(), "Y", source.y(), "Z", source.z()));
                    }
                    String frequency = data.wiring().frequency();
                    if (frequency != null) {
                        values.put("Frequency", frequency);
                    }
                },
                values -> new MachineData<>(
                        Math.toIntExact(number(values, "Tier")),
                        map((List<?>) values.get("Upgrades"), readItem),
                        map((List<?>) values.get("PaidForTier"), readItem),
                        number(values, "Energy"),
                        jobs(values, readItem),
                        contents(values, "Tanks", MachineFormats::tank),
                        values.get("Heat") == null ? 0 : number(values, "Heat"),
                        values.get("HeatAt") == null ? 0 : Math.toIntExact(number(values, "HeatAt")),
                        readSides((Map<?, ?>) values.get("Sides")),
                        readWiring(values)));
    }

    private static Wiring readWiring(Map<String, Object> values) {
        Object run = values.get("Run");
        Run nextRun = run == null ? Run.ALWAYS : Run.valueOf((String) run);
        String frequency = values.get("Frequency") == null ? null : String.valueOf(values.get("Frequency"));
        Map<?, ?> source = (Map<?, ?>) values.get("Signal");
        return new Wiring(
                nextRun,
                source == null
                        ? null
                        : new BlockPos(
                                Math.toIntExact(number(source, "X")),
                                Math.toIntExact(number(source, "Y")),
                                Math.toIntExact(number(source, "Z"))),
                frequency);
    }

    private static Map<String, Object> sides(Map<String, Map<Face, SideMode>> sides) {
        Map<String, Object> saved = new HashMap<>();
        sides.forEach((channel, faces) -> {
            Map<String, Object> modes = new HashMap<>();
            faces.forEach((face, mode) -> modes.put(face.name(), mode.name()));
            saved.put(channel, modes);
        });
        return saved;
    }

    private static Map<String, Map<Face, SideMode>> readSides(Map<?, ?> saved) {
        Map<String, Map<Face, SideMode>> sides = new HashMap<>();
        if (saved != null) {
            saved.forEach((channel, faces) -> sides.put(
                    (String) channel,
                    ((Map<?, ?>) faces)
                            .entrySet().stream()
                                    .collect(Collectors.toMap(
                                            face -> Face.valueOf((String) face.getKey()),
                                            face -> SideMode.valueOf((String) face.getValue())))));
        }
        return sides;
    }

    private static <S> Map<String, Object> job(Job<S> job, Function<S, Object> writeItem) {
        Map<String, Object> saved = new HashMap<>();
        saved.put("Ingredients", map(job.ingredients(), writeItem));
        saved.put("Results", map(job.results(), writeItem));
        saved.put("Joules", job.joules());
        saved.put("Paid", job.paid());
        if (!job.chances().isEmpty()) {
            saved.put("Chances", job.chances());
        }
        if (!job.used().isEmpty()) {
            saved.put("Used", map(job.used(), used -> content(used.kind(), used.content(), used.amount(), 0)));
        }
        if (!job.made().isEmpty()) {
            saved.put(
                    "Made",
                    map(
                            job.made(),
                            made -> content(
                                    made.kind(),
                                    made.data().content(),
                                    made.data().amount(),
                                    made.data().worth())));
        }
        if (job.spare() > 0) {
            saved.put("Spare", job.spare());
        }
        if (job.finished()) {
            saved.put("Finished", true);
        }
        if (job.heat().needs() > 0) {
            saved.put("Needs", job.heat().needs());
        }
        if (job.heat().gives() > 0) {
            saved.put("Heat", job.heat().gives());
            saved.put("HeatAt", job.heat().givenCelsius());
        }
        return saved;
    }

    private static Map<String, Object> tank(MachineTanks.Stored tank) {
        TankData data = tank.data();
        Map<String, Object> saved = content(tank.kind(), data.content(), data.amount(), data.worth());
        saved.put("Input", tank.input());
        saved.put("Index", tank.index());
        return saved;
    }

    private static MachineTanks.Stored tank(Map<?, ?> saved) {
        return new MachineTanks.Stored(
                (Boolean) saved.get("Input"),
                Math.toIntExact(number(saved, "Index")),
                (String) saved.get("Kind"),
                new TankData((String) saved.get("Content"), number(saved, "Amount"), TankData.savedWorth(saved)));
    }

    /** Machines saved before they could run several jobs have their one under "Job". */
    private static <S> List<Job<S>> jobs(Map<String, Object> values, Function<Object, S> readItem) {
        Object saved = values.get("Jobs");
        Object one = values.get("Job");
        List<?> all = saved != null ? (List<?>) saved : one != null ? List.of(one) : List.of();
        return all.stream()
                .map(each -> (Map<?, ?>) each)
                .map(job -> new Job<S>(
                        map((List<?>) job.get("Ingredients"), readItem),
                        map((List<?>) job.get("Results"), readItem),
                        number(job, "Joules"),
                        number(job, "Paid"),
                        job.get("Chances") == null
                                ? List.of()
                                : map((List<?>) job.get("Chances"), chance -> ((Number) chance).intValue()),
                        contents(
                                job,
                                "Used",
                                each -> new ContentAmount(
                                        (String) each.get("Kind"),
                                        (String) each.get("Content"),
                                        number(each, "Amount"))),
                        contents(
                                job,
                                "Made",
                                each -> new MachineTanks.Output(
                                        (String) each.get("Kind"),
                                        new TankData(
                                                (String) each.get("Content"),
                                                number(each, "Amount"),
                                                TankData.savedWorth(each)))),
                        job.get("Spare") == null ? 0 : number(job, "Spare"),
                        Boolean.TRUE.equals(job.get("Finished")),
                        new RecipeHeat(
                                job.get("Needs") == null ? 0 : Math.toIntExact(number(job, "Needs")),
                                job.get("Heat") == null ? 0 : number(job, "Heat"),
                                job.get("HeatAt") == null ? 0 : Math.toIntExact(number(job, "HeatAt")))))
                .toList();
    }

    private static Map<String, Object> content(String kind, String content, long amount, long worth) {
        Map<String, Object> saved = new HashMap<>();
        saved.put("Kind", kind);
        saved.put("Content", content);
        saved.put("Amount", amount);
        if (worth > 0) {
            saved.put("Worth", worth);
        }
        return saved;
    }

    private static <T> List<T> contents(Map<?, ?> job, String key, Function<Map<?, ?>, T> read) {
        // Only a missing list is empty: a damaged one must not be read as nothing.
        Object all = job.get(key);
        return all == null ? List.of() : map((List<?>) all, each -> read.apply((Map<?, ?>) each));
    }

    /** Writes who it belongs to into data that is otherwise kept as it is. */
    public static SavedData withAccess(SavedData saved, Access access) {
        Map<String, Object> values = new HashMap<>(saved.values());
        values.put("Owner", access.owner().toString());
        values.put("Private", access.closed());
        values.remove(TRUSTED);
        writeTrusted(access, values);
        return new SavedData(saved.version(), values);
    }

    private static final String TRUSTED = "Trusted";

    private static void writeTrusted(Access access, Map<String, Object> values) {
        if (!access.trusted().isEmpty()) {
            values.put(
                    TRUSTED,
                    access.trusted().stream().map(PlayerId::toString).sorted().toList());
        }
    }

    /** @return who the block belongs to, as saved. No list means nobody is trusted. */
    public static Access access(Map<String, Object> values, boolean closed) {
        return new Access(
                values.get("Owner") instanceof String owner ? PlayerId.of(UUID.fromString(owner)) : null,
                closed,
                values.get(TRUSTED) instanceof List<?> trusted
                        ? trusted.stream()
                                .map(id -> PlayerId.of(UUID.fromString((String) id)))
                                .collect(Collectors.toSet())
                        : Set.of());
    }

    /**
     * The item of a block that is otherwise empty still remembers who its owner trusted.
     *
     * @param item what the item holds anyway, or null
     * @return that with the list, or unchanged if nobody is trusted
     */
    public static SavedData itemWithTrusted(SavedData item, Access access) {
        if (access.trusted().isEmpty() || access.owner() == null) {
            return item;
        }
        Map<String, Object> values = item == null ? new HashMap<>() : new HashMap<>(item.values());
        values.put("Owner", access.owner().toString());
        writeTrusted(access, values);
        return new SavedData(item == null ? 1 : item.version(), values);
    }

    private static final String SETUP = "Setup";

    /** @return the item with the setup of its machine, or unchanged if that is as a new one's */
    public static SavedData itemWithSetup(SavedData item, Setup setup) {
        if (setup == null || setup.isNew()) {
            return item;
        }
        Map<String, Object> saved = new HashMap<>();
        // Sorted, because items stack only when their data is equal.
        saved.put("Closed", setup.closed().stream().sorted().map(Face::name).toList());
        saved.put("Sides", sides(setup.sides()));
        saved.put("Run", setup.run().name());
        BlockAddress at = setup.switchAt();
        if (at != null) {
            saved.put(
                    "Switch",
                    Map.of(
                            "World", at.world(),
                            "Grid", at.grid(),
                            "X", at.pos().x(),
                            "Y", at.pos().y(),
                            "Z", at.pos().z()));
        }
        String frequency = setup.switchFrequency();
        if (frequency != null) {
            saved.put("Frequency", frequency);
        }
        Map<String, Object> values = item == null ? new HashMap<>() : new HashMap<>(item.values());
        values.put(SETUP, saved);
        return new SavedData(item == null ? 1 : item.version(), values);
    }

    /** @return the setup an item carries, or null */
    public static Setup setup(SavedData item) {
        if (!(item.values().get(SETUP) instanceof Map<?, ?> saved)) {
            return null;
        }
        Map<?, ?> at = (Map<?, ?>) saved.get("Switch");
        return new Setup(
                ((List<?>) saved.get("Closed"))
                        .stream().map(face -> Face.valueOf((String) face)).collect(Collectors.toSet()),
                readSides((Map<?, ?>) saved.get("Sides")),
                Run.valueOf((String) saved.get("Run")),
                at == null
                        ? null
                        : new BlockAddress(
                                (String) at.get("World"),
                                (String) at.get("Grid"),
                                new BlockPos(
                                        Math.toIntExact(number(at, "X")),
                                        Math.toIntExact(number(at, "Y")),
                                        Math.toIntExact(number(at, "Z")))),
                saved.get("Frequency") == null ? null : String.valueOf(saved.get("Frequency")));
    }

    /** @return whether an item holds only what it keeps for the next block: a block's own data names its type */
    public static boolean onlyItemData(SavedData saved) {
        return saved != null
                && (saved.values().containsKey(TRUSTED) || saved.values().containsKey(SETUP))
                && !saved.values().containsKey("Type");
    }

    /** The format of a block that saves {@code D} next to what every block of ours saves. */
    public static <D> SaveFormat<MachineBlock<D>> format(
            BiConsumer<D, Map<String, Object>> writer, Function<Map<String, Object>, D> reader) {
        return format(List.of(), writer, reader);
    }

    public static <D> SaveFormat<MachineBlock<D>> format(
            List<UnaryOperator<Map<String, Object>>> upgrades,
            BiConsumer<D, Map<String, Object>> writer,
            Function<Map<String, Object>, D> reader) {
        // Every block's newest version may hold the trusted list, which an older jar would drop.
        return unreleased(
                Stream.concat(upgrades.stream(), Stream.of(UnaryOperator.<Map<String, Object>>identity()))
                        .toList(),
                writer,
                reader);
    }

    /** A format whose newest version was never released, so it takes changes in place. */
    public static <D> SaveFormat<MachineBlock<D>> unreleased(
            List<UnaryOperator<Map<String, Object>>> upgrades,
            BiConsumer<D, Map<String, Object>> writer,
            Function<Map<String, Object>, D> reader) {
        return new SaveFormat<>(
                block -> {
                    Map<String, Object> values = new HashMap<>();
                    values.put("Type", block.type());
                    if (block.access().owner() != null) {
                        values.put("Owner", block.access().owner().toString());
                    }
                    values.put("Private", block.access().closed());
                    writeTrusted(block.access(), values);
                    if (!block.closed().isEmpty()) {
                        values.put(
                                "Closed",
                                block.closed().stream().map(Face::name).sorted().toList());
                    }
                    writer.accept(block.data(), values);
                    return values;
                },
                values -> new MachineBlock<>(
                        (String) values.get("Type"),
                        access(values, (Boolean) values.get("Private")),
                        values.get("Closed") instanceof List<?> closed
                                ? closed.stream()
                                        .map(face -> Face.valueOf((String) face))
                                        .collect(Collectors.toSet())
                                : Set.of(),
                        reader.apply(values)),
                upgrades);
    }

    private static <A, B> List<B> map(List<A> from, Function<? super A, ? extends B> mapper) {
        return from.stream().<B>map(mapper).toList();
    }

    private static long number(Map<?, ?> values, String key) {
        return ((Number) values.get(key)).longValue();
    }
}
