package net.ofatech.technicalcore.application.machine;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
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
    private final Takes takes;
    private final BiConsumer<String, Throwable> lost;

    /** Whether a content may go into this tank, which then holds it at {@code worth}, given all the input tanks. */
    @FunctionalInterface
    interface Takes {
        boolean test(String content, long worth, Tank tank, List<Tank> inputs);
    }

    TankSide(
            Object machine,
            String kind,
            boolean input,
            Supplier<MachineTanks> tanks,
            java.util.function.Consumer<MachineTanks> keep,
            Takes takes,
            BiConsumer<String, Throwable> lost) {
        this.machine = machine;
        this.kind = kind;
        this.input = input;
        this.tanks = tanks;
        this.keep = keep;
        this.takes = takes;
        this.lost = lost;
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
    public long count(String entry, boolean into, long upTo) {
        long sum = side(tanks.get()).stream()
                .map(Tank::data)
                .filter(data -> entry.equals(data.content()))
                .mapToLong(TankData::amount)
                .sum();
        return Math.min(sum, upTo);
    }

    @Override
    public long move(int slot, long most, Container into) {
        // Each read is a copy, so the one read first still holds what was there.
        MachineTanks before = tanks.get();
        MachineTanks given = tanks.get();
        Tank source = side(given).get(slot);
        TankData held = source.data();
        long offered = Math.min(most, held.amount());
        // Asked first, so a full target costs no writes.
        if (offered < 1 || !(into instanceof Sink sink) || sink.wouldTake(held.content(), offered, held.worth()) < 1) {
            return 0;
        }
        // The source gives first, so a write that fails leaves nothing in two places.
        source.drain(offered);
        keep.accept(given);
        long taken = 0;
        try {
            taken = sink.receive(held.content(), offered, held.worth());
        } finally {
            if (taken < offered) {
                if (taken > 0) {
                    side(before).get(slot).drain(taken);
                }
                try {
                    keep.accept(before);
                } catch (RuntimeException | Error e) {
                    // The source already gave it, and the target has only what it took.
                    lost.accept("lost " + (offered - taken) + " of " + held.content(), e);
                    throw e;
                }
            }
        }
        return taken;
    }

    @Override
    public long receive(String content, long most, long worth) {
        MachineTanks all = tanks.get();
        Tank tank = chosen(all, content, worth);
        long moved = tank == null ? 0 : tank.receive(content, most, worth);
        if (moved > 0) {
            keep.accept(all);
        }
        return moved;
    }

    @Override
    public long wouldTake(String content, long most, long worth) {
        Tank tank = chosen(tanks.get(), content, worth);
        return tank == null ? 0 : tank.wouldTake(content, most, worth);
    }

    /** One tank for each content, so one liquid never fills the tank the next one needs. */
    private Tank chosen(MachineTanks all, String content, long worth) {
        return side(all).stream()
                .filter(each -> content.equals(each.data().content()))
                .findFirst()
                .map(Stream::of)
                .orElseGet(() -> side(all).stream().filter(each -> each.data().content() == null))
                .filter(each -> takes.test(content, each.mixed(worth), each, all.inputs()))
                .findFirst()
                .orElse(null);
    }
}
