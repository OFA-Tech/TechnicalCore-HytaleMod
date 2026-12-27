package net.ofatech.technicalcore.application.machine;

import java.util.Optional;
import net.ofatech.technicalcore.application.addon.AddonLists.Sunlight;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.rule.BlockView;

/** The world as one call of addon code sees it. Kept for later, or used from another thread, it must not answer. */
final class CallSurroundings implements Surroundings {

    private final Surroundings of;
    private final Sunlight sun;
    private final Thread during = Thread.currentThread();
    private volatile boolean over;

    CallSurroundings(Surroundings of, Sunlight sun) {
        this.of = of;
        this.sun = sun;
    }

    static void end(BlockView view) {
        if (view.around() instanceof CallSurroundings around) {
            around.over = true;
        }
    }

    private Surroundings open() {
        if (over || Thread.currentThread() != during) {
            throw new IllegalStateException("around() works only during the call it was given to");
        }
        return of;
    }

    @Override
    public int daylight() {
        Surroundings around = open();
        return sun.alwaysDay() ? 1_000 : around.daylight();
    }

    @Override
    public int sunlight() {
        return (int) Math.min(1_000, Math.round(daylight() * sun.strength()));
    }

    @Override
    public boolean openSky() {
        return open().openSky();
    }

    @Override
    public int height() {
        return open().height();
    }

    @Override
    public Optional<Liquid> liquid(Face face) {
        return open().liquid(face);
    }

    @Override
    public Optional<String> block(Face face) {
        return open().block(face);
    }
}
