package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A converter at 2 that takes electricity from a full battery at 0, through a cable. Its buffer is too big to fill up here. */
class ConverterRuleTest {

    private static final String CONVERTER = "test:slow";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);

    private Share share = Share.FULL;
    private int asked;

    @Test
    void theRuleSlowsItDown() {
        converter(500);
        share = Share.of(100);

        run(10_000);

        // A tenth of 2,000 W for 10 seconds, and half of that is kept.
        assertThat(readout().energy()).isBetween(980L, 1_000L);
        assertThat(asked).as("once a second").isEqualTo(10);
    }

    @Test
    void aFullShareIsTheSameAsNoRule() {
        converter(500);

        run(1_000);

        assertThat(readout().energy()).isGreaterThan(1_000);
    }

    @Test
    void aConverterThatMayNotWorkTakesNothingAndSaysWhy() {
        converter(900);
        share = Share.none("test.closed");

        run(2_000);

        assertThat(readout().energy()).isZero();
        assertThat(readout().state()).isEqualTo(Readout.State.NOT_NOW);
        assertThat(readout().reason()).isEqualTo("test.closed");
    }

    @Test
    void codeThatBreaksTakesNothingMore() {
        converter(900);
        run(1_000);
        long before = readout().energy();
        assertThat(before).isPositive();

        share = null;
        run(3_000);

        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(readout().energy()).isEqualTo(before);
    }

    @Test
    void noEntryMayKeepMoreThanItGets() {
        ConverterType type = ConverterType.of(1_000, 1_000, 120);

        assertThatThrownBy(() -> type.kept(1_001)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> type.kept(0)).isInstanceOf(DomainException.class);
        assertThat(type.kept()).isEqualTo(900);
    }

    @Test
    void theOrderOfTheBuilderCallsDoesNotMatter() {
        ConverterType converter =
                ConverterType.of(1_000, 1_000, 120).rule(view -> share).kept(500);
        SourceType source =
                SourceType.of(PowerKind.ELECTRICITY, 200).rule(view -> share).capacity(5_000);

        assertThat(converter.rule()).isPresent();
        assertThat(converter.kept()).isEqualTo(500);
        assertThat(source.rule()).isPresent();
        assertThat(source.capacity()).isEqualTo(5_000);
    }

    private void converter(int kept) {
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 10_000));
        lists.converters()
                .add(
                        "test",
                        CONVERTER,
                        0,
                        () -> ConverterType.of(100_000, 1_000, 120).kept(kept).rule(view -> {
                            asked++;
                            return share;
                        }));
        SavedData full = new SavedData(1, Map.of("Type", "test:battery", "Private", false, "Energy", 1_000_000L));
        blocks.load(at(0), BlockKind.STORE, "test:battery", full, Face.UP, new Host());
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        blocks.load(at(1), BlockKind.LINE, "test:cable", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.CONVERTER, CONVERTER, null, Face.EAST, new Host());
        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);
    }

    private Readout readout() {
        return blocks.readout(at(2)).orElseThrow();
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
