package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.ExtraInfo;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.bson.BsonDocument;

/** For test hosts: a block save that only works in memory fails on the server. */
public final class HytaleSave {

    private HytaleSave() {}

    public static void check(SavedData data) {
        SavedData read;
        try {
            OwnBlock block = new OwnBlock();
            block.save(data);
            BsonDocument written = OwnBlock.CODEC.encode(block, new ExtraInfo());
            read = OwnBlock.CODEC
                    .decode(
                            BsonDocument.parse(written.toJson(com.hypixel.hytale.server.core.util.BsonUtil.SETTINGS)),
                            new ExtraInfo())
                    .saved();
        } catch (RuntimeException e) {
            // An Error, because the mod catches and logs what a save throws.
            throw new AssertionError("Hytale cannot hold " + data, e);
        }
        if (data == null ? read != null : !read.equals(new SavedData(data.version(), narrowed(data.values())))) {
            throw new AssertionError("Read back " + read + " after saving " + data);
        }
    }

    /** Hytale's JSON files write a long as a bare number, so a small one is read back as an int. */
    @SuppressWarnings("unchecked")
    private static <T> T narrowed(T value) {
        Object result = switch (value) {
            case Long n when n == n.intValue() -> n.intValue();
            case java.util.Map<?, ?> map -> {
                var copy = new java.util.HashMap<Object, Object>();
                map.forEach((key, each) -> copy.put(key, narrowed(each)));
                yield copy;
            }
            case java.util.List<?> list ->
                list.stream().map(HytaleSave::narrowed).toList();
            default -> value;
        };
        return (T) result;
    }
}
