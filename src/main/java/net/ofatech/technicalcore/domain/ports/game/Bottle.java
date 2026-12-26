package net.ofatech.technicalcore.domain.ports.game;

/** The medicine a player is drinking, where they hold it. */
public interface Bottle {

    /** @return whether one was taken */
    boolean take();

    void giveBack();
}
