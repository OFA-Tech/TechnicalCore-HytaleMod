package net.ofatech.technicalcore.domain.rotation;

import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * The energy a converter saves.
 *
 * @param energy joules in its buffer
 * @param thousandths the part of the next joule that already arrived
 */
public record ConverterData(long energy, int thousandths) {

    public ConverterData {
        if (energy < 0 || thousandths < 0 || thousandths > 999) {
            throw new DomainException("Impossible converter: " + energy + " J and " + thousandths + " thousandths");
        }
    }
}
