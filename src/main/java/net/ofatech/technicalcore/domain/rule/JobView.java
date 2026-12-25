package net.ofatech.technicalcore.domain.rule;

import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;

/**
 * A job whose work is done.
 *
 * @param ingredients how many of which item it took
 * @param results how many of which item it gives, after its chances were rolled
 * @param used what it took from the input tanks
 * @param made what it pours
 * @param joules what it cost
 */
public record JobView(
        Map<String, Integer> ingredients,
        Map<String, Integer> results,
        List<ContentAmount> used,
        List<ContentAmount> made,
        long joules) {}
