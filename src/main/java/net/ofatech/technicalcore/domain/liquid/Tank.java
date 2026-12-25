package net.ofatech.technicalcore.domain.liquid;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.pipe.Container;

/** Holds one liquid at a time. It may hold more than its capacity if an admin made tanks smaller; then it only gives. */
public final class Tank implements Container {

    private final String kind;
    private final long capacity;
    private TankData data;

    public Tank(String kind, long capacity, TankData data) {
        this.kind = kind;
        this.capacity = capacity;
        this.data = data;
    }

    public TankData data() {
        return data;
    }

    public long room() {
        return Math.max(0, capacity - data.amount());
    }

    /** @return whether this liquid may go in, if there is room */
    public boolean accepts(String liquid) {
        return data.content() == null || data.content().equals(liquid);
    }

    public void fill(String liquid, long millilitres) {
        fill(liquid, millilitres, 0);
    }

    private void fill(String liquid, long millilitres, long worth) {
        Guard.inRange(millilitres, 1, room(), "millilitres");
        if (!accepts(liquid)) {
            throw new DomainException("A tank with " + data.content() + " cannot take " + liquid);
        }
        data = new TankData(liquid, data.amount() + millilitres, Math.max(data.worth(), worth));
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
    public long move(int slot, long most, Container into) {
        Tank to = (Tank) into;
        String liquid = data.content();
        long millilitres = Math.min(Math.min(most, data.amount()), to.room());
        if (millilitres < 1 || !to.accepts(liquid)) {
            return 0;
        }
        to.fill(liquid, millilitres, data.worth());
        drain(millilitres);
        return millilitres;
    }
}
