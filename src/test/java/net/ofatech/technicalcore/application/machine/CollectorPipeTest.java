package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.Container;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A pipe beside a collector can take its items out; nothing can be pushed into a collector. */
class CollectorPipeTest {

    private static final String PIPE = "test:pipe";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PipeFace PULL = PipeFace.of(FaceMode.PULL, Filter.NONE);
    private static final PipeFace PUSH = PipeFace.of(FaceMode.PUSH, Filter.NONE);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final DomainEventBus bus = new DomainEventBus(log);
    private PlacedBlocks<String> blocks = fresh();
    private Host collectorHost;
    /** What a pipe pushes into the chest beside it. */
    private final List<String> chestItems = new ArrayList<>();

    CollectorPipeTest() {
        lists.pipes()
                .add(
                        "test",
                        PIPE,
                        0,
                        () -> PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000));
    }

    @Test
    void aPipeTakesItemsOutOfACollector() {
        // Collector at 0 with items in its slots, pipe at 1 pulling from it, chest at 2.
        collectorHost = load(0, BlockKind.COLLECTOR, "technicalcore:collector", null, Face.UP);
        blocks.own(at(0), OWNER);
        collectorHost.outputs.addAll(List.of("copper", "copper", "iron"));

        Host pipe = load(1, BlockKind.PIPE, PIPE, null, Face.UP);
        pipe.beside.put(Face.WEST, collectorContainer());
        pipe.own.put(Face.WEST, at(0));
        assertThat(blocks.setPipeFace(at(1), Face.WEST, PULL)).isTrue();

        Host pipe2 = load(2, BlockKind.PIPE, PIPE, null, Face.UP);
        pipe2.beside.put(Face.EAST, chestContainer());
        pipe2.own.put(Face.EAST, at(2));
        assertThat(blocks.setPipeFace(at(2), Face.EAST, PUSH)).isTrue();

        run(3_000);

        // The pipe drained the collector's slots.
        assertThat(collectorHost.outputs).isEmpty();
        assertThat(chestItems).containsExactly("copper", "copper", "iron");
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new TextItems(), bus, log);
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved, Face facing) {
        Host host = new Host();
        blocks.load(at(x), kind, type, saved, facing, host);
        return host;
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private Container collectorContainer() {
        return new ListContainer("collector", collectorHost.outputs);
    }

    private Container chestContainer() {
        return new ListContainer("chest", chestItems);
    }

    /** A list of item ids as a pipe container; move() takes from the source list into the target. */
    private static final class ListContainer implements Container {
        private final List<String> items;

        private ListContainer(String name, List<String> items) {
            this.items = items;
        }

        @Override
        public Object identity() {
            return this;
        }

        @Override
        public String cargo() {
            return ContentKind.ITEMS;
        }

        @Override
        public int slots() {
            return items.size();
        }

        @Override
        public String offered(int slot) {
            return slot < items.size() ? items.get(slot) : null;
        }

        @Override
        public long move(int slot, long most, Container into) {
            ListContainer to = (ListContainer) into;
            to.items.add(items.remove(slot));
            return 1;
        }
    }
}
