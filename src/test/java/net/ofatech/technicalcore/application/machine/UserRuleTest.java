package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.UserType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.UserRule;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A 200 W source at 0, a cable at 1 and a block of an addon at 2 that uses the power. */
class UserRuleTest {

    private static final String MANA = "test:mana";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final List<Long> got = new ArrayList<>();
    private Subscription kind;

    @Test
    void aUserGetsWhatItWantsButNoMoreThanItsPower() {
        build(50, () -> 50);

        run(10_000);

        assertThat(total()).isBetween(400L, 500L);
    }

    @Test
    void aUserThatWantsNothingTakesNothing() {
        build(50, () -> 0);

        run(3_000);

        assertThat(got).isEmpty();
    }

    @Test
    void itGetsNoMoreThanItAskedFor() {
        build(50, () -> 7);

        run(5_500);

        assertThat(got).isNotEmpty().allMatch(joules -> joules <= 7);
    }

    @Test
    void wantingMoreThanItsPowerStopsOnlyThatBlock() {
        build(50, () -> 51);

        run(3_000);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(blocks.readout(at(1)).orElseThrow().state()).isNotEqualTo(Readout.State.FAILED);
        assertThat(got).isEmpty();
    }

    @Test
    void whatItWasNotYetToldIsKeptOverAReload() {
        build(50, () -> 50);
        run(1_500);
        long told = total();

        var saved = blocks.unload(at(2));
        blocks.load(at(2), BlockKind.USER, "test:lamp", saved, Face.UP, new Host());
        kind.close();
        run(1_000);
        kind = kind();
        run(50);

        // 1.5 s at 50 W, and the first ask after the reload happens at once.
        assertThat(total()).isGreaterThan(told).isBetween(65L, 75L);
    }

    @Test
    void anEnergyIsToldOnceEvenIfTheRuleThrows() {
        build(50, new UserRule() {
            @Override
            public long wants(BlockView view) {
                return 50;
            }

            @Override
            public void got(long joules, BlockView view) {
                got.add(joules);
                throw new IllegalStateException("addon");
            }
        });

        run(3_000);
        blocks.resume(at(2));
        run(50);

        assertThat(got).hasSize(1);
    }

    @Test
    void itMayRememberWhatItGot() {
        build(50, new UserRule() {
            @Override
            public long wants(BlockView view) {
                return 50;
            }

            @Override
            public void got(long joules, BlockView view) {
                long before = view.memory()
                        .read()
                        .map(data -> ((Number) data.values().get("Sum")).longValue())
                        .orElse(0L);
                view.memory().write(new SavedData(1, Map.of("Sum", before + joules)));
                got.add(before + joules);
            }
        });
        run(2_100);

        var saved = blocks.unload(at(2));
        blocks.load(at(2), BlockKind.USER, "test:lamp", saved, Face.UP, new Host());
        long before = got.getLast();
        run(2_100);

        assertThat(got.getLast()).isGreaterThan(before);
    }

    @Test
    void aStoppedBlockTakesNoMore() {
        int[] asked = {0};
        // It asks for more than the source gives, so something is still wanted when it breaks.
        build(1_000, () -> asked[0]++ == 0 ? 1_000 : -1);

        run(3_000);

        assertThat(blocks.remove(at(2)).orElseThrow().energyLost()).isZero();
    }

    @Test
    void usersUseElectricityOrTheKindOfAnAddon() {
        UserRule none = rule(() -> 0);

        assertThatThrownBy(() -> UserType.of(PowerKind.HEAT, 10, none)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> UserType.of(PowerKind.ROTATION, 10, none)).isInstanceOf(DomainException.class);
    }

    @Test
    void wantingLessThanNothingStopsOnlyThatBlock() {
        build(50, () -> -1);

        run(3_000);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(blocks.readout(at(1)).orElseThrow().state()).isNotEqualTo(Readout.State.FAILED);
    }

    @Test
    void aUserWithoutItsKindStaysOff() {
        build(50, () -> 50);
        run(1_000);

        kind.close();
        run(50);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
    }

    @Test
    void theViewItKeepsIsClosedWhenTheCallEnds() {
        List<BlockView> views = new ArrayList<>();
        build(50, new UserRule() {
            @Override
            public long wants(BlockView view) {
                views.add(view);
                return 0;
            }

            @Override
            public void got(long joules, BlockView view) {}
        });

        run(50);

        assertThatThrownBy(() -> views.getFirst().around().daylight()).hasMessageContaining("only during the call");
    }

    @Test
    void whatItRemembersWhileSayingWhatItWantsStays() {
        build(50, new UserRule() {
            @Override
            public long wants(BlockView view) {
                long asked = view.memory()
                        .read()
                        .map(data -> ((Number) data.values().get("Asked")).longValue())
                        .orElse(0L);
                view.memory().write(new SavedData(1, Map.of("Asked", asked + 1)));
                got.add(asked);
                return 0;
            }

            @Override
            public void got(long joules, BlockView view) {}
        });

        run(2_100);

        assertThat(got.getLast()).isPositive();
    }

    @Test
    void whatItRemembersOfWhatItGotStaysThoughItsNextAnswerThrows() {
        build(50, new UserRule() {
            @Override
            public long wants(BlockView view) {
                if (!got.isEmpty()) {
                    throw new IllegalStateException("addon");
                }
                return 50;
            }

            @Override
            public void got(long joules, BlockView view) {
                view.memory().write(new SavedData(1, Map.of("Sum", joules)));
                got.add(joules);
            }
        });

        run(3_000);

        assertThat(blocks.unload(at(2)).values()).containsKey("Memory");
    }

    @Test
    void whatItTookAndWasNotToldOfIsNotLostUnseen() {
        build(50, () -> 50);
        run(1_500);
        var next = MachineFormats.BATTERY.write(new MachineBlock<>("test:lamp", Access.NOBODY, Set.of(), 0L));

        assertThat(blocks.replace(at(2), BlockKind.USER, "test:lamp", next)).isSameAs(next);
        assertThat(blocks.remove(at(2)).orElseThrow().energyLost()).isPositive();
    }

    private void build(long watts, LongSupplier wants) {
        build(watts, rule(wants));
    }

    private UserRule rule(LongSupplier wants) {
        return new UserRule() {
            @Override
            public long wants(BlockView view) {
                return wants.getAsLong();
            }

            @Override
            public void got(long joules, BlockView view) {
                got.add(joules);
            }
        };
    }

    private void build(long watts, UserRule rule) {
        kind = kind();
        lists.sources()
                .add("test", "test:well", 0, () -> SourceType.of(MANA, 200).rule(view -> Share.FULL));
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 100, 10_000));
        lists.users().add("test", "test:lamp", 0, () -> UserType.of(MANA, watts, rule));
        blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
        blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.USER, "test:lamp", null, Face.UP, new Host());
    }

    private Subscription kind() {
        return lists.powerKinds().add("test", MANA, 0, () -> PowerKind.of("Mana", "J"));
    }

    private long total() {
        return got.stream().mapToLong(Long::longValue).sum();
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
