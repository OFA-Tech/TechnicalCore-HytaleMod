package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * The energy a converter saves.
 *
 * @param energy joules in its buffer
 * @param tenths the part of the next joule that already arrived
 */
public record ConverterData(long energy, int tenths) {

    public ConverterData {
        if (energy < 0 || tenths < 0 || tenths > 9) {
            throw new DomainException("Impossible converter: " + energy + " J and " + tenths + " tenths");
        }
    }
}
