package net.ofatech.technicalcore.application.addon;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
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
    private final Consumer<String> changed;
    private final boolean reserved;
    private final BiConsumer<String, T> check;
    /** The live additions, to know with which priority each winner was added. */
    private final List<Claim> claims = new CopyOnWriteArrayList<>();

    private record Claim(String entryId, String modId, int priority) {}

    /**
     * @param kind what one entry is called in the log, for example {@code machine}
     * @param changed runs after an entry was added or taken out, on the thread that did it
     */
    public AddonListService(AddonTable<T> table, String kind, Log log, Consumer<String> changed) {
        this(table, kind, log, changed, false);
    }

    /** @param reserved whether only TechnicalCore may add ids that start with its name */
    public AddonListService(AddonTable<T> table, String kind, Log log, Consumer<String> changed, boolean reserved) {
        this(table, kind, log, changed, reserved, (modId, entry) -> {});
    }

    /** @param check throws for an entry this mod may not add */
    AddonListService(
            AddonTable<T> table,
            String kind,
            Log log,
            Consumer<String> changed,
            boolean reserved,
            BiConsumer<String, T> check) {
        this.check = check;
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
            check.accept(modId, made);
            var added = table.put(modId, entryId, priority, made);
            Claim claim = new Claim(folded(entryId), folded(modId), priority);
            claims.removeIf(old -> old.entryId.equals(claim.entryId) && old.modId.equals(claim.modId));
            claims.add(claim);
            changed.accept(entryId);
            return () -> {
                added.close();
                claims.removeIf(mine -> mine == claim);
                changed.accept(entryId);
            };
        } catch (RuntimeException | Error e) {
            RuleCalls.rethrowIfTheMachines(e);
            log.warn("Skipped " + kind + " " + entryId + " from " + modId + ": " + e.getMessage());
            return () -> {};
        }
    }

    /** @return the entries in use, in the order in which one comes before another: ControlCore's clash rule */
    public List<Map.Entry<String, T>> ranked() {
        Comparator<Claim> rule =
                Comparator.comparingInt(Claim::priority).reversed().thenComparing(Claim::modId);
        return table.all().entrySet().stream()
                .sorted(Comparator.comparing(
                        entry -> claims.stream()
                                .filter(claim -> claim.entryId.equals(folded(entry.getKey())))
                                .min(rule)
                                .orElse(new Claim("", "", Integer.MIN_VALUE)),
                        rule))
                .toList();
    }

    private static String folded(String id) {
        return id.toLowerCase(Locale.ROOT);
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
