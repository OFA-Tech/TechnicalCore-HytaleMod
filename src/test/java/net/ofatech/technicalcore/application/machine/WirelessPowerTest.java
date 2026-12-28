package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeFrequencies;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** Power that goes from a Power Sender to a Power Receiver over a ControlCore frequency (TC-057). */
class WirelessPowerTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId OTHER = PlayerId.of(new UUID(3, 4));

    private final RecordingLog log = new RecordingLog();
    private final FakeFrequencies frequencies =
            new FakeFrequencies(new Frequency("there", cc(OWNER), "There", true, Instant.EPOCH));
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks = new PlacedBlocks<>(
            "world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log, frequencies);

    WirelessPowerTest() {
        frequencies.add(new Frequency("back", cc(OWNER), "Back", true, Instant.EPOCH));
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        for (String store : List.of("test:battery", "test:sender", "test:receiver")) {
            long joules = store.equals("test:battery") ? 1_000_000 : 2_000;
            lists.stores().add("test", store, 0, () -> StoreType.of(PowerKind.ELECTRICITY, joules, 2_000));
        }
    }

    @Test
    void powerArrivesMinusTheLoss() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(10, OWNER, "there");
        cable(11);
        battery(12, 0);

        run(200);

        assertThat(energy(0)).isZero();
        assertThat(energy(12)).isBetween(85_000L, 90_000L);
        assertThat(total(0, 1, 2, 10, 11, 12)).isBetween(88_000L, 91_000L);
    }

    @Test
    void aSenderWithNoPowerSaysSo() {
        sender(2, OWNER, "there");
        receiver(10, OWNER, "there");
        run(3);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.NO_POWER);

        battery(0, 100_000);
        cable(1);
        run(3);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.READY);
    }

    @Test
    void anotherOwnersReceiverGetsNothingFromAPublicFrequency() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(10, OTHER, "there");
        cable(11);
        battery(12, 0);

        run(60);

        assertThat(energy(12)).isZero();
        assertThat(energy(2)).isZero();
        assertThat(reason(10)).isEqualTo("technicalcore.wireless.noPartner");
    }

    @Test
    void aPrivateFrequencyOfAnotherPlayerIsRefused() {
        frequencies.add(new Frequency("mine", cc(OWNER), "Mine", false, Instant.EPOCH));
        load(2, BlockKind.SENDER, "test:sender", null);
        blocks.own(at(2), OTHER);

        assertThat(blocks.setSignalFrequency(at(2), "mine", null)).isFalse();
        assertThat(reason(2)).isEqualTo("technicalcore.wireless.noFrequency");
    }

    @Test
    void aFrequencyThatIsGoneStopsThePowerAndIsKept() {
        battery(0, 100_000);
        cable(1);
        load(2, BlockKind.SENDER, "test:sender", tuned("test:sender", "gone"));
        load(10, BlockKind.RECEIVER, "test:receiver", tuned("test:receiver", "gone"));
        cable(11);
        battery(12, 0);

        run(10);

        assertThat(energy(12)).isZero();
        assertThat(reason(2)).isEqualTo("technicalcore.wireless.notYours");
        assertThat(blocks.unload(at(2)).values()).containsEntry("Frequency", "gone");
    }

    @Test
    void aReceiverOnTheSendersOwnCableStaysOff() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        load(3, BlockKind.LINE, "test:cable", null);
        receiver(4, OWNER, "there");

        run(10);

        assertThat(reason(4)).isEqualTo("technicalcore.wireless.sameCable");
        assertThat(energy(4)).isZero();
        assertThat(total(0, 1, 4)).isGreaterThanOrEqualTo(99_000);
    }

    @Test
    void twoReceiversSplitEvenly() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        for (int x : new int[] {10, 20}) {
            receiver(x, OWNER, "there");
            cable(x + 1);
            battery(x + 2, 0);
        }

        run(200);

        assertThat(energy(12)).isCloseTo(energy(22), org.assertj.core.api.Assertions.within(100L));
        assertThat(energy(12)).isBetween(40_000L, 45_000L);
    }

    @Test
    void aBufferIsNotSaved() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(10, OWNER, "there");
        run(5);
        assertThat(energy(10)).isPositive();

        SavedData saved = blocks.unload(at(10));
        load(10, BlockKind.RECEIVER, "test:receiver", saved);

        assertThat(energy(10)).isZero();
    }

    @Test
    void aFullReceiverLeavesTheSendersLineAlone() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(10, OWNER, "there");
        run(10);
        long left = total(0, 1);

        run(60);

        assertThat(total(0, 1)).isEqualTo(left);
        // Nothing waits in the sender either.
        assertThat(energy(2)).isLessThan(10);
    }

    @Test
    void aReceiverGivesNoMoreThanItsWattsInAStep() {
        battery(0, 100_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(10, OWNER, "there");
        run(20);
        assertThat(energy(10)).isGreaterThan(1_000);

        cable(11);
        battery(12, 0);
        blocks.step(100);

        assertThat(total(11, 12)).isBetween(1L, 200L);
    }

    @Test
    void aLoopOverTwoLinesOnlyLosesEnergy() {
        battery(0, 50_000);
        cable(1);
        sender(2, OWNER, "there");
        receiver(0, 1, OWNER, "back");
        battery(10, 50_000);
        cable(11);
        sender(12, OWNER, "back");
        receiver(10, 1, OWNER, "there");
        // The receivers stand beside the cables, not on them.
        load(new BlockPos(1, 1, 0), BlockKind.LINE, "test:cable", null);
        load(new BlockPos(11, 1, 0), BlockKind.LINE, "test:cable", null);
        Random random = new Random(1);
        long before = everything();
        long first = before;

        for (int second = 0; second < 300; second++) {
            run(1);
            if (random.nextInt(20) == 0) {
                SavedData saved = blocks.unload(at(2));
                load(2, BlockKind.SENDER, "test:sender", saved);
            }
            assertThat(everything()).isLessThanOrEqualTo(before);
            before = everything();
        }
        assertThat(before).isLessThan(first / 2);
    }

    @Test
    void aPickedUpBlockKeepsItsFrequency() {
        sender(2, OWNER, "there");

        SavedData item = blocks.remove(at(2)).orElseThrow().item().orElseThrow();
        load(5, BlockKind.SENDER, "test:sender", item);

        assertThat(blocks.sendingFrequency(at(5))).isEqualTo("there");
    }

    private long everything() {
        long sum = 0;
        for (BlockPos pos :
                List.of(at(0), at(1), at(2), at(10), at(11), at(12), new BlockPos(0, 1, 0), new BlockPos(10, 1, 0))) {
            sum += blocks.readout(pos).orElseThrow().energy();
        }
        return sum;
    }

    private void battery(int x, long joules) {
        load(
                x,
                BlockKind.STORE,
                "test:battery",
                MachineFormats.BATTERY.write(
                        new MachineBlock<>("test:battery", new Access(OWNER, false), Set.of(), joules)));
    }

    private void cable(int x) {
        load(x, BlockKind.LINE, "test:cable", null);
    }

    private void sender(int x, PlayerId owner, String frequency) {
        tune(at(x), BlockKind.SENDER, "test:sender", owner, frequency);
    }

    private void receiver(int x, PlayerId owner, String frequency) {
        tune(at(x), BlockKind.RECEIVER, "test:receiver", owner, frequency);
    }

    private void receiver(int x, int y, PlayerId owner, String frequency) {
        tune(new BlockPos(x, y, 0), BlockKind.RECEIVER, "test:receiver", owner, frequency);
    }

    private void tune(BlockPos pos, BlockKind kind, String type, PlayerId owner, String frequency) {
        load(pos, kind, type, null);
        blocks.own(pos, owner);
        assertThat(blocks.setSignalFrequency(pos, frequency, null)).isTrue();
    }

    private static SavedData tuned(String type, String frequency) {
        return MachineFormats.SIGNAL.write(new MachineBlock<>(type, new Access(OWNER, false), Set.of(), frequency));
    }

    private void load(int x, BlockKind kind, String type, SavedData saved) {
        load(at(x), kind, type, saved);
    }

    private void load(BlockPos pos, BlockKind kind, String type, SavedData saved) {
        blocks.load(pos, kind, type, saved, Face.NORTH, new PlacedBlocksTest.Host());
    }

    private void run(int seconds) {
        for (int step = 0; step < seconds * 10; step++) {
            blocks.step(100);
        }
    }

    private long energy(int x) {
        return blocks.readout(at(x)).orElseThrow().energy();
    }

    private long total(int... xs) {
        long sum = 0;
        for (int x : xs) {
            sum += energy(x);
        }
        return sum;
    }

    private String reason(int x) {
        return blocks.readout(at(x)).orElseThrow().reason();
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private static net.ofatech.controlcore.domain.model.PlayerId cc(PlayerId id) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(id.value());
    }
}
