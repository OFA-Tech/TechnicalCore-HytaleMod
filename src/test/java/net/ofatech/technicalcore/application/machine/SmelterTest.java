package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.api.RadiationApi;
import net.ofatech.sciencecore.api.ScienceCoreApi;
import net.ofatech.sciencecore.api.ScienceCoreApiProvider;
import net.ofatech.sciencecore.api.ScienceCoreEvents;
import net.ofatech.sciencecore.domain.event.Subscription;
import net.ofatech.sciencecore.domain.model.material.Material;
import net.ofatech.sciencecore.domain.model.material.Material.Type;
import net.ofatech.sciencecore.domain.model.material.MaterialValue;
import net.ofatech.sciencecore.domain.model.material.ValueKind;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.MetalLoops;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.Slots;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The heat-powered smelter (TC-277): melts one bar at its real melting point from heat, not electricity.
 *  Heat numbers come from ScienceCore's MaterialsApi and are never copied into TechnicalCore. */
class SmelterTest {

    private static final String SMELTER = "technicalcore:smelter";
    private static final String HIGH_HEAT = "technicalcore:high_heat_firebox";
    private static final String HEAT_PIPE = "technicalcore:heat_pipe";
    private static final String COPPER_ORE = "Ore_Copper";
    private static final String IRON_ORE = "Ore_Iron";
    private static final String GOLD_ORE = "Ore_Gold";
    private static final String COPPER_BAR = "Ingredient_Bar_Copper";
    private static final String IRON_BAR = "Ingredient_Bar_Iron";
    // Real heat ÷ 30 pace, from ScienceCore (kJ/kg): copper 466.2 + 206.8 = 673.0 kJ -> 22,433 J;
    // iron 1050.4 + 247.3 = 1297.7 kJ -> 43,257 J. Melting point from ScienceCore, in K, minus 273.15.
    private static final long COPPER_JOULES = 22_433;
    private static final long IRON_JOULES = 43_257;
    private static final PlayerId PLAYER = PlayerId.of(new UUID(1, 2));
    // One degree of a heat pipe is 200 joules (heat-pipe-joules default).
    private static final int PER_DEGREE = 200;

    private final RecordingLog log = new RecordingLog();
    private final FakeClashes clashes = new FakeClashes();
    private AddonLists lists;
    private PlacedBlocks<String> blocks;
    /** The fake ScienceCoreApi registered for this test, or null. */
    private ScienceCoreApi registered;

    @AfterEach
    void unregisterScienceCore() {
        if (registered != null) {
            ScienceCoreApiProvider.unregister(registered);
            registered = null;
        }
    }

    /** Registers a fake ScienceCore whose materials report the given heat values (kJ/kg) and melting points (K). */
    private void withScienceCore(Map<String, Double> warm, Map<String, Double> melt, Map<String, Double> meltK) {
        Map<String, Material> materials = new HashMap<>();
        Map<String, Map<String, MaterialValue>> values = new HashMap<>();
        List<String> metals = List.of("copper", "iron", "gold", "silver", "cobalt");
        for (String metal : metals) {
            String id = "sciencecore:" + metal;
            materials.put(
                    id, new Material(id, Text.key("test", metal), Type.FANTASY, Optional.empty(), List.of(), Map.of()));
            Map<String, MaterialValue> metalValues = new HashMap<>();
            Double w = warm.get(metal);
            Double m = melt.get(metal);
            Double k = meltK.get(metal);
            if (w != null) {
                metalValues.put("sciencecore:heat-to-melting-point", MaterialValue.of(w, "test"));
            }
            if (m != null) {
                metalValues.put("sciencecore:heat-of-melting", MaterialValue.of(m, "test"));
            }
            if (k != null) {
                metalValues.put("sciencecore:melting-point", MaterialValue.of(k, "test"));
            }
            values.put(id, metalValues);
        }
        MaterialsApi materialsApi = materialsApi(materials, values);
        ScienceCoreEvents eventsApi = eventsApi();
        RadiationApi radiationApi = radiationApi();
        ScienceCoreApi fake = (ScienceCoreApi) Proxy.newProxyInstance(
                SmelterTest.class.getClassLoader(), new Class<?>[] {ScienceCoreApi.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "materials":
                            return materialsApi;
                        case "events":
                            return eventsApi;
                        case "radiation":
                            return radiationApi;
                        case "apiVersion":
                            return "1.1.0";
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        ScienceCoreApiProvider.register(fake);
        registered = fake;
    }

    private static MaterialsApi materialsApi(
            Map<String, Material> materials, Map<String, Map<String, MaterialValue>> values) {
        return (MaterialsApi) Proxy.newProxyInstance(
                SmelterTest.class.getClassLoader(), new Class<?>[] {MaterialsApi.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "find":
                            return Optional.ofNullable(materials.get(args[0]));
                        case "value": {
                            String mat = (String) args[0];
                            String kind = (String) args[1];
                            return Optional.ofNullable(
                                    values.getOrDefault(mat, Map.of()).get(kind));
                        }
                        case "all":
                            return new ArrayList<>(materials.values());
                        case "kinds":
                            return List.of(new ValueKind("sciencecore:melting-point", Text.key("test", "m"), "K"));
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private static ScienceCoreEvents eventsApi() {
        return (ScienceCoreEvents) Proxy.newProxyInstance(
                SmelterTest.class.getClassLoader(), new Class<?>[] {ScienceCoreEvents.class}, (proxy, method, args) ->
                        (Subscription) () -> {});
    }

    private static RadiationApi radiationApi() {
        return (RadiationApi) Proxy.newProxyInstance(
                SmelterTest.class.getClassLoader(), new Class<?>[] {RadiationApi.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "actingFor":
                            return proxy;
                        case "dose":
                        case "healing":
                        case "onHold":
                        case "setQuick":
                        case "setSlow":
                        case "clear":
                            return net.ofatech.sciencecore.domain.result.Result.failure(
                                    net.ofatech.sciencecore.domain.result.Error.notFound("test", "offline"));
                        case "placeRate":
                            return Optional.empty();
                        case "barRate":
                            return 0.0;
                        case "barFall":
                            return 0.0;
                        case "ofMaterial":
                        case "ofItem":
                            return Optional.empty();
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    /** Fresh lists, a fake ScienceCore with the given values, and the smelter machine + recipes registered. */
    private void start(Map<String, Double> warm, Map<String, Double> melt, Map<String, Double> meltK) {
        lists = new AddonLists(clashes, log);
        withScienceCore(warm, melt, meltK);
        new OwnBlocks(lists, new FakeSettings().api, materialValues(warm, melt, meltK)).setup(context());
        blocks = fresh();
    }

    /** A MaterialsValues that reads from the fake ScienceCore values of this test. */
    private static MaterialValues materialValues(
            Map<String, Double> warm, Map<String, Double> melt, Map<String, Double> meltK) {
        return new MaterialValues() {
            @Override
            public Optional<Double> warmPerKg(String materialId) {
                return Optional.ofNullable(warm.get(materialId.substring("sciencecore:".length())));
            }

            @Override
            public Optional<Double> meltPerKg(String materialId) {
                return Optional.ofNullable(melt.get(materialId.substring("sciencecore:".length())));
            }

            @Override
            public Optional<Double> meltingPointKelvin(String materialId) {
                return Optional.ofNullable(meltK.get(materialId.substring("sciencecore:".length())));
            }
        };
    }

    private net.ofatech.technicalcore.application.component.ModuleContext context() {
        return new net.ofatech.technicalcore.application.component.ModuleContext(null, null, null, null, log);
    }

    private Map<String, Double> onlyCopper() {
        return Map.of("copper", 466.2);
    }

    private Map<String, Double> onlyCopperMelt() {
        return Map.of("copper", 206.8);
    }

    private Map<String, Double> onlyCopperMeltK() {
        return Map.of("copper", 1357.77);
    }

    private Map<String, Double> copperIron() {
        return Map.of("copper", 466.2, "iron", 1050.4);
    }

    private Map<String, Double> copperIronMelt() {
        return Map.of("copper", 206.8, "iron", 247.3);
    }

    private Map<String, Double> copperIronMeltK() {
        return Map.of("copper", 1357.77, "iron", 1809.0);
    }

    /** A heat pipe holding joules above the air, at 200 joules per degree. */
    private static SavedData heated(long joules) {
        return CableData.FORMAT.write(new CableData(joules, java.util.Set.of(), PER_DEGREE));
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private Readout readout(int x) {
        return blocks.readout(at(x)).orElseThrow();
    }

    private long paidJoules(int x) {
        return readout(x).jobs().stream().mapToLong(Readout.JobLine::paidJoules).sum();
    }

    private long jobJoules(int x) {
        return readout(x).jobs().stream().mapToLong(Readout.JobLine::jobJoules).sum();
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved) {
        Host host = new Host();
        blocks.load(at(x), kind, type, saved, Face.UP, host);
        return host;
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, items, bus, log);
    }

    /** Replaces the pipe at x with a fresh one holding joules, so its temperature changes at once. */
    private void replacePipe(int x, String pipeId, long joules) {
        blocks.unload(at(x));
        load(x, BlockKind.LINE, pipeId, heated(joules));
    }

    private final DomainEventBus bus = new DomainEventBus(log);
    private final List<DomainEvent> events = new ArrayList<>();
    private final TextItems items = new TextItems();

    @Test
    void scienceCoreMissingSmelterSmeltsNothingAndStillLoads() {
        lists = new AddonLists(clashes, log);
        // No ScienceCore registered: no smelter recipe exists, so the smelter does nothing.
        new OwnBlocks(lists, new FakeSettings().api, MaterialValues.NONE).setup(context());
        blocks = fresh();
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(10_000);

        assertThat(smelter.outputs).isEmpty();
        assertThat(smelter.inputs).containsExactly(COPPER_ORE);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.IDLE);
    }

    @Test
    void copperMeltsOnAHotterThanMeltingPointLine() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        assertThat(paidJoules(2)).isPositive().isLessThan(COPPER_JOULES);

        run(10_000);

        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void ironMeltsOnASixteenHundredDegreeLine() {
        start(copperIron(), copperIronMelt(), copperIronMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(IRON_ORE);

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(IRON_JOULES);
        assertThat(paidJoules(2)).isPositive().isLessThan(IRON_JOULES);

        // 1,297,700 J at 3,000 W and pace 30: about 14.4 s of real time, so 20 s to finish.
        run(20_000);

        assertThat(smelter.outputs).containsExactly(IRON_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void crushedOreMeltsIntoTheSameBar() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add("TechnicalCore_Crushed_Copper_Ore");

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        assertThat(paidJoules(2)).isPositive().isLessThan(COPPER_JOULES);

        run(10_000);

        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void goldMeltsOnASixteenHundredDegreeLine() {
        start(Map.of("gold", 147.9), Map.of("gold", 63.7), Map.of("gold", 1336.15)); // 1,063 °C
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(GOLD_ORE);

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(7_053L);

        run(20_000);

        assertThat(smelter.outputs).containsExactly("Ingredient_Bar_Gold");
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void silverMeltsOnASixteenHundredDegreeLine() {
        start(Map.of("silver", 245.1), Map.of("silver", 110.7), Map.of("silver", 1234.9)); // 962 °C
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add("Ore_Silver");

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(11_860L);

        run(20_000);

        assertThat(smelter.outputs).containsExactly("Ingredient_Bar_Silver");
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void cobaltMeltsOnASixteenHundredDegreeLine() {
        start(Map.of("cobalt", 915.0), Map.of("cobalt", 274.7), Map.of("cobalt", 1768.0)); // 1,495 °C
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000)); // 1,600 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add("Ore_Cobalt");

        run(1_000);
        assertThat(jobJoules(2)).isEqualTo(39_657L);

        // Cobalt needs 39,657 J at 3,000 W and pace 30: about 13 s of real time, so 30 s to finish.
        run(30_000);

        assertThat(smelter.outputs).containsExactly("Ingredient_Bar_Cobalt");
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void copperWaitsAtExactlyTheMeltingPointAndStartsOneDegreeHotter() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK()); // needs 1,085 °C
        // A pipe with no loss so the temperature stays exactly on the melting point.
        lists.lines()
                .add(
                        "test",
                        "test:lossless_pipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, 200, 10_000).loses(0));
        // No firebox: it would push the line past the melting point.
        load(1, BlockKind.LINE, "test:lossless_pipe", heated(213_000)); // exactly 1,085 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(1_000);
        assertThat(readout(2).topCelsius()).isEqualTo(1_085);
        assertThat(paidJoules(2)).isZero();
        assertThat(blocks.readout(at(2)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooCold");

        run(10_000);

        // No progress below/at the melting point; the ore stays in the waiting job.
        assertThat(smelter.outputs).isEmpty();
        assertThat(paidJoules(2)).isZero();

        // One degree hotter: the pipe gives its one degree of heat (200 J) and cools back to 1,085 °C,
        // so the job stays waiting at exactly the melting point, never two bars.
        replacePipe(1, "test:lossless_pipe", 213_200); // 1,086 °C
        run(1_000);
        assertThat(paidJoules(2)).isPositive().isLessThan(COPPER_JOULES);
        assertThat(blocks.readout(at(2)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooCold");

        // Heat well above melting so the same bar finishes, and never two bars.
        replacePipe(1, "test:lossless_pipe", 236_000); // 1,200 °C
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void copperWaitsOneDegreeBelowAndShowsBothTemperatures() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK()); // needs 1,085 °C
        // A pipe with no loss so the temperature stays exactly one degree below.
        lists.lines()
                .add(
                        "test",
                        "test:lossless_pipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, 200, 10_000).loses(0));
        // No firebox: it would push the line past the melting point.
        load(1, BlockKind.LINE, "test:lossless_pipe", heated(212_800)); // 1,084 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(10_000);

        // No progress below the melting point; both temperatures shown.
        assertThat(smelter.outputs).isEmpty();
        assertThat(paidJoules(2)).isZero();
        assertThat(readout(2).celsius()).isEqualTo(1_084);
        assertThat(readout(2).topCelsius()).isEqualTo(1_085);
        assertThat(blocks.readout(at(2)).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooCold");
    }

    @Test
    void heatLostHalfwayKeepsProgressAndNeverMakesTwoBars() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        // A pipe with no loss so replaced temperatures stay exact.
        lists.lines()
                .add(
                        "test",
                        "test:lossless_pipe",
                        0,
                        () -> LineType.of(PowerKind.HEAT, 200, 10_000).loses(0));
        // No firebox: a pipe pre-heated to 1,200 °C starts the job, then the line cools.
        load(1, BlockKind.LINE, "test:lossless_pipe", heated(236_000)); // 1,200 °C
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(2_000);
        long paid = paidJoules(2);
        assertThat(paid).isPositive().isLessThan(COPPER_JOULES);

        // The line cools to 600 °C: the job waits and keeps its paid joules.
        replacePipe(1, "test:lossless_pipe", 116_000); // 600 °C
        run(20_000);
        assertThat(paidJoules(2)).isEqualTo(paid);
        assertThat(smelter.outputs).isEmpty();
        assertThat(readout(2).celsius()).isEqualTo(600);
        assertThat(readout(2).topCelsius()).isEqualTo(1_085);

        // The line is hot again: the same bar finishes, never two bars.
        replacePipe(1, "test:lossless_pipe", 236_000); // 1,200 °C
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void breakingHalfMeltedDropsTheOreAndNoBar() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);
        run(2_000);
        assertThat(paidJoules(2)).isPositive().isLessThan(COPPER_JOULES);

        var removed = blocks.remove(at(2)).orElseThrow();

        assertThat(removed.drops()).containsExactly(COPPER_ORE);
        assertThat(removed.item()).isEmpty();
        assertThat(blocks.remove(at(2))).isEmpty();
    }

    @Test
    void breakingFinishedDropsTheBar() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);

        // The finished bar sits in the output slot; our breakUp does not touch slots, so it is not lost or doubled.
        var removed = blocks.remove(at(2)).orElseThrow();
        assertThat(removed.drops()).isEmpty();
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
    }

    @Test
    void fullOutputWaitsThenStartsWhenRoomOpens() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.room = 1; // one output slot

        smelter.inputs.add(COPPER_ORE);
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();

        smelter.inputs.add(COPPER_ORE);
        run(10_000);
        assertThat(smelter.inputs).containsExactly(COPPER_ORE);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.OUTPUT_FULL);

        smelter.outputs.clear();
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void missingInputWaitsAndStartsWhenTheOreArrives() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());

        run(10_000);

        assertThat(smelter.outputs).isEmpty();
        assertThat(smelter.inputs).isEmpty();

        smelter.inputs.add(COPPER_ORE);
        run(10_000);

        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void oreWithoutHeatValuesIsNotSmeltedAndTheLogNamesGold() {
        // Gold has no heat values in this fake: the smelter refuses it and never guesses.
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(GOLD_ORE);

        run(10_000);

        assertThat(smelter.outputs).isEmpty();
        assertThat(smelter.inputs).containsExactly(GOLD_ORE);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("sciencecore:gold"))
                .hasSize(1);
    }

    @Test
    void runningJobKeepsTheJoulesItStartedWith() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);

        run(500);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        long paid = paidJoules(2);
        assertThat(paid).isPositive().isLessThan(COPPER_JOULES);

        // The line cools to 600 °C: the job keeps the price it started with and its paid joules are frozen.
        replacePipe(1, HEAT_PIPE, 116_000); // 600 °C
        run(10_000);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        assertThat(paidJoules(2)).isEqualTo(paid);
        assertThat(smelter.outputs).isEmpty();

        // The line is hot again: the same bar finishes, never two bars.
        replacePipe(1, HEAT_PIPE, 316_000); // 1,600 °C
        run(10_000);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(smelter.inputs).isEmpty();
    }

    @Test
    void metalLoopsStayEmptyWithTheSmelterRecipes() {
        start(copperIron(), copperIronMelt(), copperIronMeltK());

        assertThat(MetalLoops.find(allRecipeEntries(), Map.of())).isEmpty();
    }

    @Test
    void aChangedHeatValueReachesTheNextBarAndTheRunningOneKeepsItsOwn() {
        lists = new AddonLists(clashes, log);
        Map<String, Double> warm = new HashMap<>(onlyCopper());
        List<java.util.function.Consumer<String>> watching = new ArrayList<>();
        MaterialValues read = materialValues(warm, onlyCopperMelt(), onlyCopperMeltK());
        MaterialValues changing = new MaterialValues() {
            @Override
            public Optional<Double> warmPerKg(String id) {
                return read.warmPerKg(id);
            }

            @Override
            public Optional<Double> meltPerKg(String id) {
                return read.meltPerKg(id);
            }

            @Override
            public Optional<Double> meltingPointKelvin(String id) {
                return read.meltingPointKelvin(id);
            }

            @Override
            public net.ofatech.technicalcore.domain.event.Subscription watch(
                    java.util.function.Consumer<String> changed) {
                watching.add(changed);
                return () -> watching.remove(changed);
            }
        };
        OwnBlocks own = new OwnBlocks(lists, new FakeSettings().api, changing);
        own.setup(context());
        blocks = fresh();
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);
        run(500);

        warm.put("copper", 1_000.0);
        watching.forEach(each -> each.accept("sciencecore:copper"));
        run(500);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        run(10_000);
        smelter.inputs.add(COPPER_ORE);
        run(500);

        // (1,000 + 206.8) kJ at pace 30
        assertThat(jobJoules(2)).isEqualTo(40_227);
        assertThat(smelter.outputs).containsExactly(COPPER_BAR);
        assertThat(lists.recipes().all().keySet())
                .filteredOn(id -> id.contains("copper_bar"))
                .hasSize(1);

        own.shutdown();
        assertThat(watching).isEmpty();
        assertThat(lists.recipes().all().values())
                .extracting(RecipeType::bench)
                .doesNotContain("TechnicalCore_Smelter");
    }

    @Test
    void aMetalWithoutValuesIsNamedForThePage() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());

        assertThat(lists.smelting(SMELTER).pace()).isEqualTo(30);
        assertThat(lists.smelting(SMELTER).cannotMelt())
                .contains("Ore_Gold", "Ore_Thorium", "Ore_Mithril")
                .doesNotContain("Ore_Copper")
                .hasSize(9);
    }

    @Test
    void badScienceCoreValuesAreNeverSmeltedWith() {
        for (double bad : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            lists = new AddonLists(clashes, log);
            new OwnBlocks(
                            lists,
                            new FakeSettings().api,
                            materialValues(Map.of("copper", bad), onlyCopperMelt(), onlyCopperMeltK()))
                    .setup(context());

            assertThat(lists.recipes().all().keySet()).noneMatch(id -> id.contains("copper_bar"));
            assertThat(lists.smelting(SMELTER).cannotMelt()).contains("Ore_Copper");
        }
    }

    @Test
    void aNearlyFreeMetalStillCostsAJoule() {
        start(Map.of("copper", 0.000_001), Map.of("copper", 0.000_001), onlyCopperMeltK());

        assertThat(lists.recipes().all().get("technicalcore:copper_bar").joules())
                .isEqualTo(1);
    }

    @Test
    void aRestartHalfwayKeepsTheOreThePaidHeatAndTheNeededHeat() {
        start(onlyCopper(), onlyCopperMelt(), onlyCopperMeltK());
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);
        run(500);
        long paid = paidJoules(2);
        assertThat(paid).isBetween(1L, COPPER_JOULES - 1);

        blocks.saveAll();

        blocks = fresh();
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host after = load(2, BlockKind.MACHINE, SMELTER, smelter.saved);
        assertThat(paidJoules(2)).isEqualTo(paid);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        run(10_000);

        assertThat(after.outputs).containsExactly(COPPER_BAR);
    }

    @Test
    void aChangeThatArrivesAfterShutdownAddsNothing() {
        lists = new AddonLists(clashes, log);
        List<java.util.function.Consumer<String>> watching = new ArrayList<>();
        OwnBlocks own = new OwnBlocks(lists, new FakeSettings().api, watched(new HashMap<>(onlyCopper()), watching));
        own.setup(context());
        var alreadyRunning = watching.getFirst();

        own.shutdown();
        alreadyRunning.accept("sciencecore:copper");

        assertThat(lists.recipes().all()).isEmpty();

        own.setup(context());

        assertThat(lists.recipes().all().values()).extracting(RecipeType::bench).contains("TechnicalCore_Smelter");
    }

    @Test
    void aValueChangedDuringShutdownLeavesTheMeltingBarItsStartingHeatInTheSave() {
        lists = new AddonLists(clashes, log);
        Map<String, Double> warm = new HashMap<>(onlyCopper());
        List<java.util.function.Consumer<String>> watching = new ArrayList<>();
        OwnBlocks own = new OwnBlocks(lists, new FakeSettings().api, watched(warm, watching));
        own.setup(context());
        blocks = fresh();
        Host firebox = load(0, BlockKind.SOURCE, HIGH_HEAT, null);
        firebox.fuel = 100;
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host smelter = load(2, BlockKind.MACHINE, SMELTER, smelterData());
        smelter.inputs.add(COPPER_ORE);
        run(500);
        long paid = paidJoules(2);
        var alreadyRunning = watching.getFirst();

        own.shutdown();
        warm.put("copper", 1_000.0);
        alreadyRunning.accept("sciencecore:copper");
        blocks.saveAll();

        own.setup(context());
        blocks = fresh();
        load(1, BlockKind.LINE, HEAT_PIPE, heated(316_000));
        Host after = load(2, BlockKind.MACHINE, SMELTER, smelter.saved);
        assertThat(jobJoules(2)).isEqualTo(COPPER_JOULES);
        assertThat(paidJoules(2)).isEqualTo(paid);
        run(10_000);

        assertThat(after.outputs).containsExactly(COPPER_BAR);
    }

    @Test
    void aValueThatDisappearsTakesItsRecipesWithIt() {
        lists = new AddonLists(clashes, log);
        Map<String, Double> warm = new HashMap<>(onlyCopper());
        List<java.util.function.Consumer<String>> watching = new ArrayList<>();
        MaterialValues changing = watched(warm, watching);
        new OwnBlocks(lists, new FakeSettings().api, changing).setup(context());

        warm.remove("copper");
        watching.forEach(each -> each.accept("sciencecore:copper"));

        assertThat(lists.recipes().all().values())
                .extracting(RecipeType::bench)
                .doesNotContain("TechnicalCore_Smelter");
        assertThat(lists.smelting(SMELTER).cannotMelt()).contains("Ore_Copper");
    }

    private MaterialValues watched(Map<String, Double> warm, List<java.util.function.Consumer<String>> watching) {
        MaterialValues read = materialValues(warm, onlyCopperMelt(), onlyCopperMeltK());
        MaterialValues changing = new MaterialValues() {
            @Override
            public Optional<Double> warmPerKg(String id) {
                return read.warmPerKg(id);
            }

            @Override
            public Optional<Double> meltPerKg(String id) {
                return read.meltPerKg(id);
            }

            @Override
            public Optional<Double> meltingPointKelvin(String id) {
                return read.meltingPointKelvin(id);
            }

            @Override
            public net.ofatech.technicalcore.domain.event.Subscription watch(
                    java.util.function.Consumer<String> changed) {
                watching.add(changed);
                return () -> watching.remove(changed);
            }
        };
        return changing;
    }

    @Test
    void electricFurnaceIsUnchanged() {
        lists = new AddonLists(clashes, log);
        new OwnBlocks(lists, new FakeSettings().api, MaterialValues.NONE).setup(context());
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        lists.sources()
                .add(
                        "test",
                        "test:generator",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000));
        lists.machines()
                .add(
                        "test",
                        "test:furnace",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1));
        lists.recipes()
                .add(
                        "test",
                        "test:smelt",
                        0,
                        () -> RecipeType.of(
                                "Furnace",
                                500,
                                List.of(new RecipeType.Ingredient("ore", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000))));
        blocks = fresh();

        Host generator = load(0, BlockKind.SOURCE, "test:generator", null);
        load(1, BlockKind.LINE, "test:cable", null);
        Host furnace = load(2, BlockKind.MACHINE, "test:furnace", furnaceData());
        generator.fuel = 1;
        furnace.inputs.add("ore");

        run(4_000);

        assertThat(furnace.outputs).containsExactly("bar");
        assertThat(furnace.inputs).isEmpty();
        assertThat(generator.fuel).isZero();
    }

    private List<MetalLoops.Entry> allRecipeEntries() {
        List<MetalLoops.Entry> entries = new ArrayList<>();
        lists.recipes()
                .all()
                .forEach((id, recipe) -> entries.add(
                        new MetalLoops.Entry(id, inParts(recipe.ingredients()), outParts(recipe.results()), false)));
        return entries;
    }

    private static List<MetalLoops.Part> inParts(List<RecipeType.Ingredient> ingredients) {
        List<MetalLoops.Part> parts = new ArrayList<>();
        for (RecipeType.Ingredient each : ingredients) {
            parts.add(new MetalLoops.Part(each.what().name(), each.count()));
        }
        return parts;
    }

    private static List<MetalLoops.Part> outParts(List<RecipeType.Result> results) {
        List<MetalLoops.Part> parts = new ArrayList<>();
        for (RecipeType.Result each : results) {
            parts.add(new MetalLoops.Part(each.what().name(), each.count()));
        }
        return parts;
    }

    private static SavedData smelterData() {
        return new SavedData(
                6,
                Map.of(
                        "Type",
                        SMELTER,
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        List.of(),
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        0L));
    }

    private static SavedData furnaceData() {
        return new SavedData(
                1,
                Map.of(
                        "Type",
                        "test:furnace",
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        List.of(),
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        0L));
    }

    static final class TextItems implements ItemStacks<String> {
        @Override
        public String id(String stack) {
            return stack;
        }

        @Override
        public int count(String stack) {
            return 1;
        }

        @Override
        public String withCount(String stack, int count) {
            return stack;
        }

        @Override
        public int maxCount(String stack) {
            return 1;
        }

        @Override
        public boolean same(String one, String other) {
            return one.equals(other);
        }

        @Override
        public Object write(String stack) {
            return stack;
        }

        @Override
        public String read(Object saved) {
            return (String) saved;
        }
    }

    static final class Host implements BlockHost<String>, Slots<String> {
        final List<String> inputs = new ArrayList<>();
        final List<String> outputs = new ArrayList<>();
        int fuel;
        int room = 1_000;

        @Override
        public BlockHost.Neighbour beside(Face face, java.util.function.Function<BlockPos, BlockHost.Tanks> asked) {
            return null;
        }

        SavedData saved;

        @Override
        public void save(SavedData data) {
            net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleSave.check(data);
            saved = data;
        }

        @Override
        public Slots<String> slots() {
            return this;
        }

        @Override
        public boolean take(List<String> ingredients) {
            List<String> left = new ArrayList<>(inputs);
            boolean allThere = ingredients.stream().allMatch(left::remove);
            if (!allThere) {
                return false;
            }
            ingredients.forEach(inputs::remove);
            return true;
        }

        @Override
        public boolean fits(List<String> results) {
            return outputs.size() + results.size() <= room;
        }

        @Override
        public boolean couldFit(List<String> results) {
            return outputs.size() + results.size() <= room;
        }

        @Override
        public boolean add(List<String> results) {
            if (!fits(results)) {
                return false;
            }
            outputs.addAll(results);
            return true;
        }

        @Override
        public long stored() {
            return outputs.size();
        }

        @Override
        public long useFuel() {
            if (fuel == 0) {
                return 0;
            }
            fuel--;
            return 4_000;
        }

        @Override
        public String stack(String item, int count) {
            return item;
        }

        Recipe.Rank benchRank = new Recipe.Rank(1, 1, "bench");
        Recipe<String> contents;

        @Override
        public Optional<List<String>> pick(List<RecipeType.Ingredient> ingredients) {
            List<String> left = new ArrayList<>(inputs);
            List<String> picked = ingredients.stream()
                    .flatMap(each -> java.util.Collections.nCopies(
                            each.count(), each.what().name())
                            .stream())
                    .toList();
            return picked.stream().allMatch(left::remove) ? Optional.of(picked) : Optional.empty();
        }

        @Override
        public Surroundings around() {
            return null;
        }

        @Override
        public Recipe<String> nextRecipe(MachineType type, java.util.function.Predicate<Recipe<String>> wanted) {
            return null;
        }
    }
}
