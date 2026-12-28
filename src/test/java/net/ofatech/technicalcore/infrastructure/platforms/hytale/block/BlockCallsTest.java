package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.EmptyItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.model.PlayerInfo;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.structure.Check;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Shape;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeFrequencies;
import net.ofatech.technicalcore.fakes.FakePlayerData;
import net.ofatech.technicalcore.fakes.FakePlayers;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** Each call of {@code api.blocks()} reaches its own rule with its own arguments, and refuses who may not. */
@SuppressWarnings({"unchecked", "rawtypes"})
class BlockCallsTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(2, 2));
    private static final PlayerId ABSENT = PlayerId.of(new UUID(3, 3));
    private static final String FREQ = "line-one";

    private static final BlockPos FURNACE = new BlockPos(0, 0, 0);
    private static final BlockPos SWITCH = new BlockPos(0, 0, -3);
    private static final BlockPos SENSOR = new BlockPos(0, 0, -6);
    private static final BlockPos PIPE = new BlockPos(20, 0, 0);
    private static final BlockPos CONVERTER = new BlockPos(30, 0, 0);
    private static final BlockPos CRANK = new BlockPos(40, 0, 0);
    private static final BlockPos TANK = new BlockPos(50, 0, 0);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks = new PlacedBlocks<>(
            "world",
            "",
            lists,
            new PlacedBlocksTest.TextItems(),
            new DomainEventBus(log),
            log,
            new FakeFrequencies(new Frequency(FREQ, cc(OWNER), "Line one", true, Instant.now())));
    private final Bag bag = new Bag();
    private final Set<BlockPos> forbidden = new HashSet<>();
    private final List<BlockPos> asked = new ArrayList<>();
    private final List<Object> checked = new ArrayList<>();
    private final FakePlayers players = new FakePlayers();
    private final BlockCalls calls;

    BlockCallsTest() {
        lists.machines()
                .add(
                        "test",
                        "test:furnace",
                        0,
                        () -> MachineType.of(
                                "Furnace",
                                List.of(
                                        MachineType.Tier.of(1_000, 500, Map.of()),
                                        MachineType.Tier.of(2_000, 1_000, Map.of("copper", 1))),
                                1));
        lists.upgrades().add("test", "test:speed", 0, () -> UpgradeType.of("speed", 100));
        lists.signals().add("test", "test:switch", 0, SignalType::of);
        lists.signals().add("test", "test:sensor", 0, SignalType::stockSensor);
        lists.pipes().add("test", "test:pipe", 0, () -> PipeType.carrying(ContentKind.ITEMS, 8));
        lists.converters().add("test", "test:converter", 0, () -> ConverterType.of(1_000, 1_000, 120));
        lists.sources().add("test", "test:crank", 0, () -> SourceType.turnedByHand(200, 30, 2_000));
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, 16_000_000));
        place(FURNACE, BlockKind.MACHINE, "test:furnace");
        place(SWITCH, BlockKind.SIGNAL, "test:switch");
        place(SENSOR, BlockKind.SIGNAL, "test:sensor");
        place(PIPE, BlockKind.PIPE, "test:pipe");
        place(CONVERTER, BlockKind.CONVERTER, "test:converter");
        place(CRANK, BlockKind.SOURCE, "test:crank");
        place(TANK, BlockKind.TANK, "test:tank");
        calls = new BlockCalls(
                new Fake(),
                () -> List.of(new Bucket("bucket", "bucket_water", "test:water")),
                new PlayerNames(players, new FakePlayerData()));
    }

    @Test
    void everyPlayerChangeRefusesAStrangerAndAnAbsentPlayer() {
        var ownersOnly = ownersOnly();
        bag.items.addAll(List.of("speed", "copper", "bucket_water"));
        Readout before = blocks.readout(FURNACE).orElseThrow();

        ownersOnly.forEach((name, call) -> {
            assertThat(code(call.apply(STRANGER))).as(name).isEqualTo("Machine.NotOwner");
            assertThat(code(call.apply(ABSENT))).as(name).isEqualTo("Machine.TooFar");
        });
        assertThat(code(calls.stockSensor(ABSENT, at(SENSOR)))).isEqualTo("Machine.TooFar");
        assertThat(code(calls.press(ABSENT, at(CRANK)))).isEqualTo("Machine.TooFar");
        assertThat(code(calls.resetFuse(ABSENT, at(FURNACE)))).isEqualTo("Machine.TooFar");
        assertThat(blocks.readout(FURNACE)).contains(before);
        assertThat(bag.items).containsExactly("speed", "copper", "bucket_water");
    }

    @Test
    void protectionModsAreAskedBeforeEveryCallThatTakesAPlayer() {
        forbidden.addAll(List.of(FURNACE, SWITCH, SENSOR, PIPE, CONVERTER, CRANK, TANK));
        bag.items.addAll(List.of("speed", "copper", "bucket_water"));
        Readout before = blocks.readout(FURNACE).orElseThrow();

        ownersOnly()
                .forEach((name, call) -> assertThat(code(call.apply(OWNER)))
                        .as(name)
                        .isEqualTo(
                                name.startsWith("setStock") ? "Machine.StockNotAllowed" : "Machine.NotAllowedThere"));

        assertThat(blocks.readout(FURNACE)).contains(before);
        assertThat(bag.items).containsExactly("speed", "copper", "bucket_water");
    }

    private Map<String, Function<PlayerId, CompletableFuture<? extends Result<?>>>> ownersOnly() {
        return Map.ofEntries(
                Map.entry("setFace", who -> calls.setFace(who, at(FURNACE), Face.UP, false)),
                Map.entry("setPrivate", who -> calls.setPrivate(who, at(FURNACE), true)),
                Map.entry("trust", who -> calls.trust(who, at(FURNACE), STRANGER)),
                Map.entry("untrust", who -> calls.untrust(who, at(FURNACE), STRANGER)),
                Map.entry("setStockThresholds", who -> calls.setStockThresholds(who, at(SENSOR), 1, 2)),
                Map.entry("switches", who -> calls.switches(who, at(FURNACE))),
                Map.entry("setRun", who -> calls.setRun(who, at(FURNACE), Run.NEVER)),
                Map.entry("setSwitch", who -> calls.setSwitch(who, at(FURNACE), SWITCH)),
                Map.entry("linkFrequency", who -> calls.linkFrequency(who, at(FURNACE), FREQ)),
                Map.entry("frequencySwitches", who -> calls.frequencySwitches(who, at(FURNACE))),
                Map.entry("setSwitchFrequency", who -> calls.setSwitchFrequency(who, at(SWITCH), FREQ)),
                Map.entry("copySettings", who -> calls.copySettings(who, at(FURNACE))),
                Map.entry(
                        "pasteSettings",
                        who -> calls.pasteSettings(
                                who,
                                at(FURNACE),
                                new MachineSettings(at(FURNACE), Set.of(Face.UP), List.of(), null, null, null))),
                Map.entry("setMode", who -> calls.setMode(who, at(CONVERTER), Readout.Mode.TO_SHAFT)),
                Map.entry("setPipeFace", who -> calls.setPipeFace(who, at(PIPE), Face.UP, PipeFace.CONNECT)),
                Map.entry("emptyBucket", who -> calls.emptyBucket(who, at(TANK))),
                Map.entry("fillBucket", who -> calls.fillBucket(who, at(TANK))),
                Map.entry("addUpgrade", who -> calls.addUpgrade(who, at(FURNACE), "speed")),
                Map.entry("removeUpgrade", who -> calls.removeUpgrade(who, at(FURNACE), 0)),
                Map.entry("raiseTier", who -> calls.raiseTier(who, at(FURNACE), 0)));
    }

    @Test
    void whoMayNotUseAPrivateBlockCannotTurnACrankResetAFuseOrReadASensor() {
        ok(calls.setPrivate(OWNER, at(CRANK), true));

        assertThat(code(calls.press(STRANGER, at(CRANK)))).isEqualTo("Machine.Private");
        assertThat(code(calls.resetFuse(STRANGER, at(CRANK)))).isEqualTo("Machine.Private");
        assertThat(code(calls.stockSensor(STRANGER, at(SENSOR)))).isEqualTo("done");
        ok(calls.setPrivate(OWNER, at(SENSOR), true));
        assertThat(code(calls.stockSensor(STRANGER, at(SENSOR)))).isEqualTo("Machine.StockNotAllowed");
    }

    @Test
    void protectionModsAreAskedAboutTheStockSensorTheCrankTheFuseAndBuckets() {
        forbidden.add(SENSOR);
        forbidden.add(CRANK);
        forbidden.add(TANK);
        bag.items.add("bucket_water");

        assertThat(code(calls.emptyBucket(OWNER, at(TANK)))).isEqualTo("Machine.NotAllowedThere");
        assertThat(code(calls.fillBucket(OWNER, at(TANK)))).isEqualTo("Machine.NotAllowedThere");
        assertThat(bag.items).containsExactly("bucket_water");
        assertThat(code(calls.stockSensor(OWNER, at(SENSOR)))).isEqualTo("Machine.StockNotAllowed");
        assertThat(code(calls.setStockThresholds(OWNER, at(SENSOR), 1, 2))).isEqualTo("Machine.StockNotAllowed");
        assertThat(code(calls.press(OWNER, at(CRANK)))).isEqualTo("Machine.NotAllowedThere");
        assertThat(code(calls.resetFuse(OWNER, at(CRANK)))).isEqualTo("Machine.NotAllowedThere");
    }

    @Test
    void aPipeSideAsksAboutTheBlockBesideIt() {
        PipeFace pull = PipeFace.of(FaceMode.PULL, Filter.NONE);
        BlockPos above = PIPE.next(Face.UP);
        forbidden.add(above);

        assertThat(code(calls.setPipeFace(OWNER, at(PIPE), Face.UP, pull))).isEqualTo("Machine.NotAllowedThere");
        assertThat(asked).containsExactly(PIPE, above);

        forbidden.clear();
        assertThat(code(calls.setPipeFace(OWNER, at(PIPE), Face.UP, pull))).isEqualTo("done");
        assertThat(blocks.readout(PIPE).orElseThrow().pipe().get(Face.UP)).isEqualTo(pull);
    }

    @Test
    void readingCallsAnswerForTheBlockAsked() {
        assertThat(calls.read(at(FURNACE)).join().value())
                .isEqualTo(blocks.readout(FURNACE).orElseThrow());
        assertThat(code(calls.read(at(new BlockPos(9, 9, 9))))).isEqualTo("Machine.Gone");
        assertThat(calls.signal(at(SWITCH)).join().value()).isEqualTo(blocks.signal(SWITCH));
        assertThat(calls.signalSetting(at(FURNACE)).join().value().run()).isEqualTo(Run.ALWAYS);

        Shape shape = null;
        assertThat(calls.checkShape(at(FURNACE), OWNER, shape).join().value().state())
                .isEqualTo(Check.State.CANNOT_TELL);
        assertThat(checked).containsExactly(FURNACE, OWNER, shape);
    }

    @Test
    void facePrivacyAndTrustReachTheBlock() {
        players.join(new PlayerInfo(STRANGER, "Sam"));

        ok(calls.setFace(OWNER, at(FURNACE), Face.UP, false));
        assertThat(blocks.readout(FURNACE).orElseThrow().closed()).containsExactly(Face.UP);
        ok(calls.setFace(OWNER, at(FURNACE), Face.UP, true));
        assertThat(blocks.readout(FURNACE).orElseThrow().closed()).isEmpty();
        ok(calls.setPrivate(OWNER, at(FURNACE), true));
        assertThat(blocks.access(FURNACE).closed()).isTrue();
        ok(calls.trust(OWNER, at(FURNACE), STRANGER));
        assertThat(blocks.access(FURNACE).trusted()).containsExactly(STRANGER);
        ok(calls.untrust(OWNER, at(FURNACE), STRANGER));
        assertThat(blocks.access(FURNACE).trusted()).isEmpty();
        ok(calls.setPrivate(OWNER, at(FURNACE), false));
        assertThat(blocks.access(FURNACE).closed()).isFalse();
    }

    @Test
    void stockThresholdsKeepTheirOrder() {
        ok(calls.setStockThresholds(OWNER, at(SENSOR), 3, 5));

        var reading = calls.stockSensor(OWNER, at(SENSOR)).join().value();
        assertThat(reading.low()).isEqualTo(3);
        assertThat(reading.high()).isEqualTo(5);
    }

    @Test
    void runAndSwitchCallsWithAndWithoutAPlayer() {
        assertThat(calls.switches(OWNER, at(FURNACE)).join().value())
                .extracting(SwitchChoice::at)
                .contains(SWITCH);
        assertThat(calls.switches(at(FURNACE)).join().value())
                .extracting(SwitchChoice::at)
                .contains(SWITCH);

        ok(calls.setRun(OWNER, at(FURNACE), Run.NEVER));
        assertThat(setting(FURNACE).run()).isEqualTo(Run.NEVER);
        ok(calls.setRun(at(FURNACE), Run.WITH_SIGNAL));
        assertThat(setting(FURNACE).run()).isEqualTo(Run.WITH_SIGNAL);

        ok(calls.setSwitch(OWNER, at(FURNACE), SWITCH));
        assertThat(setting(FURNACE).switchAt()).isEqualTo(SWITCH);
        ok(calls.setSwitch(OWNER, at(FURNACE), null));
        assertThat(setting(FURNACE).switchAt()).isNull();
        ok(calls.setSwitch(at(FURNACE), SWITCH));
        assertThat(setting(FURNACE).switchAt()).isEqualTo(SWITCH);
        ok(calls.setSwitch(at(FURNACE), null));
        assertThat(setting(FURNACE).switchAt()).isNull();
    }

    @Test
    void frequencyCallsWithAndWithoutAPlayer() {
        ok(calls.setSwitchFrequency(OWNER, at(SWITCH), FREQ));
        assertThat(switchFrequency()).isEqualTo(FREQ);
        ok(calls.setSwitchFrequency(at(SWITCH), null));
        assertThat(switchFrequency()).isNull();
        ok(calls.setSwitchFrequency(at(SWITCH), FREQ));
        assertThat(switchFrequency()).isEqualTo(FREQ);

        assertThat(calls.frequencySwitches(OWNER, at(FURNACE)).join().value()).isNotEmpty();
        assertThat(calls.frequencySwitches(at(FURNACE)).join().value()).isNotEmpty();

        ok(calls.linkFrequency(OWNER, at(FURNACE), FREQ));
        assertThat(setting(FURNACE).frequency()).isEqualTo(FREQ);
        ok(calls.linkFrequency(OWNER, at(FURNACE), null));
        assertThat(setting(FURNACE).frequency()).isNull();
        ok(calls.linkFrequency(at(FURNACE), FREQ));
        assertThat(setting(FURNACE).frequency()).isEqualTo(FREQ);
        ok(calls.linkFrequency(at(FURNACE), null));
        assertThat(setting(FURNACE).frequency()).isNull();
    }

    @Test
    void settingsModeCrankAndFuse() {
        ok(calls.setFace(OWNER, at(FURNACE), Face.UP, false));
        MachineSettings copied = calls.copySettings(OWNER, at(FURNACE)).join().value();
        assertThat(copied.closed()).containsExactly(Face.UP);
        ok(calls.setFace(OWNER, at(FURNACE), Face.UP, true));
        ok(calls.pasteSettings(OWNER, at(FURNACE), copied));
        assertThat(blocks.readout(FURNACE).orElseThrow().closed()).containsExactly(Face.UP);

        ok(calls.setMode(OWNER, at(CONVERTER), Readout.Mode.TO_SHAFT));
        assertThat(blocks.readout(CONVERTER).orElseThrow().mode()).isEqualTo(Readout.Mode.TO_SHAFT);

        ok(calls.press(OWNER, at(CRANK)));
        assertThat(code(calls.press(OWNER, at(FURNACE)))).isEqualTo("Machine.NoCrank");
        assertThat(code(calls.resetFuse(OWNER, at(FURNACE)))).isEqualTo("Machine.NoOpenFuse");
    }

    @Test
    void bucketsUpgradesAndTiersUseTheCallersItems() {
        bag.items.add("bucket_water");
        ok(calls.emptyBucket(OWNER, at(TANK)));
        assertThat(bag.items).containsExactly("bucket");
        ok(calls.fillBucket(OWNER, at(TANK)));
        assertThat(bag.items).containsExactly("bucket_water");

        bag.items.add("speed");
        ok(calls.addUpgrade(OWNER, at(FURNACE), "speed"));
        assertThat(blocks.readout(FURNACE).orElseThrow().upgrades()).containsExactly("speed");
        ok(calls.removeUpgrade(OWNER, at(FURNACE), 0));
        assertThat(blocks.readout(FURNACE).orElseThrow().upgrades()).isEmpty();
        assertThat(bag.items).containsExactly("bucket_water", "speed");

        bag.items.add("copper");
        ok(calls.raiseTier(OWNER, at(FURNACE), 1));
        assertThat(blocks.readout(FURNACE).orElseThrow().tier()).isEqualTo(2);
        assertThat(bag.items).containsExactly("bucket_water", "speed");
    }

    private net.ofatech.technicalcore.domain.signal.SignalSetting setting(BlockPos pos) {
        return calls.signalSetting(at(pos)).join().value();
    }

    /** A switch has no run setting, so its frequency is read from what it saves. */
    private Object switchFrequency() {
        var saved = blocks.unload(SWITCH);
        blocks.load(SWITCH, BlockKind.SIGNAL, "test:switch", saved, Face.EAST, new Host());
        return saved.values().get("Frequency");
    }

    private void place(BlockPos pos, BlockKind kind, String type) {
        blocks.load(pos, kind, type, null, Face.EAST, new Host());
        blocks.own(pos, OWNER);
    }

    private static BlockAddress at(BlockPos pos) {
        return new BlockAddress("world", pos);
    }

    private static String code(CompletableFuture<? extends Result<?>> answer) {
        Result<?> result = answer.join();
        return result.isFailure() ? result.error().code() : "done";
    }

    private static void ok(CompletableFuture<? extends Result<?>> answer) {
        assertThat(code(answer)).isEqualTo("done");
    }

    private static net.ofatech.controlcore.domain.model.PlayerId cc(PlayerId id) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(id.value());
    }

    private final class Fake implements BlockCalls.Worlds, BlockCalls.Spot {

        @Override
        public <T> CompletableFuture<Result<T>> ask(BlockAddress at, Function<BlockCalls.Spot, Result<T>> question) {
            return CompletableFuture.completedFuture(question.apply(this));
        }

        @Override
        public PlacedBlocks<ItemStack> blocks() {
            return (PlacedBlocks) blocks;
        }

        @Override
        public BlockCalls.Caller caller(PlayerId id, BlockPos pos) {
            if (id.equals(ABSENT)) {
                return null;
            }
            return new BlockCalls.Caller() {
                @Override
                public Visitor visitor() {
                    return new Visitor(id, false, 2, 5);
                }

                @Override
                public BagPurse<ItemStack> purse() {
                    return (BagPurse) bag;
                }

                @Override
                public boolean mayUse(BlockPos where) {
                    asked.add(where);
                    return !forbidden.contains(where);
                }
            };
        }

        @Override
        public Check check(BlockPos main, PlayerId owner, Shape shape) {
            checked.addAll(java.util.Arrays.asList(main, owner, shape));
            return new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of(main));
        }
    }

    private static final class Bag implements BagPurse<String> {
        final List<String> items = new ArrayList<>();

        @Override
        public ItemContainer bag() {
            return EmptyItemContainer.INSTANCE;
        }

        @Override
        public Optional<List<String>> take(Map<String, Integer> wanted) {
            if (!items.containsAll(wanted.keySet())) {
                return Optional.empty();
            }
            wanted.keySet().forEach(items::remove);
            return Optional.of(List.copyOf(wanted.keySet()));
        }

        @Override
        public void give(String item) {
            items.add(item);
        }

        @Override
        public void giveNew(String item) {
            items.add(item);
        }
    }

    private static final class Host extends PlacedBlocksTest.Host {
        @Override
        public Ground ground() {
            return new Ground() {
                @Override
                public Site.Cell cell(BlockPos at) {
                    return null;
                }

                @Override
                public long changes(BlockPos at) {
                    return 0;
                }

                @Override
                public long claimChanges() {
                    return 0;
                }

                @Override
                public Site.Land land(PlayerId owner, BlockPos at) {
                    return Site.Land.ALLOWED;
                }

                @Override
                public Site.Land use(PlayerId player, BlockPos at) {
                    return Site.Land.ALLOWED;
                }

                @Override
                public boolean claimsReadable() {
                    return true;
                }

                @Override
                public Signal signal(BlockPos at) {
                    return Signal.ON;
                }
            };
        }
    }
}
