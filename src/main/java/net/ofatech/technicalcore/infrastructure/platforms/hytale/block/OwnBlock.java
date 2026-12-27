package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.EnumCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.liquid.BigTankSave;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonInt64;
import org.bson.BsonNumber;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;

/** Marks a Hytale block as one of ours and holds what it saves. The block's asset file sets kind, type and inputs. */
public final class OwnBlock implements Component<ChunkStore> {

    /** The saved values have no fixed shape, because data from a newer version is kept untouched. */
    @SuppressWarnings("deprecation")
    static final BuilderCodec<OwnBlock> CODEC = BuilderCodec.builder(OwnBlock.class, OwnBlock::new)
            .append(new KeyedCodec<>("Kind", new EnumCodec<>(BlockKind.class)), (b, v) -> b.kind = v, b -> b.kind)
            .add()
            .append(new KeyedCodec<>("Type", Codec.STRING), (b, v) -> b.type = v, b -> b.type)
            .add()
            .append(new KeyedCodec<>("Inputs", Codec.INTEGER), (b, v) -> b.inputs = v, b -> b.inputs)
            .add()
            .append(new KeyedCodec<>("Saved", Codec.BSON_DOCUMENT), (b, v) -> b.saved = v, b -> b.saved)
            .add()
            .build();

    private BlockKind kind;
    private String type;
    private int inputs;
    private BsonDocument saved;
    private boolean storedBigTankDropped;

    BlockKind kind() {
        return kind;
    }

    /** @return id of its entry in the addon lists */
    String type() {
        return type;
    }

    /** @return how many slots of its container are input slots; the rest are output slots */
    int inputs() {
        return inputs;
    }

    /** @return what it saved, or null for a new block */
    SavedData saved() {
        if (saved == null) {
            return null;
        }
        var value = saved.get("Version");
        int version = kind == BlockKind.BIG_TANK
                ? switch (value) {
                    case BsonInt32 number -> number.getValue();
                    case BsonInt64 number
                    when number.getValue() >= 1 && number.getValue() <= Integer.MAX_VALUE -> number.intValue();
                    case null, default -> 0;
                }
                : value instanceof BsonNumber number ? number.intValue() : 0;
        BsonDocument values = saved.get("Values") instanceof BsonDocument document ? document : new BsonDocument();
        return new SavedData(version, BsonValues.read(values));
    }

    void save(SavedData data) {
        saved = data == null
                ? null
                : new BsonDocument("Version", new BsonInt32(data.version()))
                        .append("Values", BsonValues.write(data.values()));
    }

    @Override
    public Component<ChunkStore> clone() {
        OwnBlock copy = new OwnBlock();
        copy.kind = kind;
        copy.type = type;
        copy.inputs = inputs;
        copy.saved = saved == null ? null : saved.clone();
        return copy;
    }

    void copyRawSaveTo(OwnBlock target) {
        target.saved = saved == null ? null : saved.clone();
    }

    boolean claimStoredBigTankDrop(OwnBlock replacement) {
        if (storedBigTankDropped) {
            return false;
        }
        if (replacement != null && replacement.kind == BlockKind.BIG_TANK && replacement.saved != null) {
            SavedData data = saved();
            var contents = data == null ? null : BigTankSave.FORMAT.read(data).value();
            // Hytale's item placement replaces its provisional empty main with the real item data.
            if (contents == null
                    || (contents.isSuccess()
                            && contents.value().data().contents().amount() == 0)) {
                return false;
            }
        }
        storedBigTankDropped = true;
        return true;
    }

    Path keepBigTankSave(Path world, BlockPos at) throws IOException {
        if (saved == null) {
            throw new IOException("No raw big tank save at " + at);
        }
        Path directory = Files.createDirectories(world.resolve("technicalcore-big-tank-backups"));
        Path pending = Files.createTempFile(directory, at.x() + "_" + at.y() + "_" + at.z() + "_", ".pending");
        Path copy = pending.resolveSibling(pending.getFileName().toString().replace(".pending", ".json"));
        try {
            Files.writeString(
                    pending,
                    saved.toJson(JsonWriterSettings.builder()
                            .outputMode(JsonMode.EXTENDED)
                            .build()));
            try (var file = FileChannel.open(pending, StandardOpenOption.WRITE)) {
                file.force(true);
            }
            return Files.move(pending, copy, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(pending);
        }
    }
}
