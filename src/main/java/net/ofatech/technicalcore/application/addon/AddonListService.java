package net.ofatech.technicalcore.application.addon;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/** ControlCore's table decides who wins; this adds that a broken entry only costs itself. */
public final class AddonListService<T> implements AddonList<T> {

    private final AddonTable<T> table;
    private final String kind;
    private final Log log;
    private final Runnable changed;
    private final boolean reserved;

    /**
     * @param kind what one entry is called in the log, for example {@code machine}
     * @param changed runs after an entry was added or taken out, on the thread that did it
     */
    public AddonListService(AddonTable<T> table, String kind, Log log, Runnable changed) {
        this(table, kind, log, changed, false);
    }

    /** @param reserved whether only TechnicalCore may add ids that start with its name */
    public AddonListService(AddonTable<T> table, String kind, Log log, Runnable changed, boolean reserved) {
        this.reserved = reserved;
        this.table = table;
        this.kind = kind;
        this.log = log;
        this.changed = changed;
    }

    @Override
    public Subscription add(String modId, String entryId, int priority, Supplier<? extends T> entry) {
        try {
            if (entryId == null || entryId.indexOf(':') <= 0) {
                throw new DomainException("Its id must look like mymod:crusher");
            }
            if (reserved && entryId.startsWith("technicalcore:") && !"technicalcore".equals(modId)) {
                throw new DomainException("Only TechnicalCore adds ids that start with technicalcore:");
            }
            T made = entry.get();
            if (made == null) {
                throw new DomainException("It is empty");
            }
            var added = table.put(modId, entryId, priority, made);
            changed.run();
            return () -> {
                added.close();
                changed.run();
            };
        } catch (RuntimeException | Error e) {
            RuleCalls.rethrowIfTheMachines(e);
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
