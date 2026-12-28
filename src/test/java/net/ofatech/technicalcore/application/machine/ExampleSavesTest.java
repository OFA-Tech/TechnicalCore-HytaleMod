package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import net.ofatech.technicalcore.domain.machine.Job;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.Spread;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.FuseSave;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Wiring;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/**
 * One saved example of every block of ours, in {@code src/test/resources/saves/blocks.json}.
 *
 * <p>From the first release on that file is never changed: every later version must load it. Until then, delete it and
 * run this test to write it again from {@link #seed}.
 */
public class ExampleSavesTest {

    private static final Path EXAMPLES = Path.of("src/test/resources/saves/blocks.json");
    private static final Access OWNED = new Access(PlayerId.of(new UUID(1, 2)), true);
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
            .create();

    /** Kind and type of every block, from its asset file. The storage crate is Hytale's own and saves nothing of ours. */
    private static Map<String, String[]> assets() throws IOException {
        Map<String, String[]> blocks = new TreeMap<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/Server/Item/Items"))) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                JsonObject item = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                JsonElement ours = find(item, "TechnicalCoreBlock");
                if (ours != null) {
                    String type = ours.getAsJsonObject().get("Type").getAsString();
                    String kind = ours.getAsJsonObject().get("Kind").getAsString();
                    blocks.put(type, new String[] {
                        kind.replaceAll("(?<=[a-z])(?=[A-Z])", "_").toUpperCase(), type
                    });
                }
            }
        }
        return blocks;
    }

    private static JsonElement find(JsonObject object, String key) {
        for (var entry : object.entrySet()) {
            if (entry.getKey().equals(key)) {
                return entry.getValue();
            }
            if (entry.getValue().isJsonObject()) {
                JsonElement found = find(entry.getValue().getAsJsonObject(), key);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** How a save names a source's or converter's kind of power; electricity is not named. */
    private static String power(String type) {
        AddonLists lists = lists();
        String power = lists.sources()
                .find(type)
                .map(SourceType::kind)
                .or(() -> lists.converters()
                        .find(type)
                        .map(entry -> entry.to() == null ? entry.kind() : entry.kind() + ">" + entry.to()))
                .orElse(PowerKind.ELECTRICITY);
        return power.equals(PowerKind.ELECTRICITY) ? null : power;
    }

    private static AddonLists lists() {
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        new OwnBlocks(lists, new FakeSettings().api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
        return lists;
    }

    /** What an example is made from: as much in it as the block can hold. */
    private static SavedData seed(BlockKind kind, String type) {
        String name = type.substring(type.indexOf(':') + 1);
        return switch (kind) {
            case BIG_TANK, BIG_TANK_CASING -> null;
            case STORE, USER, DIGGER -> MachineFormats.BATTERY.write(new MachineBlock<>(type, OWNED, 1_234L));
            case SENDER, RECEIVER -> MachineFormats.SIGNAL.write(new MachineBlock<>(type, OWNED, "furnace-line"));
            case SIGNAL ->
                type.equals("technicalcore:stock_sensor")
                        ? StockSensor.FORMAT.write(
                                new MachineBlock<>(type, OWNED, new StockSensor(3, 5, true, "furnace-line")))
                        : MachineFormats.SIGNAL.write(new MachineBlock<>(type, OWNED, "furnace-line"));
            case SOURCE ->
                MachineFormats.GENERATOR.write(new MachineBlock<>(
                        type,
                        OWNED,
                        new GeneratorData(
                                700,
                                320,
                                5,
                                name.endsWith("generator") || name.equals("engine") || name.equals("firebox")
                                        ? new TankData("test:fuel", 250)
                                        : TankData.EMPTY)));
            case LINE ->
                CableData.FORMAT.write(new CableData(12, Set.of(Face.UP), name.endsWith("heat_pipe") ? 40 : 0));
            case TANK ->
                TankData.FORMAT.write(new MachineBlock<>(type, OWNED, new TankData("sciencecore:water", 5_000)));
            case CONVERTER -> ConverterSave.FORMAT.write(new MachineBlock<>(type, OWNED, converter(name)));
            case PIPE -> PipeSave.FORMAT.write(new MachineBlock<>(type, OWNED, pipe()));
            case MACHINE ->
                MachineFormats.<String>machine(item -> item, item -> (String) item)
                        .write(new MachineBlock<>(type, OWNED, machine()));
            case SHAFT, SMALL_GEAR, LARGE_GEAR, GEARBOX -> null;
            case FUSE -> FuseSave.FORMAT.write(new MachineBlock<>(type, OWNED, new FuseSave(Face.WEST, 1_000, 500)));
            case COLLECTOR -> MachineFormats.BATTERY.write(new MachineBlock<>(type, OWNED, 0L));
            case SORTER -> MachineFormats.BATTERY.write(new MachineBlock<>(type, OWNED, 0L));
        };
    }

    private static ConverterSave converter(String name) {
        TankData water = new TankData("sciencecore:water", 800);
        TankData steam = new TankData("sciencecore:steam", 100, 2_257);
        boolean boils = name.equals("boiler");
        boolean runsOnSteam = name.equals("steam_engine") || name.equals("turbine");
        return new ConverterSave(
                name.equals("converter"),
                boils ? new ConverterData(0, 0) : new ConverterData(50, 7),
                boils ? water : TankData.EMPTY,
                boils || runsOnSteam ? steam : TankData.EMPTY,
                boils ? 200 : 0,
                runsOnSteam ? 30 : 0);
    }

    private static PipeSave pipe() {
        Filter filter = Filter.of(List.of("ore", "#Type=Ore", "sciencecore:water"), false)
                .withAmount("ore", 13)
                .withSource("#Type=Ore", "ore")
                .withKind("sciencecore:water", "technicalcore:liquids");
        return new PipeSave(Map.of(
                Face.UP, PipeFace.of(FaceMode.PULL, filter).withSpread(Spread.FURTHEST),
                Face.DOWN, PipeFace.of(FaceMode.PUSH, filter.withAllBut(true)).withPriority(-4),
                Face.EAST, PipeFace.of(FaceMode.CLOSED, Filter.NONE)));
    }

    /** The electric furnace has no tanks and takes no heat. */
    private static MachineData<String> machine() {
        Job<String> job = new Job<>(List.of("ore"), List.of("bar", "slag"), 1_000, 400, List.of(100, 25));
        return new MachineData<>(
                1,
                List.of("TechnicalCore_Upgrade_Speed", "TechnicalCore_Upgrade_Energy"),
                List.of("plate"),
                900,
                List.of(job),
                List.of(),
                0,
                0,
                Map.of("items", Map.of(Face.UP, SideMode.IN, Face.DOWN, SideMode.OUT)),
                new Wiring(Run.WITH_SIGNAL, new BlockPos(0, 1, -3)));
    }

    /** Loads one block into a world of its own and saves it again. */
    public static SavedData reloaded(BlockKind kind, String type, SavedData saved) {
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        new OwnBlocks(lists, new FakeSettings().api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER).setup(null);
        RecordingLog log = new RecordingLog();
        PlacedBlocks<String> blocks =
                new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
        BlockPos pos = new BlockPos(0, 0, 0);
        blocks.load(pos, kind, type, saved, Face.EAST, new PlacedBlocksTest.Host());
        if (saved != null) {
            assertThat(blocks.readout(pos).map(Readout::state))
                    .as("%s is not kept aside as unreadable", type)
                    .get()
                    .isNotIn(Readout.State.TYPE_MISSING, Readout.State.UNREADABLE, Readout.State.OTHER_KIND);
        }
        return blocks.unload(pos);
    }

    private static JsonElement json(SavedData data) {
        return data == null ? new JsonObject() : GSON.toJsonTree(data);
    }

    private static SavedData saved(JsonElement example) {
        if (example.getAsJsonObject().isEmpty()) {
            return null;
        }
        Map<String, Object> values = GSON.fromJson(
                example.getAsJsonObject().get("values"), new TypeToken<Map<String, Object>>() {}.getType());
        return new SavedData(example.getAsJsonObject().get("version").getAsInt(), values);
    }

    @Test
    void originalStockSensorSaveLoadsWithoutAFrequency() {
        SavedData old = saved(JsonParser.parseString("""
                {"values":{"High":5,"Low":3,"On":true,
                "Owner":"00000000-0000-0001-0000-000000000002","Private":true,
                "Type":"technicalcore:stock_sensor"},"version":2}
                """));
        SavedData now = reloaded(BlockKind.SIGNAL, "technicalcore:stock_sensor", old);
        assertThat(now.version()).isEqualTo(3);
        assertThat(now.values()).isEqualTo(old.values());
    }

    /** The electric furnace and collector examples as the build before wireless frequencies wrote them. */
    @Test
    void savesFromBeforeFrequenciesLoadAndLoseNothing() {
        SavedData furnace = saved(JsonParser.parseString("""
                {"values":{"Energy":900,"Jobs":[{"Chances":[100,25],"Paid":400,"Joules":1000,"Ingredients":["ore"],
                "Results":["bar","slag"]}],"Owner":"00000000-0000-0001-0000-000000000002","PaidForTier":["plate"],
                "Private":true,"Run":"WITH_SIGNAL","Sides":{"items":{"DOWN":"OUT","UP":"IN"}},
                "Signal":{"X":0,"Y":1,"Z":-3},"Tier":1,"Type":"technicalcore:electric_furnace",
                "Upgrades":["TechnicalCore_Upgrade_Speed","TechnicalCore_Upgrade_Energy"]},"version":10}
                """))
                // No version 10 example had a trusted list.
                .with("Trusted", List.of("00000000-0000-0003-0000-000000000004"));
        SavedData now = reloaded(BlockKind.MACHINE, "technicalcore:electric_furnace", furnace);
        assertThat(now.version()).isEqualTo(11);
        assertThat(json(now).getAsJsonObject().get("values"))
                .isEqualTo(json(furnace).getAsJsonObject().get("values"));

        SavedData collector = saved(JsonParser.parseString("""
                {"values":{"Energy":0,"Owner":"00000000-0000-0001-0000-000000000002","Private":true,
                "Type":"technicalcore:collector"},"version":2}
                """));
        SavedData collected = reloaded(BlockKind.COLLECTOR, "technicalcore:collector", collector);
        assertThat(collected.version()).isEqualTo(3);
        assertThat(json(collected).getAsJsonObject().get("values"))
                .isEqualTo(json(collector).getAsJsonObject().get("values"));
    }

    @Test
    void theExampleOfEveryBlockLoadsAndLosesNothing() throws IOException {
        Map<String, String[]> assets = assets();
        if (Files.notExists(EXAMPLES)) {
            JsonObject written = new JsonObject();
            assets.forEach((type, block) -> {
                BlockKind kind = BlockKind.valueOf(block[0]);
                SavedData seed = seed(kind, type);
                if (seed != null) {
                    seed = seed.with("Power", power(type));
                }
                written.add(type, sorted(json(reloaded(kind, type, seed))));
            });
            Files.createDirectories(EXAMPLES.getParent());
            Files.writeString(EXAMPLES, GSON.toJson(written) + "\n");
            fail("Wrote " + EXAMPLES + "; look at it and commit it");
        }
        JsonObject examples = JsonParser.parseString(Files.readString(EXAMPLES)).getAsJsonObject();

        assertThat(examples.keySet()).as("an example for every block").containsAll(assets.keySet());
        examples.entrySet().forEach(example -> {
            String type = example.getKey();
            assertThat(assets)
                    .as("%s is still a block; an example is never dropped", type)
                    .containsKey(type);
            BlockKind kind = BlockKind.valueOf(assets.get(type)[0]);
            SavedData old = saved(example.getValue());

            SavedData now = reloaded(kind, type, old);

            // A newer format writes more than the old one did; then loading it is all that can be asked here.
            if (old == null || now.version() == old.version()) {
                assertThat(json(now)).as(type).isEqualTo(example.getValue());
            }
        });
    }

    private static JsonElement sorted(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject object = new JsonObject();
            element.getAsJsonObject().keySet().stream()
                    .sorted()
                    .forEach(key ->
                            object.add(key, sorted(element.getAsJsonObject().get(key))));
            return object;
        }
        return element;
    }
}
