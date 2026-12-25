package net.ofatech.technicalcore.domain.energy;

/** A block that uses, makes or stores the power of the lines it touches. All amounts are joules. */
public interface Device {

    /** @return what it can take right now */
    default long demand() {
        return 0;
    }

    /** @param joules at most its demand */
    default void receive(long joules) {}

    /** @return what it can give right now */
    default long offer() {
        return 0;
    }

    /** @param joules at most its offer */
    default void take(long joules) {}

    /** @return for heat: it takes only above this temperature, and gives only below it */
    default int celsius() {
        return HeatLoad.AIR;
    }

    /** @return for heat: the temperature of what it gives, if that is not the one it takes above */
    default int offerCelsius() {
        return celsius();
    }

    /** @return its state for this step, or null if it is no battery */
    default LineLoad.Battery battery(Step step) {
        return null;
    }

    /** @param joules what the battery gains, or loses if negative */
    default void change(long joules) {}
}
