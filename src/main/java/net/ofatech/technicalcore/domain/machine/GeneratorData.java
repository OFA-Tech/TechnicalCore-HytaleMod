package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * What a generator saves.
 *
 * @param burnMillis burn time left of the fuel that was already used
 * @param energy joules in its buffer
 * @param millijoules the part of the next joule that is already made
 */
public record GeneratorData(long burnMillis, long energy, long millijoules) {

    public GeneratorData {
        if (burnMillis < 0 || energy < 0 || millijoules < 0 || millijoules > 999) {
            throw new DomainException(
                    "Impossible generator: " + burnMillis + " ms, " + energy + " J, " + millijoules + " mJ");
        }
    }
}
