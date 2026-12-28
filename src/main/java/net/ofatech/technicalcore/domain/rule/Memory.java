package net.ofatech.technicalcore.domain.rule;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.save.SavedData;

/**
 * What one block remembers for its addon. It is saved with the block. What a call writes is dropped if the call
 * fails. Write it and read it with a {@link net.ofatech.technicalcore.domain.save.SaveFormat} of your own.
 */
public final class Memory {

    /** The most it holds: every key and text counts its length, and every value 8 more. */
    public static final int MOST = 4_096;

    private SavedData held;
    private boolean written;

    public Memory() {}

    public Memory(SavedData held) {
        this.held = held;
    }

    public Optional<SavedData> read() {
        return Optional.ofNullable(held);
    }

    /**
     * @param data maps, lists, texts, numbers (int, long, double) and booleans. Read a whole number as a {@link
     *     Number}: Hytale can give a small long back as an int.
     */
    public void write(SavedData data) {
        if (data != null && (data.version() < 1 || size(data.values()) > MOST)) {
            throw new DomainException("A block remembers at most " + MOST + ", from version 1 on");
        }
        held = data;
        written = true;
    }

    /** @return whether {@link #write} was called */
    public boolean written() {
        return written;
    }

    private static long size(Object value) {
        return 8
                + switch (value) {
                    case String text -> text.length();
                    case Integer number -> 0;
                    case Long number -> 0;
                    case Double number -> 0;
                    case Boolean flag -> 0;
                    case List<?> list -> list.stream().mapToLong(Memory::size).sum();
                    case Map<?, ?> map ->
                        map.entrySet().stream()
                                .mapToLong(entry -> ((String) entry.getKey()).length() + size(entry.getValue()))
                                .sum();
                    default ->
                        throw new DomainException(
                                "A block cannot remember a " + value.getClass().getName());
                };
    }
}
