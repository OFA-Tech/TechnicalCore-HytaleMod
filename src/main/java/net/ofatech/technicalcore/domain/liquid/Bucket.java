package net.ofatech.technicalcore.domain.liquid;

/**
 * An item that holds one liquid.
 *
 * @param empty item id of the empty bucket
 * @param full item id of the full bucket
 * @param liquid id of the liquid in the full bucket
 */
public record Bucket(String empty, String full, String liquid) {

    public static final long MILLILITRES = 1_000_000;
}
