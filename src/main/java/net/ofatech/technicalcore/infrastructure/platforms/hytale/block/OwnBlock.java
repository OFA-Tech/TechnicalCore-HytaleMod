package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.EnumCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonNumber;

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
        int version = saved.get("Version") instanceof BsonNumber number ? number.intValue() : 0;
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
}
