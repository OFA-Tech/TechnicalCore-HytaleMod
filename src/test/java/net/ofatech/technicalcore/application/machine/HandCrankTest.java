package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A crank at 0 with a shaft at 1. One press turns it for 2 seconds. */
class HandCrankTest {

    private static final String CRANK = "test:crank";
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(0, 2));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log, () -> 0);

    HandCrankTest() {
        lists.sources().add("test", CRANK, 0, () -> SourceType.turnedByHand(200, 30, 2_000));
        blocks.load(at(0), BlockKind.SOURCE, CRANK, null, Face.EAST, new Host());
        blocks.load(at(1), BlockKind.SHAFT, "test:shaft", null, Face.EAST, new Host());
        blocks.own(at(0), OWNER);
        run(100);
    }

    @Test
    void itStandsStillUntilSomebodyTurnsIt() {
        assertThat(speed()).isZero();

        assertThat(press(OWNER, 1).isSuccess()).isTrue();
        run(100);

        assertThat(speed()).isPositive();
    }

    @Test
    void onePressGivesForceForTwoSeconds() {
        press(OWNER, 1);

        run(1_950);
        assertThat(watts()).isEqualTo(100);
        run(50);
        assertThat(watts()).isZero();

        run(50);
        assertThat(speed()).as("the end of a press counts at once").isZero();
    }

    @Test
    void noPressIsEverLost() {
        press(OWNER, 1);
        run(5_500);

        press(OWNER, 1);
        run(100);

        assertThat(speed()).isPositive();
    }

    @Test
    void pressingFasterGivesNoMore() {
        for (int i = 0; i < 10; i++) {
            press(OWNER, 1);
        }

        assertThat(watts()).isEqualTo(100);
        run(2_000);
        assertThat(watts()).isZero();
    }

    @Test
    void pressingAgainInTimeKeepsItTurning() {
        for (int i = 0; i < 10; i++) {
            press(OWNER, 1);
            run(1_500);
            assertThat(watts()).isEqualTo(100);
            assertThat(speed()).isPositive();
        }
    }

    @Test
    void aPrivateOrDistantCrankCannotBeTurned() {
        assertThat(press(STRANGER, 1).isSuccess()).isTrue();
        run(2_000);
        blocks.setPrivate(at(0), true);

        assertThat(press(STRANGER, 1).isFailure()).isTrue();
        assertThat(press(OWNER, 8).isFailure()).isTrue();
        assertThat(watts()).isZero();
        assertThat(press(OWNER, 1).isSuccess()).isTrue();
    }

    @Test
    void nothingElseCanBeTurnedByHand() {
        var shaft = new MachineActions<>(blocks, at(1));

        assertThat(shaft.press(new Visitor(OWNER, false, 1, 7)).isFailure()).isTrue();
    }

    @Test
    void anEntryNeedsASensibleTimeAndNoRule() {
        assertThatThrownBy(() -> SourceType.turnedByHand(200, 30, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> SourceType.turnedByHand(200, 30, 2_000).rule(view -> Share.FULL))
                .isInstanceOf(DomainException.class);
        assertThat(SourceType.turnedByHand(200, 30, 2_000).capacity(5_000).pressMillis())
                .isEqualTo(2_000);
    }

    private Result<Void> press(PlayerId player, double distance) {
        return new MachineActions<>(blocks, at(0)).press(new Visitor(player, false, distance, 7));
    }

    private long watts() {
        return blocks.readout(at(0)).map(Readout::watts).orElseThrow();
    }

    private long speed() {
        return blocks.shafts().lines().speedOf(at(1));
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
