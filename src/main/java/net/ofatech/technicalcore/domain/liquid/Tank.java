package net.ofatech.technicalcore.domain.liquid;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.pipe.Cargo;
import net.ofatech.technicalcore.domain.pipe.Container;

/** Holds one liquid at a time. It may hold more than its capacity if an admin made tanks smaller; then it only gives. */
public final class Tank implements Container {

    private final long capacity;
    private TankData data;

    public Tank(long capacity, TankData data) {
        this.capacity = capacity;
        this.data = data;
    }

    public TankData data() {
        return data;
    }

    public long room() {
        return Math.max(0, capacity - data.millilitres());
    }

    /** @return whether this liquid may go in, if there is room */
    public boolean accepts(String liquid) {
        return data.liquid() == null || data.liquid().equals(liquid);
    }

    public void fill(String liquid, long millilitres) {
        Guard.inRange(millilitres, 1, room(), "millilitres");
        if (!accepts(liquid)) {
            throw new DomainException("A tank with " + data.liquid() + " cannot take " + liquid);
        }
        data = new TankData(liquid, data.millilitres() + millilitres);
    }

    public void drain(long millilitres) {
        Guard.inRange(millilitres, 1, data.millilitres(), "millilitres");
        data = millilitres == data.millilitres()
                ? TankData.EMPTY
                : new TankData(data.liquid(), data.millilitres() - millilitres);
    }

    @Override
    public Object identity() {
        return this;
    }

    @Override
    public Cargo cargo() {
        return Cargo.LIQUIDS;
    }

    @Override
    public int slots() {
        return 1;
    }

    @Override
    public String offered(int slot) {
        return data.liquid();
    }

    @Override
    public long move(int slot, long most, Container into) {
        Tank to = (Tank) into;
        String liquid = data.liquid();
        long millilitres = Math.min(Math.min(most, data.millilitres()), to.room());
        if (millilitres < 1 || !to.accepts(liquid)) {
            return 0;
        }
        to.fill(liquid, millilitres);
        drain(millilitres);
        return millilitres;
    }
}
