package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.DiggerType;
import net.ofatech.technicalcore.domain.machine.DiggerType.Action;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.BlockChanger.Spot;
import net.ofatech.technicalcore.domain.rule.DiggerRule;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.FakeBlockChanger;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A 1,000 W source at 0, a cable at 1 and a digger at 2 that looks east, at 3. */
class DiggerTest {

    private static final BlockPos AHEAD = at(3);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final FakeBlockChanger world = new FakeBlockChanger();
    private final Host host = new Host();

    @Test
    void theBreakerTakesTheBlockAheadAndKeepsItsDrops() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");

        run(5_000);

        assertThat(world.world).isEmpty();
        assertThat(host.outputs).containsExactly("rock");
        assertThat(world.asked).containsExactly("break " + AHEAD);
    }

    @Test
    void thePlacerPutsOneItemDown() {
        build(Action.PLACE);
        host.inputs.add("rock");
        host.inputs.add("rock");

        run(5_000);

        assertThat(world.world).containsEntry(AHEAD, "rock");
        assertThat(host.inputs).containsExactly("rock");
    }

    @Test
    void itWorksAtMostOnceASecondAndOnlyWithPower() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");

        run(400);

        assertThat(world.asked).isEmpty();
    }

    @Test
    void anotherClaimIsNeverTouched() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.others.add(AHEAD);

        run(5_000);

        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.not_your_claim");
    }

    @Test
    void withoutAKnownOwnerNothingChanges() {
        build(Action.BREAK, null, false);
        world.world.put(AHEAD, "rock");

        run(5_000);

        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.no_owner");
    }

    @Test
    void keptAndSupportingBlocksAreLeftAlone() {
        build(Action.BREAK);
        world.world.put(AHEAD, "chest");
        world.spots.put(AHEAD, Spot.KEPT);
        run(5_000);
        assertThat(reason()).isEqualTo("technicalcore.reason.kept_block");

        world.spots.put(AHEAD, Spot.SUPPORTS);
        run(2_000);
        assertThat(reason()).isEqualTo("technicalcore.reason.supports_block");
        assertThat(world.asked).isEmpty();
    }

    @Test
    void aBreakNeedsThreeFreeOutputSlots() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        host.room = 2;

        run(5_000);

        assertThat(world.world).containsKey(AHEAD);
        assertThat(reason()).isEqualTo("technicalcore.reason.no_room");
    }

    @Test
    void aRefusedPlaceGivesTheItemBackAndWaitsLonger() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.refusing = true;

        run(20_000);

        assertThat(host.inputs).containsExactly("rock");
        // Asked at once, then after 2, 4 and 8 seconds.
        assertThat(world.asked).hasSizeBetween(4, 5);
        assertThat(log.lines).filteredOn(line -> line.contains("refused")).hasSize(1);
    }

    @Test
    void anUnclearPlaceLosesTheItemRatherThanDoublingIt() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.throwing = true;

        run(1_500);

        assertThat(host.inputs).isEmpty();
        assertThat(world.world).isEmpty();
    }

    @Test
    void anUnclearBreakGivesNoItems() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.throwing = true;

        run(1_500);

        assertThat(host.outputs).isEmpty();
    }

    @Test
    void anItemWithoutABlockStaysWhereItIs() {
        build(Action.PLACE);
        host.inputs.add("letter");

        run(3_000);

        assertThat(host.inputs).containsExactly("letter");
        assertThat(reason()).isEqualTo("technicalcore.reason.nothing_to_place");
    }

    @Test
    void theServersLimitHoldsAChangeBack() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");

        for (int i = 0; i < 40; i++) {
            blocks.step(50);
            blocks.changeBlocks(world, () -> false);
        }

        assertThat(world.asked).isEmpty();
    }

    @Test
    void aRulePicksAPlaceButNeverInTheNextChunk() {
        build(Action.BREAK, view -> DiggerRule.Dig.at(0, 0, 4), true);
        world.world.put(new BlockPos(2, 0, 4), "rock");
        run(5_000);
        assertThat(world.world).isEmpty();

        build(Action.BREAK, view -> DiggerRule.Dig.at(-3, 0, 0), true);
        world.world.put(new BlockPos(-1, 0, 0), "rock");
        run(5_000);
        assertThat(world.world).containsKey(new BlockPos(-1, 0, 0));
        assertThat(reason()).isEqualTo("technicalcore.reason.other_chunk");
    }

    @Test
    void aRuleThatReachesTooFarStopsOnlyItsBlock() {
        build(Action.BREAK, view -> DiggerRule.Dig.at(6, 0, 0), true);

        run(5_000);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(world.asked).isEmpty();
    }

    @Test
    void whatItHoldsIsKeptOverAReload() {
        build(Action.BREAK);
        run(3_000);
        long held = blocks.readout(at(2)).orElseThrow().energy();

        var saved = blocks.unload(at(2));
        blocks.load(at(2), BlockKind.DIGGER, "test:digger", saved, Face.EAST, host);

        assertThat(held).isPositive();
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(held);
    }

    private void build(Action action) {
        build(action, null, true);
    }

    private void build(Action action, DiggerRule rule, boolean owned) {
        if (lists.sources().find("test:source").isEmpty()) {
            lists.sources()
                    .add(
                            "test",
                            "test:source",
                            0,
                            () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).rule(view -> Share.FULL));
            lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
            blocks.load(at(0), BlockKind.SOURCE, "test:source", null, Face.UP, new Host());
            blocks.load(at(1), BlockKind.LINE, "test:cable", null, Face.UP, new Host());
        } else {
            blocks.remove(at(2));
        }
        DiggerType type = DiggerType.of(action, PowerKind.ELECTRICITY, 1_000, 500);
        DiggerType entry = rule == null ? type : type.rule(rule);
        lists.diggers().add("test", "test:digger", lists.diggers().all().size(), () -> entry);
        blocks.load(at(2), BlockKind.DIGGER, "test:digger", null, Face.EAST, host);
        if (owned) {
            blocks.own(at(2), PlayerId.of(UUID.randomUUID()));
        }
    }

    private String reason() {
        return blocks.readout(at(2)).orElseThrow().reason();
    }

    private void run(int millis) {
        for (int i = 0; i < millis / 50; i++) {
            blocks.step(50);
            blocks.changeBlocks(world, () -> true);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
