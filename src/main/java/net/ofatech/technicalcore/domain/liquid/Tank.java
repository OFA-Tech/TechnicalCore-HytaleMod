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
        return Math.max(0, capacity - data.litres());
    }

    /** @return whether this liquid may go in, if there is room */
    public boolean accepts(String liquid) {
        return data.liquid() == null || data.liquid().equals(liquid);
    }

    public void fill(String liquid, long litres) {
        Guard.inRange(litres, 1, room(), "litres");
        if (!accepts(liquid)) {
            throw new DomainException("A tank with " + data.liquid() + " cannot take " + liquid);
        }
        data = new TankData(liquid, data.litres() + litres);
    }

    public void drain(long litres) {
        Guard.inRange(litres, 1, data.litres(), "litres");
        data = litres == data.litres() ? TankData.EMPTY : new TankData(data.liquid(), data.litres() - litres);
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
        long litres = Math.min(Math.min(most, data.litres()), to.room());
        if (litres < 1 || !to.accepts(liquid)) {
            return 0;
        }
        to.fill(liquid, litres);
        drain(litres);
        return litres;
    }
}
