package net.ofatech.technicalcore.api;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.event.Subscription;

/**
 * A list other mods can add to. When two mods add the same id, the higher priority wins, then the mod id that comes
 * first in the alphabet, whatever the loading order. Upper and lower case are the same in every id.
 *
 * @param <T> what an entry is
 */
public interface AddonList<T> {

    /**
     * Adds an entry. An entry that cannot be made is skipped and named in the log, so your other entries still load.
     *
     * @param modId your mod
     * @param entryId the entry's id with a mod id in front, for example {@code mymod:crusher}
     * @param priority the higher one wins; use 0 unless the entry is meant to replace another mod's
     * @param entry makes the entry; called once, right away
     * @return close it to take the entry out again
     */
    Subscription add(String modId, String entryId, int priority, Supplier<? extends T> entry);

    /** @return the entry in use, or empty if there is none with this id */
    Optional<T> find(String entryId);

    /** @return a copy of every entry in use by lower case id, sorted by id */
    Map<String, T> all();
}
