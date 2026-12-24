package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bson.BsonArray;
import org.bson.BsonBoolean;
import org.bson.BsonDocument;
import org.bson.BsonDouble;
import org.bson.BsonInt32;
import org.bson.BsonInt64;
import org.bson.BsonString;
import org.bson.BsonValue;

/** Translates saved values to Hytale's save format and back. Kinds we never write are passed through untouched. */
final class BsonValues {

    private BsonValues() {}

    static BsonDocument write(Map<?, ?> values) {
        BsonDocument document = new BsonDocument();
        values.forEach((key, value) -> document.put((String) key, writeValue(value)));
        return document;
    }

    static Map<String, Object> read(BsonDocument document) {
        Map<String, Object> values = new HashMap<>();
        document.forEach((key, value) -> values.put(key, readValue(value)));
        return values;
    }

    private static BsonValue writeValue(Object value) {
        return switch (value) {
            case BsonValue untouched -> untouched;
            case Map<?, ?> map -> write(map);
            case List<?> list ->
                new BsonArray(list.stream().map(BsonValues::writeValue).toList());
            case String text -> new BsonString(text);
            case Boolean flag -> BsonBoolean.valueOf(flag);
            case Integer number -> new BsonInt32(number);
            case Long number -> new BsonInt64(number);
            case Double number -> new BsonDouble(number);
            default ->
                throw new IllegalArgumentException(
                        "Cannot save a " + value.getClass().getName());
        };
    }

    private static Object readValue(BsonValue value) {
        return switch (value) {
            case BsonDocument document -> read(document);
            case BsonArray array -> array.stream().map(BsonValues::readValue).toList();
            case BsonString text -> text.getValue();
            case BsonBoolean flag -> flag.getValue();
            case BsonInt32 number -> number.getValue();
            case BsonInt64 number -> number.getValue();
            case BsonDouble number -> number.getValue();
            default -> value;
        };
    }
}
