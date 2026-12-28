package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.ofatech.technicalcore.application.machine.ExampleSavesTest;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Setup;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.fakes.RecordingLog;
import net.ofatech.technicalcore.infrastructure.persistence.JsonPlayerDataStore;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What the save code of tag v0.1.0 wrote, as BSON: each example block loaded and unloaded once, one machine with every
 * field, the data of broken blocks' items, and the players file. The files are never written again.
 */
class V010SavesTest {

    private static final Path SAVES = Path.of("src/test/resources/saves");
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId FRIEND = PlayerId.of(new UUID(3, 4));

    private static BsonDocument saves() throws IOException {
        return BsonDocument.parse(Files.readString(SAVES.resolve("v0.1.0-blocks.json")));
    }

    private static OwnBlock decode(BsonDocument document) {
        return OwnBlock.CODEC.decode(document, new ExtraInfo());
    }

    @Test
    void everyBlockV010SavedLoadsAndIsSavedAgainAsItWas() throws IOException {
        var blocks = saves().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("block"))
                .toList();
        assertThat(blocks).hasSize(36);
        for (var entry : blocks) {
            BsonDocument old = entry.getValue().asDocument();
            OwnBlock block = decode(old);

            block.save(ExampleSavesTest.reloaded(block.kind(), block.type(), block.saved()));

            assertThat(OwnBlock.CODEC.encode(block, new ExtraInfo()))
                    .as(entry.getKey())
                    .isEqualTo(old);
        }
    }

    @Test
    void aMachineWithEveryFieldAndTheItemsOfBrokenBlocksKeepEveryValue() throws IOException {
        keeps("full machine", MachineFormats.<String>machine(item -> item, item -> (String) item));
        keeps("item battery", MachineFormats.BATTERY);
        keeps("item generator", MachineFormats.GENERATOR);
        keeps("item tank", TankData.FORMAT);
        keeps("item big tank", BigTankSave.FORMAT);
        keeps("item converter", ConverterSave.FORMAT);
    }

    private static <T> void keeps(String name, SaveFormat<T> format) throws IOException {
        BsonDocument old = saves().getDocument(name);
        OwnBlock block = decode(old);
        Function<SavedData, SavedData> again =
                saved -> format.write(format.read(saved).value().value());

        block.save(again.apply(block.saved()));

        assertThat(OwnBlock.CODEC.encode(block, new ExtraInfo())).as(name).isEqualTo(old);
    }

    @Test
    void anItemKeepsItsSetupAndTrustedPlayers() throws IOException {
        SavedData item = decode(saves().getDocument("item setup and trusted")).saved();

        Setup setup = MachineFormats.setup(item);
        Access access = MachineFormats.access(item.values(), true);

        assertThat(setup)
                .isEqualTo(new Setup(
                        Set.of(Face.NORTH),
                        Map.of("items", Map.of(Face.UP, SideMode.IN)),
                        Run.WITH_SIGNAL,
                        new BlockAddress("default", "", new BlockPos(1, 2, 3)),
                        "furnace-line"));
        assertThat(access.owner()).isEqualTo(OWNER);
        assertThat(access.trusted()).containsExactly(FRIEND);
        assertThat(MachineFormats.itemWithTrusted(MachineFormats.itemWithSetup(null, setup), access))
                .isEqualTo(item);
    }

    @Test
    void thePlayersFileIsReadAndKept(@TempDir Path folder) throws IOException {
        Path file = Files.copy(SAVES.resolve("v0.1.0-players.json"), folder.resolve("players.json"));
        var store = new JsonPlayerDataStore(file, new RecordingLog());
        store.put(PlayerId.of(new UUID(5, 6)), "name", "Third");
        store.flush();

        var again = new JsonPlayerDataStore(file, new RecordingLog());

        assertThat(List.of(OWNER, FRIEND).stream()
                        .map(player -> again.get(player, "name").orElseThrow()))
                .containsExactly("Owner", "Friend");
    }
}
