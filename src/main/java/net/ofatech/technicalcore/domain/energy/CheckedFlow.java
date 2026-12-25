package net.ofatech.technicalcore.domain.energy;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;

/** Whether an answer of an addon's line rule can be carried out without making or destroying energy. */
final class CheckedFlow {

    private CheckedFlow() {}

    static LineFlow of(LineFlow flow, LineLoad load, long stored, long capacity, long limit) {
        need(flow != null, "no answer");
        long delivered = within(flow.delivered(), load.demands(), "a machine gets more than it wants");
        long taken = within(flow.taken(), load.offers(), "a source gives more than it has");
        List<Long> changes = flow.batteryChanges();
        need(changes.size() == load.batteries().size(), "not one change for each store");
        long charged = 0;
        for (int i = 0; i < changes.size(); i++) {
            LineLoad.Battery store = load.batteries().get(i);
            long change = changes.get(i);
            need(change >= -Math.min(store.stored(), store.perStep()), "a store gives more than it can");
            need(change <= Math.min(store.capacity() - store.stored(), store.perStep()), "a store gets too much");
            charged = Math.addExact(charged, change);
        }
        need(delivered <= limit && taken <= limit, "more than the line carries");
        need(flow.lost() >= 0, "a negative loss");
        need(flow.stored() >= 0 && flow.stored() <= Math.max(capacity, stored), "more than the line holds");
        long after = Math.addExact(Math.addExact(flow.stored(), delivered), Math.addExact(charged, flow.lost()));
        need(after == Math.addExact(stored, taken), "what goes in is not what comes out and stays");
        return flow;
    }

    private static long within(List<Long> amounts, List<Long> most, String why) {
        need(amounts.size() == most.size(), "not one amount for each block");
        long sum = 0;
        for (int i = 0; i < amounts.size(); i++) {
            long amount = amounts.get(i);
            need(amount >= 0 && amount <= most.get(i), why);
            sum = Math.addExact(sum, amount);
        }
        return sum;
    }

    private static void need(boolean fine, String why) {
        if (!fine) {
            throw new DomainException("The line rule answered wrongly: " + why);
        }
    }
}
