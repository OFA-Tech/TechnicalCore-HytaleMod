package net.ofatech.technicalcore.domain.save;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What a block or an item has saved, before anyone tried to understand it. The maps and lists in it cannot change.
 *
 * @param version the format it was written in, starting at 1
 */
public record SavedData(int version, Map<String, Object> values) {

    public SavedData {
        values = copy(values);
    }

    /** The same with one value more, or unchanged for no value. */
    public SavedData with(String key, Object value) {
        if (value == null) {
            return this;
        }
        Map<String, Object> more = new HashMap<>(values);
        more.put(key, value);
        return new SavedData(version, more);
    }

    private static Map<String, Object> copy(Map<?, ?> values) {
        return values.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        entry -> (String) entry.getKey(), entry -> copyValue(entry.getValue())));
    }

    private static Object copyValue(Object value) {
        return switch (value) {
            case Map<?, ?> map -> copy(map);
            case List<?> list -> list.stream().map(SavedData::copyValue).toList();
            default -> value;
        };
    }
}
