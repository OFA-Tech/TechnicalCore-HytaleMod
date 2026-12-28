package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** TC-060: engine, fuse, then a crusher that needs more force than the engine gives. */
class FuseBlockTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final World world = new World();
    private final List<Boolean> looks = new java.util.ArrayList<>();
    private final Map<Integer, PlacedBlocksTest.Host> hosts = new java.util.HashMap<>();
    private PlacedBlocks<String> blocks = fresh();

    FuseBlockTest() {
        lists.sources()
                .add("test", "test:engine", 0, () -> SourceType.turning(500, 60).capacity(1_000));
        lists.machines()
                .add(
                        "test",
                        "test:crusher",
                        0,
                        () -> MachineType.of(
                                        "TechnicalCore_Crusher", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1)
                                .rotation(1_000));
    }

    @Test
    void anOverloadedLineOpensTheFuseAfterTenSeconds() {
        build(null);

        run(9_000);
        assertThat(state()).isEqualTo(Readout.State.OVERLOADED);

        run(7_000);
        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
    }

    @Test
    void anOpenFuseStaysOpenAfterSaveAndLoad() {
        build(null);
        run(16_000);
        SavedData saved = blocks.unload(at(1));
        assertThat(saved).isNotNull();

        blocks = fresh();
        build(saved);
        run(7_000);

        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
        assertThat(blocks.unload(at(1))).isEqualTo(saved);
    }

    @Test
    void aClosedFuseKeepsItsOwner() {
        build(null);
        blocks.own(at(1), OWNER);
        SavedData closed = blocks.unload(at(1));
        assertThat(closed).isNotNull();

        blocks = fresh();
        build(closed);
        run(16_000);

        assertThat(blocks.unload(at(1)).values().get("Owner"))
                .isEqualTo(closed.values().get("Owner"));
    }

    @Test
    void nothingOpensWhileAnEndOfTheLineIsNotLoaded() {
        build(null);
        world.unloaded = at(-1);

        run(25_000);

        assertThat(state()).isEqualTo(Readout.State.OVERLOADED);
    }

    @Test
    void anUnreadableFuseKeepsItsDataAndJoinsNothing() {
        SavedData newer = new SavedData(99, Map.of("Owner", "someone"));

        build(newer);
        run(100);

        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
        assertThat(blocks.unload(at(1))).isEqualTo(newer);
    }

    @Test
    void anOpenFuseIsPickedUpAsAPlainItem() {
        build(null);
        blocks.own(at(1), OWNER);
        run(16_000);

        assertThat(blocks.remove(at(1)).orElseThrow().item()).isEmpty();
    }

    @Test
    void anOpenFuseSaysTheLoadAndTheForce() {
        build(null);
        run(16_000);

        var fuse = blocks.readout(at(1)).orElseThrow();

        assertThat(fuse.state()).isEqualTo(Readout.State.FUSE_OPEN);
        assertThat(fuse.turning().load()).isEqualTo(1_000);
        assertThat(fuse.turning().force()).isEqualTo(500);
    }

    @Test
    void aResetClosesTheFuseAndItOpensAgainWhileStillOverloaded() {
        build(null);
        run(16_000);

        assertThat(reset(OWNER).isSuccess()).isTrue();
        run(3_000);
        assertThat(state()).isEqualTo(Readout.State.OVERLOADED);

        run(13_000);
        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
    }

    @Test
    void aStrangerCannotResetAPrivateFuse() {
        build(null);
        blocks.own(at(1), OWNER);
        blocks.setPrivate(at(1), true);
        run(16_000);

        assertThat(reset(PlayerId.of(new UUID(3, 4))).isFailure()).isTrue();
        assertThat(state()).isEqualTo(Readout.State.NO_POWER);
        assertThat(reset(OWNER).isSuccess()).isTrue();
    }

    @Test
    void aClosedFuseHasNothingToReset() {
        build(null);

        assertThat(reset(OWNER).isFailure()).isTrue();
    }

    @Test
    void aResetIsSavedAtOnce() {
        build(null);
        blocks.own(at(1), OWNER);
        run(16_000);
        // The next regular save writes the open fuse.
        run(5_000);
        var host = hosts.get(1);
        assertThat(host.saved.values()).containsEntry("Kept", "WEST");

        reset(OWNER);

        assertThat(host.saved.values()).containsEntry("Kept", "NONE");
    }

    @Test
    void theLookShowsWhetherTheFuseIsOpen() {
        build(null);
        run(16_000);
        assertThat(looks).last().isEqualTo(true);

        reset(OWNER);

        assertThat(looks).last().isEqualTo(false);
    }

    private net.ofatech.technicalcore.domain.result.Result<Void> reset(PlayerId player) {
        return new MachineActions<>(blocks, at(1)).resetFuse(new MachineActions.Visitor(player, false, 1, 7));
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private void build(SavedData fuse) {
        load(0, BlockKind.SOURCE, "test:engine", null, Face.EAST).fuel = 1;
        load(1, BlockKind.FUSE, "test:fuse", fuse, Face.EAST);
        load(2, BlockKind.MACHINE, "test:crusher", null, Face.WEST).inputs.add("ore");
    }

    private PlacedBlocksTest.Host load(int x, BlockKind kind, String type, SavedData saved, Face facing) {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host() {
            @Override
            public Ground ground() {
                return world;
            }

            @Override
            public void look(boolean on) {
                if (x == 1) {
                    looks.add(on);
                }
            }
        };
        hosts.put(x, host);
        blocks.load(at(x), kind, type, saved, facing, host);
        return host;
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private Readout.State state() {
        return blocks.readout(at(2)).orElseThrow().state();
    }

    private static final class World implements Ground {
        private BlockPos unloaded;

        @Override
        public Site.Cell cell(BlockPos at) {
            return at.equals(unloaded) ? null : new Site.Cell("", at, Set.of(at));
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
        public net.ofatech.technicalcore.domain.signal.Signal signal(BlockPos at) {
            return net.ofatech.technicalcore.domain.signal.Signal.UNKNOWN;
        }
    }
}
