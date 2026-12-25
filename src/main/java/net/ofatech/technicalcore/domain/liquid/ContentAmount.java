package net.ofatech.technicalcore.domain.liquid;

import net.ofatech.technicalcore.domain.guard.Guard;

/** So much of a liquid or gas, as a recipe names it. The kind says which tanks can hold it. */
public record ContentAmount(String kind, String content, long amount) {

    public static final long MOST = 1_000_000_000L;

    public ContentAmount {
        Guard.notBlank(kind, "kind");
        Guard.notBlank(content, "content");
        Guard.inRange(amount, 1, MOST, "amount");
    }
}
