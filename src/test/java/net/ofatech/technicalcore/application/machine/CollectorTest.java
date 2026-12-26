package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A collector pulls dropped items lying nearby into its own slots, with no power and claim-aware taking. */
class CollectorTest {

    private static final BlockPos COLLECTOR = new BlockPos(0, 0, 0);
    private static final BlockPos SECOND = new BlockPos(0, 0, 4);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId OTHER = PlayerId.of(new UUID(3, 4));

    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
    /** Items lying on the ground, shared by every host so two collectors compete for one list. */
    private final List<String> nearby = new ArrayList<>();

    /** Where an item lies, when not beside the first collector. */
    private final Map<String, BlockPos> lyingAt = new java.util.HashMap<>();

    private final World world = new World();

    CollectorTest() {
        lists.machines()
                .add(
                        "test",
                        "test:press",
                        0,
                        () -> net.ofatech.technicalcore.domain.machine.MachineType.of(
                                "Furnace",
                                List.of(net.ofatech.technicalcore.domain.machine.MachineType.Tier.of(
                                        1_000, 500, Map.of())),
                                0));
    }

    @Test
    void aCollectorWithoutAnOwnerTakesNothing() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        nearby.add("copper");
        blocks.step(1_000);

        assertThat(host.outputs).isEmpty();
        assertThat(nearby).containsExactly("copper");
    }

    @Test
    void aCollectorTakesItemsWithinRange() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");

        blocks.step(1_000);

        assertThat(host.outputs).containsExactly("copper");
        assertThat(nearby).isEmpty();
    }

    @Test
    void aCollectorTakesOnlyWhatFitsAndLeavesTheRest() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        // 24 slots, all output. Fill 23, then try to take a stack of 2.
        for (int i = 0; i < 23; i++) {
            host.outputs.add("copper");
        }
        nearby.add("copper");
        nearby.add("copper");

        blocks.step(1_000);

        assertThat(host.outputs).hasSize(24);
        assertThat(nearby).containsExactly("copper");
    }

    @Test
    void aFullCollectorTakesNothing() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        for (int i = 0; i < 24; i++) {
            host.outputs.add("copper");
        }
        nearby.add("copper");

        blocks.step(1_000);

        assertThat(host.outputs).hasSize(24);
        assertThat(nearby).containsExactly("copper");
    }

    @Test
    void aCollectorOnlyTakesItemsWhereItsOwnerMayBuild() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");
        nearby.add("iron");
        lyingAt.put("copper", new BlockPos(1, 0, 0));
        world.claimed.add(new BlockPos(1, 0, 0));

        blocks.step(1_000);

        assertThat(host.outputs).containsExactly("iron");
        assertThat(nearby).containsExactly("copper");
    }

    @Test
    void aCollectorRespectsClaimsThatCannotBeRead() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");
        world.unreadable = true;

        blocks.step(1_000);

        assertThat(host.outputs).isEmpty();
        assertThat(nearby).containsExactly("copper");
    }

    @Test
    void twoCollectorsNeverTakeTheSameItemTwice() {
        PlacedBlocks<String> blocks = grid();
        Host first = host();
        Host second = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, first);
        blocks.own(COLLECTOR, OWNER);
        blocks.load(SECOND, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, second);
        blocks.own(SECOND, OWNER);
        nearby.add("iron");

        blocks.step(1_000);

        // Only one collector should have taken it, because both take from one shared list.
        int taken = first.outputs.size() + second.outputs.size();
        assertThat(taken).isEqualTo(1);
        assertThat(nearby).isEmpty();
    }

    @Test
    void aCollectorLooksAtMostTwiceASecond() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");

        // First step collects at once.
        blocks.step(1);
        assertThat(host.outputs).containsExactly("copper");
        assertThat(nearby).isEmpty();

        // Within the next 500ms it does not look.
        nearby.add("iron");
        blocks.step(499);
        assertThat(nearby).containsExactly("iron");

        blocks.step(1);
        assertThat(host.outputs).containsExactly("copper", "iron");
        assertThat(nearby).isEmpty();
    }

    @Test
    void aCollectorKeepsItsOwnerAfterSaveAndLoad() {
        PlacedBlocks<String> before = grid();
        Host first = host();
        before.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, first);
        before.own(COLLECTOR, OWNER);
        nearby.add("copper");
        before.step(1_000);
        assertThat(first.outputs).containsExactly("copper");

        // Save (unload) and reload, as a chunk reload does: the owner must be read back from the save.
        SavedData saved = before.unload(COLLECTOR);

        PlacedBlocks<String> after = grid();
        Host second = host();
        after.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", saved, Face.NORTH, second);
        nearby.add("iron");
        after.step(1_000);

        assertThat(second.outputs).containsExactly("iron");
    }

    @Test
    void breakingMidPullDropsTheBlockAndLeavesItsContentsToHytale() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");
        blocks.step(1);
        assertThat(host.outputs).containsExactly("copper");
        assertThat(nearby).isEmpty();

        PlacedBlocks.Removed<String> removed = blocks.remove(COLLECTOR).orElseThrow();
        // TechnicalCore spills nothing itself: Hytale's ItemContainerSystem drops a removed container's
        // contents on the ground (ItemContainerSystems.onEntityRemove -> dropAllItemStacks), so nothing is
        // lost and nothing is doubled by breakUp returning no drops.
        assertThat(removed.drops()).isEmpty();
    }

    @Test
    void aCollectorWithASaveItCannotReadTakesNothingAndKeepsIt() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        SavedData newer = new SavedData(99, Map.of("Owner", "someone"));
        blocks.load(COLLECTOR, BlockKind.COLLECTOR, "technicalcore:collector", newer, Face.NORTH, host);
        blocks.own(COLLECTOR, OWNER);
        nearby.add("copper");

        blocks.step(1_000);

        assertThat(nearby).containsExactly("copper");
        assertThat(blocks.unload(COLLECTOR)).isEqualTo(newer);
    }

    private PlacedBlocks<String> grid() {
        return new PlacedBlocks<>(
                "world",
                "",
                lists,
                new PlacedBlocksTest.TextItems(),
                new DomainEventBus(new RecordingLog()),
                new RecordingLog());
    }

    private Host host() {
        return new Host(nearby);
    }

    /** A fake world that answers claim questions. */
    private static final class World implements Ground {
        private final Set<BlockPos> claimed = new java.util.HashSet<>();
        private boolean unreadable;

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
            return claimed.contains(at) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            return claimed.contains(at) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
        }

        @Override
        public boolean claimsReadable() {
            return !unreadable;
        }

        @Override
        public net.ofatech.technicalcore.domain.signal.Signal signal(BlockPos at) {
            return net.ofatech.technicalcore.domain.signal.Signal.UNKNOWN;
        }
    }

    /** A fake host that simulates item entities lying nearby, all taking from one shared list. */
    private final class Host extends PlacedBlocksTest.Host {
        final List<String> nearby;

        Host(List<String> nearby) {
            this.nearby = nearby;
        }

        @Override
        public Ground ground() {
            return world;
        }

        @Override
        public List<Lying> lying(int range) {
            return nearby.stream().map(this::lyingItem).toList();
        }

        private Lying lyingItem(String item) {
            return new Lying() {
                @Override
                public BlockPos at() {
                    return lyingAt.getOrDefault(item, COLLECTOR);
                }

                @Override
                public boolean take() {
                    if (outputs.size() >= 24 || !nearby.remove(item)) {
                        return false;
                    }
                    outputs.add(item);
                    return true;
                }
            };
        }
    }
}
