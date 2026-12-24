package net.ofatech.technicalcore.domain.save;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/** Writes one kind of data in its newest version, and reads every version up to that one. */
public final class SaveFormat<T> {

    private final Function<T, Map<String, Object>> writer;
    private final Function<Map<String, Object>, T> reader;
    private final List<UnaryOperator<Map<String, Object>>> upgrades;

    /**
     * @param upgrades the first one turns version 1 into version 2, and so on. Never change or remove a released one.
     */
    public SaveFormat(
            Function<T, Map<String, Object>> writer,
            Function<Map<String, Object>, T> reader,
            List<UnaryOperator<Map<String, Object>>> upgrades) {
        this.writer = writer;
        this.reader = reader;
        this.upgrades = List.copyOf(upgrades);
    }

    public SavedData write(T value) {
        return new SavedData(version(), writer.apply(value));
    }

    public Loaded<T> read(SavedData saved) {
        return new Loaded<>(saved, understand(saved));
    }

    private Result<T> understand(SavedData saved) {
        if (saved.version() > version()) {
            return Result.failure(Error.unavailable(
                    "Save.Newer",
                    "Saved by a newer version of the mod (format " + saved.version() + ", this one knows " + version()
                            + ")"));
        }
        try {
            Map<String, Object> values = saved.values();
            for (UnaryOperator<Map<String, Object>> upgrade : upgrades.subList(saved.version() - 1, upgrades.size())) {
                values = upgrade.apply(new HashMap<>(values));
            }
            return Result.success(Objects.requireNonNull(reader.apply(values), "nothing was read"));
        } catch (RuntimeException e) {
            return Result.failure(
                    Error.failure("Save.Broken", "Format " + saved.version() + " could not be read: " + e));
        }
    }

    private int version() {
        return upgrades.size() + 1;
    }
}
