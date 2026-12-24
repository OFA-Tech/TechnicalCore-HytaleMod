package net.ofatech.technicalcore.domain.liquid;

/**
 * What a tank shows.
 *
 * @param liquid id of the liquid, or null if the tank is empty. The mod that adds it may be gone.
 */
public record Contents(String liquid, long millilitres, long capacity) {}
