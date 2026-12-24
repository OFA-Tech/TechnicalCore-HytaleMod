package net.ofatech.technicalcore.application.addon;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.pipe.PipeGuard;
import net.ofatech.technicalcore.domain.pipe.PipeUse;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/** What pipes may touch: the admin's switch, and what protection mods say. */
public final class PipeRules {

    private record Guard(String modId, PipeGuard asked, AtomicBoolean failed) {}

    private final Log log;
    private final List<Guard> guards = new CopyOnWriteArrayList<>();
    private volatile BooleanSupplier pullFromChests = () -> true;

    PipeRules(Log log) {
        this.log = log;
    }

    /** @param allowed read on every move, so a change works at once */
    public void pullFromChests(BooleanSupplier allowed) {
        pullFromChests = allowed;
    }

    /** @return close it to stop asking */
    public Subscription guard(String modId, PipeGuard guard) {
        Guard added = new Guard(modId, guard, new AtomicBoolean());
        guards.add(added);
        return () -> guards.removeIf(known -> known == added);
    }

    /**
     * @param ours whether the block is one of ours, which has an owner, unlike a chest
     * @param pulls whether the pipe takes out of it
     */
    public boolean allows(PipeUse use, boolean ours, boolean pulls) {
        if (pulls && !ours && !pullFromChests.getAsBoolean()) {
            return false;
        }
        return guards.stream().allMatch(guard -> allows(guard, use));
    }

    private boolean allows(Guard guard, PipeUse use) {
        try {
            return guard.asked.mayUse(use);
        } catch (RuntimeException | Error e) {
            RuleCalls.rethrowIfTheMachines(e);
            if (guard.failed.compareAndSet(false, true)) {
                log.error("Pipes stop wherever " + guard.modId + " fails to say whether they may use a block", e);
            }
            return false;
        }
    }
}
