package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeBlockChanger;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Every block of ours that holds items or liquid, restarted and broken in the middle of its work. A new block asset
 * fails {@link #everyBlockIsEitherHereOrHoldsNothing()} until it is added to one of the two lists.
 */
class HoldingBlocksTest {

    private static final String WATER = "sciencecore:water";
    private static final String STEAM = "sciencecore:steam";
    private static final String SPEED = "TechnicalCore_Upgrade_Speed";
    private static final String ENERGY = "TechnicalCore_Upgrade_Energy";

    /** Holds energy only, or nothing that TechnicalCore must spill itself. The storage crate is Hytale's own
     * container, and so is the collector (ItemContainerBlock, 24 slots): Hytale's ItemContainerSystems drops a
     * removed block's container contents on the ground, and the block item comes back through PlacedBlocks.drop.
     * A pipe moves within one step. */
    private static final List<String> HOLDS_NOTHING = List.of(
            "battery",
            "big_tank_casing",
            "cable",
            "collector",
            "converter",
            "electric_heater",
            "gear_large",
            "gear_small",
            "gearbox",
            "hand_crank",
            "heat_pipe",
            "lava_collector",
            "pipe",
            "reinforced_battery",
            "reinforced_cable",
            "reinforced_heat_pipe",
            "shaft",
            "fuse",
            "solar_panel",
            "sorter",
            "power_sender",
            "power_receiver",
            "smelter",
            "stock_sensor",
            "storage_crate",
            "switch",
            "water_wheel",
            "windmill");

    enum Holder {
        electric_furnace(BlockKind.MACHINE, 700),
        electric_tannery(BlockKind.MACHINE, 700),
        crusher(BlockKind.MACHINE, 700),
        alloy_smelter(BlockKind.MACHINE, 700),
        block_breaker(BlockKind.DIGGER, 1_200),
        block_placer(BlockKind.DIGGER, 1_200),
        generator(BlockKind.SOURCE, 1_500),
        firebox(BlockKind.SOURCE, 1_500),
        high_heat_firebox(BlockKind.SOURCE, 1_500),
        reinforced_generator(BlockKind.SOURCE, 1_500),
        engine(BlockKind.SOURCE, 1_500),
        boiler(BlockKind.CONVERTER, 8_000),
        steam_engine(BlockKind.CONVERTER, 300),
        turbine(BlockKind.CONVERTER, 300),
        tank(BlockKind.TANK, 500);

        final BlockKind kind;
        /** A time at which it is in the middle of its work. */
        final int midway;

        Holder(BlockKind kind, int midway) {
            this.kind = kind;
            this.midway = midway;
        }

        String type() {
            return "technicalcore:" + name();
        }

        /** What one job of the machine takes. */
        List<String> job() {
            return switch (this) {
                case electric_furnace, electric_tannery -> List.of("ore");
                case crusher -> List.of("Rock_Stone_Cobble");
                case alloy_smelter -> List.of("Ingredient_Bar_Copper", "Ingredient_Bar_Iron");
                default -> List.of();
            };
        }
    }

    @Test
    void everyBlockIsEitherHereOrHoldsNothing() throws IOException {
        Pattern block = Pattern.compile("TechnicalCore_(?!Upgrade_|Radiation_Medicine|Wrench|Crushed_)(\\w+)\\.json");
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/Server/Item/Items"))) {
            List<String> ours = files.map(
                            file -> block.matcher(file.getFileName().toString()))
                    .filter(Matcher::matches)
                    .map(match -> match.group(1).toLowerCase())
                    .toList();
            List<String> listed = new ArrayList<>(HOLDS_NOTHING);
            Stream.of(Holder.values()).forEach(holder -> listed.add(holder.name()));
            // BigTankBlocksTest checks its guarded removal and reload; the filled drop is deferred.
            listed.add("big_tank");

            assertThat(ours).containsExactlyInAnyOrderElementsOf(listed);
        }
    }

    @ParameterizedTest
    @EnumSource(Holder.class)
    void restartingAllTheTimeLosesAndDoublesNothing(Holder holder) {
        World steady = new World(holder);
        steady.run(34_500);
        World restarted = new World(holder);
        for (int i = 0; i < 30; i++) {
            // Longer than a digger takes to get ready, and never in step with a job.
            restarted.run(1_150);
            restarted.restart();
        }

        if (holder != Holder.tank) {
            assertThat(steady.holdings()).as("it did its work").isNotEqualTo(new World(holder).holdings());
        }
        assertThat(restarted.holdings()).isEqualTo(steady.holdings());
        if (!holder.job().isEmpty()) {
            assertThat(restarted.blocks.remove(restarted.subject).orElseThrow().drops())
                    .filteredOn(item -> !holder.job().contains(item))
                    .containsExactlyInAnyOrder(SPEED, ENERGY);
        }
    }

    @ParameterizedTest
    @EnumSource(Holder.class)
    void brokenInTheMiddleOfItsWorkItGivesEverythingOnce(Holder holder) {
        World world = new World(holder);
        world.run(holder.midway);
        SavedData before = world.restart();

        var removed = world.blocks.remove(world.subject).orElseThrow();

        assertThat(world.blocks.remove(world.subject)).isEmpty();
        world.assertNothingLostOrDoubled(before, removed);
    }

    /** One holder with what it needs to work. */
    private static final class World {
        final Holder holder;
        final BlockPos subject;
        final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        final PlacedBlocks<String> blocks;
        final FakeBlockChanger changer = new FakeBlockChanger();
        final Map<BlockPos, Placed> placed = new LinkedHashMap<>();

        World(Holder holder) {
            this.holder = holder;
            new OwnBlocks(lists, new FakeSettings().api, net.ofatech.technicalcore.fakes.FakeMaterials.WATER)
                    .setup(null);
            RecordingLog log = new RecordingLog();
            blocks = new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
            subject = switch (holder) {
                case electric_furnace, electric_tannery, crusher, alloy_smelter, block_breaker, block_placer -> at(2);
                default -> at(0);
            };
            switch (holder) {
                case electric_furnace, electric_tannery, crusher, alloy_smelter -> {
                    powered();
                    var inputs = place(2, holder.kind, holder.type(), null).inputs;
                    for (int i = 0; i < 3; i++) {
                        inputs.addAll(holder.job());
                    }
                    // Upgrades are items the machine holds too.
                    List.of(SPEED, ENERGY)
                            .forEach(item -> assertThat(blocks.addUpgrade(subject, item, purse())
                                            .isSuccess())
                                    .isTrue());
                }
                case block_breaker, block_placer -> {
                    powered();
                    PlacedBlocksTest.Host host = place(2, holder.kind, holder.type(), null);
                    blocks.own(at(2), PlayerId.of(UUID.randomUUID()));
                    if (holder == Holder.block_breaker) {
                        changer.world.put(at(3), "rock");
                    } else {
                        host.inputs.addAll(List.of("rock", "rock"));
                    }
                }
                case generator, reinforced_generator -> {
                    place(0, holder.kind, holder.type(), null).fuel = 3;
                    place(1, BlockKind.LINE, "technicalcore:cable", null);
                    place(2, BlockKind.STORE, "technicalcore:battery", null);
                }
                case firebox -> {
                    place(0, holder.kind, holder.type(), null).fuel = 3;
                    place(1, BlockKind.LINE, "technicalcore:heat_pipe", null);
                }
                case high_heat_firebox -> {
                    place(0, holder.kind, holder.type(), null).fuel = 3;
                    place(1, BlockKind.LINE, "technicalcore:heat_pipe", null);
                }
                case engine -> place(0, holder.kind, holder.type(), null).fuel = 3;
                case boiler -> {
                    place(0, holder.kind, holder.type(), converter(new TankData(WATER, 1_000), TankData.EMPTY));
                    place(1, BlockKind.LINE, "technicalcore:heat_pipe", null);
                    place(2, BlockKind.SOURCE, "technicalcore:firebox", null).fuel = 100;
                }
                case steam_engine, turbine ->
                    place(0, holder.kind, holder.type(), converter(TankData.EMPTY, new TankData(STEAM, 100, 2_257)));
                case tank ->
                    place(
                            0,
                            holder.kind,
                            holder.type(),
                            TankData.FORMAT.write(
                                    new MachineBlock<>(holder.type(), Access.NOBODY, new TankData(WATER, 5_000))));
            }
        }

        private static MachineActions.Purse<String> purse() {
            return new MachineActions.Purse<>() {
                @Override
                public void give(String stack) {}

                @Override
                public void giveNew(String item) {}

                @Override
                public Optional<List<String>> take(Map<String, Integer> items) {
                    return Optional.of(List.copyOf(items.keySet()));
                }
            };
        }

        private void powered() {
            place(0, BlockKind.SOURCE, "technicalcore:generator", null).fuel = 10;
            place(1, BlockKind.LINE, "technicalcore:cable", null);
        }

        private SavedData converter(TankData liquid, TankData gas) {
            return ConverterSave.FORMAT.write(new MachineBlock<>(
                    holder.type(),
                    Access.NOBODY,
                    new ConverterSave(false, new ConverterData(0, 0), liquid, gas, 0, 0)));
        }

        private PlacedBlocksTest.Host place(int x, BlockKind kind, String type, SavedData saved) {
            PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
            blocks.load(at(x), kind, type, saved, Face.EAST, host);
            placed.put(at(x), new Placed(kind, type, host));
            return host;
        }

        void run(int millis) {
            for (int i = 0; i < millis; i += 50) {
                blocks.step(50);
                blocks.changeBlocks(changer, ROOM);
            }
        }

        /** Unloads and loads every block, as a server restart does. */
        SavedData restart() {
            Map<BlockPos, SavedData> saved = new LinkedHashMap<>();
            placed.keySet().forEach(pos -> saved.put(pos, blocks.unload(pos)));
            placed.forEach((pos, block) ->
                    blocks.load(pos, block.kind(), block.type(), saved.get(pos), Face.EAST, block.host()));
            return saved.get(subject);
        }

        private PlacedBlocksTest.Host host() {
            return placed.get(subject).host();
        }

        /** Items, fuel and contents, wherever they are now. Saves and reloads to read them. */
        Map<String, Object> holdings() {
            SavedData data = restart();
            Map<String, Object> held = new LinkedHashMap<>();
            placed.forEach((pos, block) -> held.put(
                    "slots " + pos.x(), List.of(block.host().inputs, block.host().outputs, block.host().fuel)));
            held.put("world", Map.copyOf(changer.world));
            if (holder.kind == BlockKind.CONVERTER) {
                ConverterSave save =
                        ConverterSave.FORMAT.read(data).value().value().data();
                held.put("liquid", save.liquid());
                held.put("gas", save.gas());
            }
            if (holder == Holder.tank) {
                held.put("tank", TankData.FORMAT.read(data).value().value().data());
            }
            return held;
        }

        void assertNothingLostOrDoubled(SavedData before, PlacedBlocks.Removed<String> removed) {
            PlacedBlocksTest.Host host = host();
            switch (holder) {
                case electric_furnace, electric_tannery, crusher, alloy_smelter -> {
                    var held = new ArrayList<>(holder.job());
                    held.addAll(List.of(SPEED, ENERGY));
                    assertThat(removed.drops()).as("a job was running").containsExactlyInAnyOrderElementsOf(held);
                    // Three jobs went in and one is running; a finished job leaves its results.
                    assertThat(host.inputs.size() + host.outputs.size())
                            .isEqualTo(2 * holder.job().size());
                }
                case block_breaker -> {
                    assertThat(host.outputs.size() + changer.world.size()).isEqualTo(1);
                    assertThat(removed.drops()).isEmpty();
                }
                case block_placer -> {
                    assertThat(host.inputs.size() + changer.world.size()).isEqualTo(2);
                    assertThat(removed.drops()).isEmpty();
                }
                case generator, reinforced_generator, firebox, high_heat_firebox, engine -> {
                    // Fuel already lit is gone with the block; the slots are dropped by Hytale.
                    assertThat(host.fuel).isLessThan(3);
                    assertThat(removed.drops()).isEmpty();
                }
                case boiler -> {
                    ConverterSave was =
                            ConverterSave.FORMAT.read(before).value().value().data();
                    ConverterSave kept = kept(removed);
                    assertThat(was.gas().amount()).as("it was boiling").isPositive();
                    assertThat(kept.liquid()).isEqualTo(was.liquid());
                    assertThat(kept.gas()).isEqualTo(was.gas());
                    assertThat(kept.liquid().amount() + kept.gas().amount()).isEqualTo(1_000);
                }
                case steam_engine, turbine -> {
                    ConverterSave was =
                            ConverterSave.FORMAT.read(before).value().value().data();
                    assertThat(was.gas().amount()).isBetween(1L, 99L);
                    assertThat(kept(removed).gas()).isEqualTo(was.gas());
                }
                case tank ->
                    assertThat(TankData.FORMAT
                                    .read(removed.item().orElseThrow())
                                    .value()
                                    .value()
                                    .data())
                            .isEqualTo(new TankData(WATER, 5_000));
            }
        }

        private static ConverterSave kept(PlacedBlocks.Removed<String> removed) {
            return ConverterSave.FORMAT
                    .read(removed.item().orElseThrow())
                    .value()
                    .value()
                    .data();
        }
    }

    private record Placed(BlockKind kind, String type, PlacedBlocksTest.Host host) {}

    private static final ChangeLimit.Room ROOM = new ChangeLimit.Room() {
        @Override
        public boolean left() {
            return true;
        }

        @Override
        public boolean take() {
            return true;
        }
    };

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
