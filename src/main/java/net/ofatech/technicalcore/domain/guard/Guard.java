package net.ofatech.technicalcore.domain.guard;

public final class Guard {

    private Guard() {}

    public static <T> T notNull(T value, String name) {
        if (value == null) {
            throw new DomainException(name + " must not be null");
        }
        return value;
    }

    public static long inRange(long value, long min, long max, String name) {
        if (value < min || value > max) {
            throw new DomainException(name + " must be between " + min + " and " + max + ", not " + value);
        }
        return value;
    }

    public static String notBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new DomainException(name + " must not be blank");
        }
        return value;
    }
}
