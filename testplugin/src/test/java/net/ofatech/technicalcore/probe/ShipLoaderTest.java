package net.ofatech.technicalcore.probe;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShipLoaderTest {

    private final List<String> log = new ArrayList<>();
    private final ShipLoader loader = new ShipLoader(log::add, new ShipLoader.Parts() {
        @Override
        public void column(Holder<ChunkStore> holder, int x, int z) {}

        @Override
        public void section(Holder<ChunkStore> holder, int x, int y, int z) {}
    });

    private static boolean neverSaved(Holder<ChunkStore> holder) {
        return holder.getArchetype().contains(ChunkStore.REGISTRY.getNonSerializedComponentType());
    }

    @Test
    void everyColumnIsAnsweredAndMarkedNeverToBeSaved() {
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                assertThat(neverSaved(loader.loadHolder(x, z).join())).isTrue();
            }
        }
    }

    @Test
    void everySectionIsAnsweredAndMarkedNeverToBeSaved() {
        for (int y = 0; y < 4; y++) {
            assertThat(neverSaved(loader.loadSectionHolder(0, y, 0).join())).isTrue();
        }
    }

    @Test
    void askingForAColumnWritesALogLine() {
        loader.loadHolder(0, 0).join();
        assertThat(log).singleElement().asString().contains("column 0 0");
    }

    @Test
    void makeNeedsTheWordThatSaysTheWorldMayBeDestroyed() {
        assertThat(ShipCommands.confirmed("throwaway")).isTrue();
        assertThat(ShipCommands.confirmed("yes")).isFalse();
        assertThat(ShipCommands.confirmed("")).isFalse();
    }
}
