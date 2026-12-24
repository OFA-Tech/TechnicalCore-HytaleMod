package net.ofatech.technicalcore.application.addon;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** ControlCore's table decides who wins; this adds that a broken entry only costs itself. */
public final class AddonListService<T> implements AddonList<T> {

    private final AddonTable<T> table;
    private final String kind;
    private final Log log;

    /** @param kind what one entry is called in the log, for example {@code machine} */
    public AddonListService(AddonTable<T> table, String kind, Log log) {
        this.table = table;
        this.kind = kind;
        this.log = log;
    }

    @Override
    public Subscription add(String modId, String entryId, int priority, Supplier<? extends T> entry) {
        try {
            if (entryId == null || entryId.indexOf(':') <= 0) {
                throw new DomainException("Its id must look like mymod:crusher");
            }
            T made = entry.get();
            if (made == null) {
                throw new DomainException("It is empty");
            }
            return table.put(modId, entryId, priority, made)::close;
        } catch (RuntimeException e) {
            log.warn("Skipped " + kind + " " + entryId + " from " + modId + ": " + e.getMessage());
            return () -> {};
        }
    }

    @Override
    public Optional<T> find(String entryId) {
        return table.find(entryId);
    }

    @Override
    public Map<String, T> all() {
        return table.all();
    }
}
