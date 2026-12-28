package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hypixel.hytale.codec.ExtraInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OwnBlockTest {

    private static final String ASSET = "{\"Kind\": \"Machine\", \"Type\": \"test:furnace\", \"Inputs\": 2}";

    @Test
    void readsWhatTheAssetFileSetsAndStartsWithoutSavedData() {
        OwnBlock block = decode(BsonDocument.parse(ASSET));

        assertThat(block.kind()).isEqualTo(BlockKind.MACHINE);
        assertThat(block.type()).isEqualTo("test:furnace");
        assertThat(block.inputs()).isEqualTo(2);
        assertThat(block.saved()).isNull();
    }

    @Test
    void keepsSavedDataOfAnyVersionThroughSavingAndLoading() {
        SavedData newer = new SavedData(99, Map.of("Energy", 5L, "Future", List.of(Map.of("Id", "x"))));
        OwnBlock block = decode(BsonDocument.parse(ASSET));
        block.save(newer);

        assertThat(decode(OwnBlock.CODEC.encode(block, new ExtraInfo())).saved())
                .isEqualTo(newer);
    }

    @Test
    void anUnreadableBigTankBackupKeepsTheExactBsonAfterTheBlockIsReplaced(@TempDir Path world) throws IOException {
        var raw = BsonDocument.parse("""
                {"Version":{"$numberLong":"99"},"Values":{"Amount":{"$binary":{"base64":"AQI=","subType":"00"}}},"Extra":true}
                """);
        var block = decode(BsonDocument.parse("{\"Kind\":\"BigTank\",\"Type\":\"technicalcore:big_tank\"}")
                .append("Saved", raw));
        Path copy = block.keepBigTankSave(world, new BlockPos(-5, 64, 3));
        block.save(null);

        assertThat(copy.getParent()).isEqualTo(world.resolve("technicalcore-big-tank-backups"));
        assertThat(copy.getFileName().toString()).startsWith("-5_64_3_");
        assertThat(BsonDocument.parse(Files.readString(copy))).isEqualTo(raw);
    }

    @Test
    void aFutureBigTankVersionCannotWrapToTheCurrentVersion() {
        var raw = BsonDocument.parse("""
                {"Kind":"BigTank","Type":"technicalcore:big_tank","Saved":{
                  "Version":{"$numberLong":"4294967297"},
                  "Values":{"Type":"technicalcore:big_tank","Private":false,"Amount":0,"Completed":0}
                }}
                """);
        assertThat(BigTankSave.FORMAT.read(decode(raw).saved()).value().isFailure())
                .isTrue();
    }

    @Test
    void aBackupPathThatIsAFileCannotProduceACopy(@TempDir Path world) throws IOException {
        var block = decode(BsonDocument.parse("""
                {"Kind":"BigTank","Type":"technicalcore:big_tank","Saved":{"Version":99,"Values":{"Future":true}}}
                """));
        Files.writeString(world.resolve("technicalcore-big-tank-backups"), "not a directory");
        SavedData before = block.saved();
        assertThatThrownBy(() -> block.keepBigTankSave(world, new BlockPos(0, 0, 0)))
                .isInstanceOf(IOException.class);
        assertThat(block.saved()).isEqualTo(before);
    }

    @Test
    void aStoredFilledMainClaimsOnlyOneDropAndTheProvisionalItemPlacementDoesNotDrop() {
        var asset = BsonDocument.parse("{\"Kind\":\"BigTank\",\"Type\":\"technicalcore:big_tank\"}");
        var old = decode(asset);
        old.save(BigTankSave.FORMAT.write(new MachineBlock<>(
                old.type(), Access.NOBODY, new BigTankSave(new TankData("sciencecore:water", 1), 0))));
        assertThat(old.claimStoredBigTankDrop(decode(asset))).isTrue();
        assertThat(old.claimStoredBigTankDrop(null)).isFalse();
        assertThat(decode(asset).claimStoredBigTankDrop(old)).isFalse();
        assertThat(decode(asset).claimStoredBigTankDrop(null)).isTrue();
    }

    @Test
    void aCopyDoesNotChangeWithTheOriginal() {
        OwnBlock block = decode(BsonDocument.parse(ASSET));
        block.save(new SavedData(1, Map.of("Energy", 5L)));
        OwnBlock copy = (OwnBlock) block.clone();

        block.save(new SavedData(1, Map.of("Energy", 6L)));

        assertThat(copy.saved()).isEqualTo(new SavedData(1, Map.of("Energy", 5L)));
        assertThat(copy.type()).isEqualTo("test:furnace");
    }

    @Test
    void everyKindOfValueWeWriteReadsBackAndASaveThatThrowsKeepsTheOldOne() {
        SavedData data =
                new SavedData(3, Map.of("text", "a", "flag", true, "int", 7, "long", 3_000_000_000L, "double", 0.5));
        OwnBlock block = decode(BsonDocument.parse(ASSET));
        block.save(data);

        assertThatThrownBy(() -> block.save(new SavedData(3, Map.of("bad", 1.5f))))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(decode(OwnBlock.CODEC.encode(block, new ExtraInfo())).saved())
                .isEqualTo(data);
    }

    private static OwnBlock decode(BsonDocument document) {
        return OwnBlock.CODEC.decode(document, new ExtraInfo());
    }
}
