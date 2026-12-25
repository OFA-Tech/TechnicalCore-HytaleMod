package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.Sink;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.pipe.Container;

/**
 * The tanks of one kind on one side of a machine as a pipe sees them: it takes from the output tanks and pours into the
 * input tanks. Every move reads the tanks anew and writes them back at once.
 */
final class TankSide implements Container, Sink {
    private final Object machine;
    private final String kind;
    private final Supplier<MachineTanks> tanks;
    private final java.util.function.Consumer<MachineTanks> keep;
    private final boolean input;
    /** Whether a content may go into this empty tank, given all the input tanks. */
    private final Opens opens;

    @FunctionalInterface
    interface Opens {
        boolean test(String content, Tank empty, List<Tank> inputs);
    }

    private final Predicate<String> used;

    TankSide(
            Object machine,
            String kind,
            boolean input,
            Supplier<MachineTanks> tanks,
            java.util.function.Consumer<MachineTanks> keep,
            Predicate<String> used,
            Opens opens) {
        this.machine = machine;
        this.kind = kind;
        this.input = input;
        this.tanks = tanks;
        this.keep = keep;
        this.used = used;
        this.opens = opens;
    }

    private List<Tank> side(MachineTanks all) {
        return (input ? all.inputs() : all.outputs())
                .stream().filter(tank -> tank.cargo().equals(kind)).toList();
    }

    @Override
    public Object identity() {
        return machine;
    }

    @Override
    public String cargo() {
        return kind;
    }

    @Override
    public int slots() {
        return side(tanks.get()).size();
    }

    @Override
    public String offered(int slot) {
        return side(tanks.get()).get(slot).offered(0);
    }

    @Override
    public long move(int slot, long most, Container into) {
        // Each read is a copy, so the one read first still holds what was there.
        MachineTanks before = tanks.get();
        MachineTanks given = tanks.get();
        Tank source = side(given).get(slot);
        TankData held = source.data();
        long offered = Math.min(most, held.amount());
        if (offered < 1) {
            return 0;
        }
        // The source gives first, so a write that fails leaves nothing in two places.
        source.drain(offered);
        keep.accept(given);
        long taken = 0;
        try {
            taken = ((Sink) into).receive(held.content(), offered, held.worth());
        } finally {
            if (taken < offered) {
                if (taken > 0) {
                    side(before).get(slot).drain(taken);
                }
                keep.accept(before);
            }
        }
        return taken;
    }

    @Override
    public long receive(String content, long most, long worth) {
        if (!used.test(content)) {
            return 0;
        }
        MachineTanks all = tanks.get();
        // One tank for each content, so one liquid never fills the tank the next one needs.
        Tank tank = side(all).stream()
                .filter(each -> content.equals(each.data().content()))
                .findFirst()
                .orElseGet(() -> side(all).stream()
                        .filter(each -> each.data().content() == null && opens.test(content, each, all.inputs()))
                        .findFirst()
                        .orElse(null));
        long moved = tank == null ? 0 : tank.receive(content, most, worth);
        if (moved > 0) {
            keep.accept(all);
        }
        return moved;
    }
}
