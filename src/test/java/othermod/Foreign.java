package othermod;

import net.ofatech.technicalcore.domain.liquid.Sink;
import net.ofatech.technicalcore.domain.pipe.Container;

/** Another mod's tank: outside our package, as a real one is. */
public class Foreign implements Container, Sink {
    private final long reported;
    /** The method that throws, or null. */
    public String breaks;
    /** Run by the method that breaks, in place of its own throw. */
    public Runnable throwing;
    /** Whether it moves or takes before it throws. */
    public boolean after;

    public long offered;
    public long took;
    public int calls;

    private void breakIn(String method) {
        if (method.equals(breaks)) {
            calls++;
            if (throwing != null) {
                throwing.run();
            }
            throw new NoClassDefFoundError("test");
        }
    }

    public Foreign(long reported) {
        this.reported = reported;
    }

    @Override
    public long receive(String content, long most, long worth) {
        offered += most;
        if (after) {
            took += most;
        }
        breakIn("receive");
        return reported;
    }

    @Override
    public long wouldTake(String content, long most, long worth) {
        breakIn("wouldTake");
        return most;
    }

    @Override
    public Object identity() {
        breakIn("identity");
        return this;
    }

    @Override
    public String cargo() {
        breakIn("cargo");
        return net.ofatech.technicalcore.domain.pipe.ContentKind.LIQUIDS;
    }

    @Override
    public int slots() {
        breakIn("slots");
        return breaks == null ? 0 : 1;
    }

    @Override
    public String offered(int slot) {
        breakIn("offered");
        return breaks == null ? null : "test:water";
    }

    @Override
    public long move(int slot, long most, Container into) {
        if (after) {
            took += ((Sink) into).receive("test:water", 100, 10);
        }
        breakIn("move");
        return 0;
    }

    /** Throws from this mod's code. */
    public static void fail(String why) {
        throw new IllegalStateException(why);
    }

    /** Its failing method is its base class's, so its own name is in no frame. */
    public static final class Child extends Base {}

    private static class Base extends Foreign {
        private Base() {
            super(0);
            breaks = "move";
        }
    }
}
