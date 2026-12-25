package net.ofatech.technicalcore.domain.liquid;

/**
 * What a tank holds.
 *
 * @param kind id of the content kind
 * @param content id of what is in it, or null if it is empty
 * @param amount how much, counted as the kind counts
 * @param capacity how much it can hold
 * @param unit what screens write after an amount
 * @param perUnit how many counted units make one shown unit
 */
public record Contents(String kind, String content, long amount, long capacity, String unit, long perUnit) {

    /** @return the amount in shown units with one decimal, never rounded up, and never "0" while something is inside */
    public static String shown(long amount, long perUnit) {
        long tenths = amount * 10 / perUnit;
        if (tenths == 0 && amount > 0) {
            tenths = 1;
        }
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }
}
