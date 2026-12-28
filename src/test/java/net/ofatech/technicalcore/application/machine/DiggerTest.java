package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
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
    void aBreakerOrPlacerWithNoPowerSaysSo() {
        for (Action action : Action.values()) {
            build(action);
            blocks.remove(at(1));
            run(200);
            assertThat(state()).as(action.name()).isEqualTo(Readout.State.NO_POWER);

            blocks.load(at(1), BlockKind.LINE, "test:cable", null, Face.UP, new Host());
            run(3_000);
            assertThat(state()).as(action.name()).isEqualTo(Readout.State.READY);
        }
    }

    private Readout.State state() {
        return blocks.readout(at(2)).orElseThrow().state();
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
    void aPlaceThatThrowsBeforeTheChangeGivesTheItemBack() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.throwing = true;

        run(1_500);

        assertThat(host.inputs).containsExactly("rock");
        assertThat(world.world).isEmpty();
    }

    @Test
    void aPlaceThatThrowsAfterTheChangeCountsAsPlaced() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.throwingAfter = true;

        // Just after its first try, before it has filled up again.
        run(1_050);

        assertThat(world.world).containsEntry(AHEAD, "rock");
        assertThat(host.inputs).isEmpty();
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isLessThan(500);
    }

    @Test
    void aPlaceNobodyCanCheckLosesTheItemRatherThanDoublingIt() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.throwing = true;
        world.blindAfterPlace = true;

        run(1_500);

        assertThat(host.inputs).isEmpty();
        assertThat(log.lines).anyMatch(line -> line.contains("could not tell"));
    }

    @Test
    void aPlaceWhoseChunkCannotBeReadAfterwardsLosesTheItem() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.throwing = true;
        world.spotAfterPlace = Spot.NOT_LOADED;

        run(1_500);

        assertThat(host.inputs).isEmpty();
        assertThat(log.lines).anyMatch(line -> line.contains("could not tell"));
    }

    @Test
    void aLargeBlockWithOnePlaceFilledCountsAsPlaced() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.large.put(AHEAD, Set.of(AHEAD, at(4)));
        world.throwingAfter = true;

        run(1_050);

        assertThat(host.inputs).isEmpty();
        assertThat(log.lines).anyMatch(line -> line.contains("and then failed"));
    }

    @Test
    void aFailedLookCostsNothingAndIsLoggedOnce() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.lookBroken = true;

        // Read just after the first try, before the source has filled it up again.
        run(1_050);
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(500);
        run(18_950);

        assertThat(world.asked).isEmpty();
        assertThat(log.lines)
                .filteredOn(line -> line.contains("could not check"))
                .hasSize(1);
    }

    @Test
    void aBlockedMachineAsksAboutItsPlaceOnceASecond() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.others.add(AHEAD);

        run(10_000);

        assertThat(world.claimAsks).isBetween(8, 10);
    }

    @Test
    void aClaimCheckThatThrowsTouchesNothingAndCostsNothing() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.claimsBroken = true;

        // Read just after the first try, before the source has filled it up again.
        run(1_050);
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(500);
        run(18_950);

        assertThat(world.world).containsKey(AHEAD);
        assertThat(world.asked).isEmpty();
        // Asked at once, then after 2, 4 and 8 seconds.
        assertThat(world.claimAsks).isBetween(4, 5);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("could not check"))
                .hasSize(1);

        world.claimsBroken = false;
        run(40_000);

        assertThat(world.world).isEmpty();
    }

    @Test
    void aBreakThatCannotBePreparedCostsNothing() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.prepareBroken = true;

        // Read just after the first try, before the source has filled it up again.
        run(1_050);
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(500);
        run(3_950);

        assertThat(world.world).containsKey(AHEAD);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("could not check"))
                .hasSize(1);
    }

    @Test
    void aBusyTickIsTriedAgainInTheNextOne() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.busy = true;
        run(10_000);
        int asks = world.asked.size();

        world.busy = false;
        run(50);

        assertThat(asks).isGreaterThan(100);
        assertThat(world.world).containsKey(AHEAD);
        assertThat(log.lines).noneMatch(line -> line.contains("refused"));
    }

    @Test
    void aBusyBreakIsTriedAgainInTheNextTick() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.busy = true;
        run(10_000);

        world.busy = false;
        run(50);

        assertThat(world.world).isEmpty();
    }

    @Test
    void theBreakerWaitsWhileTheClaimsFileCannotBeRead() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        waitsForTheClaimsFile();
        assertThat(world.world).isEmpty();
    }

    @Test
    void thePlacerWaitsWhileTheClaimsFileCannotBeRead() {
        build(Action.PLACE);
        host.inputs.add("rock");
        waitsForTheClaimsFile();
        assertThat(world.world).containsKey(AHEAD);
    }

    /** ControlCore then answers yes to who may build, which a machine must not take as permission. */
    private void waitsForTheClaimsFile() {
        world.claimsUnreadable = true;
        Map<BlockPos, String> before = Map.copyOf(world.world);
        List<String> held = List.copyOf(host.inputs);

        run(20_000);

        assertThat(world.world).isEqualTo(before);
        assertThat(host.inputs).isEqualTo(held);
        assertThat(world.asked).isEmpty();
        assertThat(world.claimAsks).isZero();
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isEqualTo(500);
        assertThat(reason()).isEqualTo("technicalcore.reason.claims_unreadable");

        world.claimsUnreadable = false;
        run(5_000);
    }

    @Test
    void thePlacerStaysOutOfAnotherClaim() {
        build(Action.PLACE);
        host.inputs.add("rock");
        world.others.add(AHEAD);

        run(5_000);

        assertThat(world.asked).isEmpty();
        assertThat(host.inputs).containsExactly("rock");
        assertThat(reason()).isEqualTo("technicalcore.reason.not_your_claim");
    }

    @Test
    void aLargeBlockAcrossAClaimEdgeIsLeftAlone() {
        BlockPos beyond = new BlockPos(3, 0, 1);
        world.large.put(AHEAD, Set.of(AHEAD, beyond));
        world.others.add(beyond);

        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        run(5_000);
        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.not_your_claim");

        world.world.clear();
        build(Action.PLACE);
        host.inputs.add("rock");
        run(5_000);
        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.not_your_claim");
    }

    @Test
    void aLargeBlockAcrossAChunkEdgeIsLeftAlone() {
        world.large.put(AHEAD, Set.of(AHEAD, new BlockPos(32, 0, 0)));

        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        run(5_000);
        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.other_chunk");

        world.world.clear();
        build(Action.PLACE);
        host.inputs.add("rock");
        run(5_000);
        assertThat(world.asked).isEmpty();
        assertThat(reason()).isEqualTo("technicalcore.reason.other_chunk");
    }

    @Test
    void theBlockPastThePositiveChunkEdgeIsLeftAlone() {
        build(Action.BREAK, view -> DiggerRule.Dig.at(4, 0, 0), true);
        BlockPos last = new BlockPos(6, 0, 0);
        world.world.put(last, "rock");
        run(5_000);
        assertThat(world.world).isEmpty();

        // From 2, 29 further is 31 and 30 further is the next chunk, so the machine is moved near the edge.
        blocks.remove(at(2));
        Host edge = new Host();
        lists.diggers()
                .add("test", "test:edge", 9, () -> DiggerType.of(Action.BREAK, PowerKind.ELECTRICITY, 1_000, 500));
        for (int x = 2; x < 31; x++) {
            blocks.load(at(x), BlockKind.LINE, "test:cable", null, Face.UP, new Host());
        }
        blocks.load(at(31), BlockKind.DIGGER, "test:edge", null, Face.EAST, edge);
        blocks.own(at(31), PlayerId.of(UUID.randomUUID()));
        world.world.put(at(32), "rock");
        world.asked.clear();

        run(5_000);

        assertThat(world.asked).isEmpty();
        assertThat(blocks.readout(at(31)).orElseThrow().reason()).isEqualTo("technicalcore.reason.other_chunk");
    }

    @Test
    void aRuleMayReachExactlyFiveBlocks() {
        build(Action.BREAK, view -> DiggerRule.Dig.at(0, 0, 5), true);
        world.world.put(new BlockPos(2, 0, 5), "rock");

        run(5_000);

        assertThat(world.world).isEmpty();
    }

    @Test
    void dropsThatDoNotFitStopTheBreakEvenWithFreeSlots() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");
        world.drops = List.of("rock", "rock", "rock", "rock");
        host.room = 3;

        run(5_000);

        assertThat(world.world).containsKey(AHEAD);
        assertThat(reason()).isEqualTo("technicalcore.reason.no_room");
    }

    @Test
    void withTheLimitReachedNothingIsEvenRead() {
        build(Action.BREAK);
        world.world.put(AHEAD, "rock");

        for (int i = 0; i < 100; i++) {
            blocks.step(50);
            blocks.changeBlocks(world, room(() -> false));
        }

        assertThat(world.claimAsks).isZero();
    }

    @Test
    void everyMachineGetsATurnAtTheLimit() {
        build(Action.BREAK);
        blocks.remove(at(2));
        List<BlockPos> targets = new ArrayList<>();
        lists.diggers().add("test", "test:side", 9, () -> DiggerType.of(Action.BREAK, PowerKind.ELECTRICITY, 100, 50));
        for (int x = 2; x < 5; x++) {
            blocks.load(at(x), BlockKind.LINE, "test:cable", null, Face.UP, new Host());
            BlockPos machine = new BlockPos(x, 0, 1);
            blocks.load(machine, BlockKind.DIGGER, "test:side", null, Face.SOUTH, new Host());
            blocks.own(machine, PlayerId.of(UUID.randomUUID()));
            targets.add(new BlockPos(x, 0, 2));
        }

        // One change a second, which is as often as one machine alone could use it.
        for (int second = 0; second < 12; second++) {
            targets.forEach(target -> world.world.put(target, "rock"));
            int[] left = {1};
            for (int i = 0; i < 20; i++) {
                blocks.step(50);
                blocks.changeBlocks(world, room(() -> left[0] > 0 && left[0]-- > 0, () -> left[0] > 0));
            }
        }

        assertThat(world.asked)
                .contains("break " + targets.get(0), "break " + targets.get(1), "break " + targets.get(2));
    }

    @Test
    void onlyAReadyMachineAsksForTheWorldTask() {
        assertThat(blocks.waitingToChange()).isFalse();
        build(Action.BREAK);
        assertThat(blocks.waitingToChange()).isFalse();

        for (int i = 0; i < 40; i++) {
            blocks.step(50);
        }
        assertThat(blocks.waitingToChange()).isTrue();

        blocks.remove(at(2));
        assertThat(blocks.waitingToChange()).isFalse();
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
            blocks.changeBlocks(world, room(() -> false));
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
            blocks.changeBlocks(world, room(() -> true));
        }
    }

    private static ChangeLimit.Room room(BooleanSupplier both) {
        return room(both, both);
    }

    private static ChangeLimit.Room room(BooleanSupplier take, BooleanSupplier left) {
        return new ChangeLimit.Room() {
            @Override
            public boolean left() {
                return left.getAsBoolean();
            }

            @Override
            public boolean take() {
                return take.getAsBoolean();
            }
        };
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
