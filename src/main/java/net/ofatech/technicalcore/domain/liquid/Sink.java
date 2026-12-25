package net.ofatech.technicalcore.domain.liquid;

/** What a tank can pour into. */
public interface Sink {
    /**
     * @param worth the energy of one unit
     * @return how much of {@code most} it took
     */
    long receive(String content, long most, long worth);
}
