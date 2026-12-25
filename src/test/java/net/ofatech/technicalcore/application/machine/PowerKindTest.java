package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.LineFlow;
import net.ofatech.technicalcore.domain.energy.LineRule;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A source at 0, a cable at 1 and a store at 2 of a kind that an addon added. */
class PowerKindTest {

    private static final String MANA = "test:mana";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);

    @Test
    void anAddonKindFlowsThroughItsOwnLines() {
        kind(LineRule.likeElectricity());
        build();

        run(1_000);

        assertThat(energy(2)).isPositive();
    }

    @Test
    void itsLinesDoNotCarryElectricity() {
        kind(LineRule.likeElectricity());
        build();
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 100_000, 10_000));
        blocks.load(new BlockPos(1, 1, 0), BlockKind.STORE, "test:battery", null, Face.UP, new Host());

        run(1_000);

        assertThat(blocks.readout(new BlockPos(1, 1, 0)).orElseThrow().energy()).isZero();
    }

    @Test
    void withoutItsKindNothingMovesAndNothingIsLost() {
        Subscription mana = kind(LineRule.likeElectricity());
        build();
        run(1_000);
        long stored = energy(2);
        long inCable = energy(1);

        mana.close();
        run(1_000);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);

        kind(LineRule.likeElectricity());
        blocks.step(1);
        assertThat(energy(2)).isBetween(stored, stored + 1);
        assertThat(energy(1)).isBetween(inCable - 1, inCable + 1);
    }

    @Test
    void aRuleThatMakesEnergyMovesNothingAndPausesTheLine() {
        kind((load, stored, capacity, limit) -> {
            LineFlow honest = LineRule.likeElectricity().share(load, stored, capacity, limit);
            return new LineFlow(
                    honest.stored() + 1,
                    honest.delivered(),
                    honest.taken(),
                    honest.batteryChanges(),
                    honest.lost(),
                    false);
        });
        build();

        run(1_000);

        assertThat(energy(2)).isZero();
        assertThat(blocks.readout(at(1)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aRuleThatThrowsAnErrorPausesOnlyItsLine() {
        kind((load, stored, capacity, limit) -> {
            throw new AssertionError("addon");
        });
        build();

        run(1_000);

        assertThat(blocks.readout(at(1)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
    }

    private Subscription kind(LineRule rule) {
        return lists.powerKinds()
                .add("test", MANA, 0, () -> PowerKind.of("Mana", "J").rule(rule));
    }

    private void build() {
        lists.sources()
                .add("test", "test:well", 0, () -> SourceType.of(MANA, 200).rule(view -> Share.FULL));
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 100, 10_000));
        lists.stores().add("test", "test:gem", 0, () -> StoreType.of(MANA, 100_000, 10_000));
        blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
        blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.STORE, "test:gem", null, Face.UP, new Host());
    }

    private long energy(int x) {
        return blocks.readout(at(x)).orElseThrow().energy();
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
