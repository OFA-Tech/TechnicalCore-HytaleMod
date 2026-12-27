package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A sorter moves items from chests touching it to nearby chests that already hold the same item. */
class SorterTest {

    private static final BlockPos SORTER = new BlockPos(0, 64, 0);
    private static final BlockPos CHEST_A = new BlockPos(3, 64, 0);
    private static final BlockPos CHEST_B = new BlockPos(0, 67, 0);
    private static final BlockPos CHEST_C = new BlockPos(0, 64, 3);
    private static final BlockPos FAR = new BlockPos(4, 64, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    /** How many destination chests the sorter may look inside in one step. */
    private static final int SORT_BUDGET = 32;

    private final AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
    private final World world = new World();

    @Test
    void aSorterWithoutAnOwnerMovesNothing() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        host.putSource(Face.NORTH, "copper", 10);
        host.addDest(new Chest(CHEST_A).put("copper", 10));

        blocks.step(1_000);

        assertThat(host.outputs).isEmpty();
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
    }

    @Test
    void matchingItemGoesOnlyToAChestThatAlreadyHoldsIt() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        host.addDest(new Chest(CHEST_A).put("copper", 5));
        host.addDest(new Chest(CHEST_B).put("iron", 20));

        blocks.step(1_000);

        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(15);
        assertThat(host.dest(CHEST_B).qty(0)).isEqualTo(20);
    }

    @Test
    void fullDestinationIsSkippedAndNextUsed() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 40);
        Chest full = new Chest(CHEST_A, 1).put("copper", 64); // one slot, full
        Chest room = new Chest(CHEST_B, 1).put("copper", 10); // one slot, room for 54
        host.addDest(full);
        host.addDest(room);

        blocks.step(1_000);

        assertThat(full.qty(0)).isEqualTo(64);
        assertThat(room.qty(0)).isEqualTo(50); // took 40
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
    }

    @Test
    void halfFullDestinationTakesWhatFitsAndTheRestStays() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 100);
        Chest partial = new Chest(CHEST_A, 1).put("copper", 50); // one slot, room for 14
        host.addDest(partial);

        blocks.step(1_000);

        assertThat(partial.qty(0)).isEqualTo(64);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(86);
    }

    @Test
    void noMatchingChestMeansNothingMoves() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        host.addDest(new Chest(CHEST_A).put("iron", 10));

        blocks.step(1_000);

        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(10);
    }

    @Test
    void nothingIsLostOrDoubled() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 30);
        host.addDest(new Chest(CHEST_A).put("copper", 20));
        host.addDest(new Chest(CHEST_B).put("copper", 20));

        blocks.step(1_000);

        int total = host.source(Face.NORTH).qty(0)
                + host.dest(CHEST_A).qty(0)
                + host.dest(CHEST_B).qty(0);
        assertThat(total).isEqualTo(70);
    }

    @Test
    void theSourceChestIsNeverItsOwnDestination() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        // The source chest is also listed as a destination (it is within range).
        host.addDest(host.source(Face.NORTH));

        blocks.step(1_000);

        // Nothing moves: the only matching chest is the source itself, which is never a destination.
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
    }

    @Test
    void twoChestsTouchingTheSorterAreNotPassedBackAndForth() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        // Both chests touch the sorter (one on each of two faces).
        host.putSource(Face.NORTH, "copper", 10);
        host.putSource(Face.EAST, "copper", 10);
        // Each is also listed as a destination, but neither may be one.
        host.addDest(host.source(Face.NORTH));
        host.addDest(host.source(Face.EAST));

        blocks.step(1_000);

        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(host.source(Face.EAST).qty(0)).isEqualTo(10);
    }

    @Test
    void theWorkLimitIsHonouredPerStepAndContinuesAfterIt() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 1);
        // 50 destination chests, only the 40th holds copper: sorter visits 32 then 18 on the next step.
        for (int i = 0; i < 50; i++) {
            host.addDest(new Chest(new BlockPos(FAR.x() + i, FAR.y(), FAR.z())).put(i == 39 ? "copper" : "iron", 1));
        }

        blocks.step(1_000);

        assertThat(host.examined()).isEqualTo(SORT_BUDGET);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(1);

        // The next step goes on with the chests after the limit and finds the copper.
        blocks.step(1_000);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
        assertThat(host.dest(new BlockPos(FAR.x() + 39, FAR.y(), FAR.z())).qty(0))
                .isEqualTo(2);
        assertThat(host.examined()).isEqualTo(50);
    }

    @Test
    void threeChestsAreEachLookedAtOncePerStep() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 1);
        for (int i = 0; i < 3; i++) {
            host.addDest(new Chest(new BlockPos(FAR.x() + i, FAR.y(), FAR.z())).put("iron", 1));
        }

        blocks.step(1_000);

        assertThat(host.examined()).isEqualTo(3);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(1);
    }

    @Test
    void aSorterOnlySearchesEvery500Milliseconds() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(100);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(15);
        host.source(Face.NORTH).put("copper", 10);
        blocks.step(400);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        blocks.step(100);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
    }

    @Test
    void aChestOnLandTheOwnerMayNotUseIsSkippedAsSourceAndDestination() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        world.forbid(CHEST_A);
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(1_000);

        // Forbidden as a source: nothing comes out of it. Forbidden as a destination: nothing goes in.
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(5);
    }

    @Test
    void aForbiddenSourceSkipsItsItemsEvenWithAGoodDestination() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        world.forbid(SORTER.next(Face.NORTH));
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(1_000);

        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(5);
    }

    @Test
    void twoSortersNeverPassAnItemBackAndForth() {
        PlacedBlocks<String> blocks = grid();
        Host first = host();
        BlockPos secondPos = new BlockPos(3, 64, 0);
        Host second = new Host(secondPos);
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, first);
        blocks.load(secondPos, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, second);
        blocks.own(SORTER, OWNER);
        blocks.own(secondPos, OWNER);
        first.putSource(Face.NORTH, "copper", 10);
        second.putSource(Face.EAST, "copper", 10);
        // Each sorter sees the other sorter's touching chest as a destination.
        Chest secondSource = second.source(Face.EAST);
        Chest firstSource = first.source(Face.NORTH);
        first.addDest(secondSource);
        second.addDest(firstSource);

        for (int i = 0; i < 5; i++) {
            blocks.step(1_000);
        }

        assertThat(first.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(second.source(Face.EAST).qty(0)).isEqualTo(10);
        assertThat(secondSource.qty(0)).isEqualTo(10);
        assertThat(firstSource.qty(0)).isEqualTo(10);
    }

    @Test
    void aChestThatVanishesBetweenTheListAndTheMoveLosesNothing() {
        PlacedBlocks<String> blocks = grid();
        VanishingHost host = new VanishingHost();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        Chest dest = new Chest(CHEST_A).put("copper", 5);
        host.addDest(dest);
        host.vanishAfterFirstLook = true;

        blocks.step(1_000);

        // The chest vanished: nothing moved, nothing lost.
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(dest.qty(0)).isEqualTo(5);
    }

    @Test
    void anEmptySourceNeverScansForChests() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        host.source(Face.NORTH).take("copper", 10);
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(1_000);

        assertThat(host.scans()).isZero();
    }

    @Test
    void aCubeIsScannedAtMostOnceEveryFiveSeconds() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);

        blocks.step(1_000);
        blocks.step(1_500);
        assertThat(host.scans()).isEqualTo(1);

        blocks.step(6_000);
        // A step's time counts from the next step on.
        blocks.step(500);
        assertThat(host.scans()).isEqualTo(2);
    }

    @Test
    void aChestAddedLaterIsFoundAfterTheNextScan() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);

        blocks.step(1_000);
        assertThat(host.scans()).isEqualTo(1);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);

        host.addDest(new Chest(CHEST_A).put("copper", 5));
        blocks.step(1_500);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(host.scans()).isEqualTo(1);

        blocks.step(6_000);
        // A step's time counts from the next step on.
        blocks.step(500);
        assertThat(host.scans()).isEqualTo(2);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
        assertThat(host.dest(CHEST_A).qty(0)).isEqualTo(15);
    }

    @Test
    void aChestRemovedBetweenScansIsSkippedAndNothingIsLost() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        Chest dest = new Chest(CHEST_A).put("copper", 5);
        host.addDest(dest);

        blocks.step(1_000);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(0);
        assertThat(dest.qty(0)).isEqualTo(15);

        host.putSource(Face.NORTH, "copper", 10);
        host.dests.clear();
        blocks.step(1_000);
        assertThat(host.scans()).isEqualTo(1);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(dest.qty(0)).isEqualTo(15);

        blocks.step(6_000);
        // A step's time counts from the next step on.
        blocks.step(500);
        assertThat(host.scans()).isEqualTo(2);
        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
        assertThat(dest.qty(0)).isEqualTo(15);
    }

    /** A pipe could take from a furnace or a machine; a sorter may not. */
    @Test
    void onlyAPlainChestIsEverASource() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        Chest furnace = new Chest(SORTER.next(Face.NORTH)).put("copper", 10);
        host.sources.put(Face.NORTH, furnace); // a pipe would see it, but chestAt does not
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(1_000);

        assertThat(furnace.qty(0)).isEqualTo(10);
    }

    @Test
    void aChestOnLandTheOwnerMayNotBuildOnIsSkipped() {
        PlacedBlocks<String> blocks = grid();
        Host host = host();
        blocks.load(SORTER, BlockKind.SORTER, "technicalcore:sorter", null, Face.NORTH, host);
        blocks.own(SORTER, OWNER);
        host.putSource(Face.NORTH, "copper", 10);
        world.forbidBuild(CHEST_A);
        host.addDest(new Chest(CHEST_A).put("copper", 5));

        blocks.step(1_000);

        assertThat(host.source(Face.NORTH).qty(0)).isEqualTo(10);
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
        return new Host(SORTER);
    }

    /** A fake world that answers claim questions. Unclaimed land is allowed unless forbidden. */
    private static final class World implements Ground {
        /** Chests touching a sorter, which every sorter's host can find. */
        private final Map<BlockPos, Chest> touching = new HashMap<>();

        private final Map<BlockPos, Boolean> noLand = new HashMap<>();
        private final Map<BlockPos, Boolean> noUse = new HashMap<>();

        void forbid(BlockPos at) {
            noLand.put(at, true);
            noUse.put(at, true);
        }

        void forbidUse(BlockPos at) {
            noUse.put(at, true);
        }

        void forbidBuild(BlockPos at) {
            noLand.put(at, true);
        }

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
            return noLand.containsKey(at) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            return noUse.containsKey(at) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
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

    /** A fake chest holding one item id per slot, 64 per stack. */
    private static final class Chest implements Container {
        final BlockPos pos;
        private final int capacity;
        private final Map<Integer, String> item = new HashMap<>();
        private final Map<Integer, Integer> qty = new HashMap<>();

        Chest(BlockPos pos) {
            this(pos, 24);
        }

        Chest(BlockPos pos, int capacity) {
            this.pos = pos;
            this.capacity = capacity;
        }

        Chest put(String item, int quantity) {
            for (int s = 0; s < capacity; s++) {
                if (!this.item.containsKey(s)) {
                    this.item.put(s, item);
                    this.qty.put(s, quantity);
                    return this;
                }
            }
            return this;
        }

        int qty(int slot) {
            return qty.getOrDefault(slot, 0);
        }

        int total() {
            int sum = 0;
            for (int s = 0; s < capacity; s++) {
                if (item.containsKey(s)) {
                    sum += qty.get(s);
                }
            }
            return sum;
        }

        boolean holds(String item) {
            for (int s = 0; s < capacity; s++) {
                if (item.equals(this.item.get(s))) {
                    return true;
                }
            }
            return false;
        }

        long add(String item, long quantity) {
            if (!alive) {
                return 0;
            }
            long added = 0;
            for (int s = 0; s < capacity && added < quantity; s++) {
                if (item.equals(this.item.get(s))) {
                    long room = 64 - qty.get(s);
                    long take = Math.min(room, quantity - added);
                    qty.put(s, qty.get(s) + (int) take);
                    added += take;
                }
            }
            for (int s = 0; s < capacity && added < quantity; s++) {
                if (!this.item.containsKey(s)) {
                    long take = Math.min(64, quantity - added);
                    this.item.put(s, item);
                    qty.put(s, (int) take);
                    added += take;
                }
            }
            return added;
        }

        long take(String item, long quantity) {
            long taken = 0;
            for (int s = 0; s < capacity && taken < quantity; s++) {
                if (item.equals(this.item.get(s))) {
                    long have = qty.get(s);
                    long take = Math.min(have, quantity - taken);
                    qty.put(s, (int) (have - take));
                    taken += take;
                    if (qty.get(s) == 0) {
                        this.item.remove(s);
                        qty.remove(s);
                    }
                }
            }
            return taken;
        }

        @Override
        public Object identity() {
            return pos;
        }

        @Override
        public String cargo() {
            return ContentKind.ITEMS;
        }

        @Override
        public int slots() {
            return capacity;
        }

        @Override
        public String offered(int slot) {
            look();
            return item.get(slot);
        }

        @Override
        public long move(int slot, long most, Container into) {
            String it = item.get(slot);
            if (it == null || most <= 0) {
                return 0;
            }
            long have = qty.get(slot);
            long take = Math.min(most, have);
            Chest dest = (Chest) into;
            long added = dest.add(it, take);
            long left = have - added;
            this.qty.put(slot, (int) left);
            if (left == 0) {
                this.item.remove(slot);
                this.qty.remove(slot);
            } else {
                this.item.put(slot, it);
            }
            return added;
        }

        /** After the rule has looked inside once, the chest no longer answers. */
        private boolean looked;

        boolean alive = true;
        Runnable onLook;

        void look() {
            if (!looked) {
                looked = true;
                if (onLook != null) {
                    onLook.run();
                }
            }
        }

        boolean wasLookedAt() {
            return looked;
        }

        boolean vanished() {
            return looked;
        }
    }

    /** A fake host: source chests beside the sorter, destination chests in range. */
    private class Host extends PlacedBlocksTest.Host {
        private final Map<Face, Chest> sources = new EnumMap<>(Face.class);
        final List<Chest> dests = new ArrayList<>();
        private int examined;
        private int scans;
        private final BlockPos at;

        Host(BlockPos at) {
            this.at = at;
        }

        void putSource(Face face, String item, int quantity) {
            Chest chest = new Chest(at.next(face));
            chest.put(item, quantity);
            sources.put(face, chest);
            beside.put(face, chest);
            world.touching.put(chest.pos, chest);
        }

        Chest source(Face face) {
            return sources.get(face);
        }

        void addDest(Chest chest) {
            chest.onLook = () -> examined++;
            dests.add(chest);
        }

        Chest dest(BlockPos pos) {
            for (Chest chest : dests) {
                if (chest.pos.equals(pos)) {
                    return chest;
                }
            }
            return null;
        }

        int examined() {
            return examined;
        }

        int scans() {
            return scans;
        }

        @Override
        public Ground ground() {
            return world;
        }

        @Override
        public Neighbour beside(Face face, java.util.function.Function<BlockPos, BlockHost.Tanks> asked) {
            Chest chest = sources.get(face);
            return chest == null ? null : new Neighbour(chest, chest.pos, false);
        }

        @Override
        public List<net.ofatech.technicalcore.application.machine.BlockHost.Neighbour> chests(int range) {
            scans++;
            List<net.ofatech.technicalcore.application.machine.BlockHost.Neighbour> out = new ArrayList<>();
            for (Chest chest : dests) {
                out.add(new net.ofatech.technicalcore.application.machine.BlockHost.Neighbour(chest, chest.pos, false));
            }
            return out;
        }

        @Override
        public net.ofatech.technicalcore.application.machine.BlockHost.Neighbour chestAt(BlockPos at) {
            Chest chest = dest(at) != null ? dest(at) : world.touching.get(at);
            return chest == null
                    ? null
                    : new net.ofatech.technicalcore.application.machine.BlockHost.Neighbour(chest, chest.pos, false);
        }
    }

    /** A host whose destination chest vanishes after the first look. */
    private class VanishingHost extends Host {
        boolean vanishAfterFirstLook;

        VanishingHost() {
            super(SORTER);
        }

        @Override
        public List<net.ofatech.technicalcore.application.machine.BlockHost.Neighbour> chests(int range) {
            List<net.ofatech.technicalcore.application.machine.BlockHost.Neighbour> out = super.chests(range);
            if (vanishAfterFirstLook) {
                for (Chest chest : dests) {
                    chest.alive = false;
                }
                dests.clear();
            }
            return out;
        }
    }
}
