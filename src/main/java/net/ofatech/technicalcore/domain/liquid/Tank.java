package net.ofatech.technicalcore.domain.liquid;

import java.util.function.Predicate;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.pipe.Container;

/** Holds one liquid at a time. It may hold more than its capacity if an admin made tanks smaller; then it only gives. */
public final class Tank implements Container, Sink {

    private final String kind;
    private final long capacity;
    private final Predicate<String> takes;
    private TankData data;

    public Tank(String kind, long capacity, TankData data) {
        this(kind, capacity, data, content -> true);
    }

    /** @param only the only content it takes, or null for any */
    public Tank(String kind, long capacity, TankData data, String only) {
        this(kind, capacity, data, only == null ? content -> true : only::equals);
    }

    /** @param takes which contents may go in */
    public Tank(String kind, long capacity, TankData data, Predicate<String> takes) {
        // Saved data holds no more, so filling a larger tank would fail on every step.
        if (capacity > TankData.MOST) {
            throw new DomainException("No tank holds " + capacity);
        }
        this.takes = takes;
        this.kind = kind;
        this.capacity = capacity;
        this.data = data;
    }

    Tank copy() {
        return new Tank(kind, capacity, data, takes);
    }

    Tank emptied() {
        return new Tank(kind, capacity, TankData.EMPTY, takes);
    }

    public void restore(TankData before) {
        data = before;
    }

    public TankData data() {
        return data;
    }

    public long capacity() {
        return capacity;
    }

    public long room() {
        return Math.max(0, capacity - data.amount());
    }

    /** @return whether this liquid may go in, if there is room */
    public boolean accepts(String liquid) {
        return takes.test(liquid) && (data.content() == null || data.content().equals(liquid));
    }

    public void fill(String liquid, long millilitres) {
        fill(liquid, millilitres, 0);
    }

    public void fill(String liquid, long millilitres, long worth) {
        Guard.inRange(millilitres, 1, room(), "millilitres");
        if (!accepts(liquid)) {
            throw new DomainException("A tank with " + data.content() + " cannot take " + liquid);
        }
        data = new TankData(liquid, data.amount() + millilitres, mixed(worth));
    }

    /**
     * @return what a unit is worth after some of {@code worth} went in: the lower of the two, so that mixing never adds
     *     energy. 0 carries none, and never gets any.
     */
    public long mixed(long worth) {
        return data.amount() == 0 ? worth : Math.min(data.worth(), worth);
    }

    /** Prices the content for this server run before its energy is used. */
    public void price(long now) {
        data = data.priced(now);
    }

    public void drain(long millilitres) {
        Guard.inRange(millilitres, 1, data.amount(), "millilitres");
        data = millilitres == data.amount()
                ? TankData.EMPTY
                : new TankData(data.content(), data.amount() - millilitres, data.worth());
    }

    @Override
    public Object identity() {
        return this;
    }

    @Override
    public String cargo() {
        return kind;
    }

    @Override
    public int slots() {
        return 1;
    }

    @Override
    public String offered(int slot) {
        return data.content();
    }

    @Override
    public long count(String entry, boolean into, long upTo) {
        return entry.equals(data.content()) ? Math.min(data.amount(), upTo) : 0;
    }

    @Override
    public long move(int slot, long most, Container into) {
        long offered = Math.min(most, data.amount());
        long millilitres =
                offered < 1 || !(into instanceof Sink sink) ? 0 : sink.receive(data.content(), offered, data.worth());
        if (millilitres > 0) {
            drain(millilitres);
        }
        return millilitres;
    }

    @Override
    public long wouldTake(String liquid, long most, long worth) {
        return accepts(liquid) ? Math.max(0, Math.min(most, room())) : 0;
    }

    @Override
    public long receive(String liquid, long most, long worth) {
        long millilitres = wouldTake(liquid, most, worth);
        if (millilitres < 1) {
            return 0;
        }
        fill(liquid, millilitres, worth);
        return millilitres;
    }
}
