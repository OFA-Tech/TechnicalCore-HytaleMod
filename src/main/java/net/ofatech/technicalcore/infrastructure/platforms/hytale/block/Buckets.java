package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.liquid.Bucket;

/** Hytale's buckets. Its names for liquids are translated here and never saved. */
final class Buckets {

    private static final List<String> ITEMS = List.of("Container_Bucket", "Deco_Bucket");
    /** Liquid by the state of a full bucket. */
    private static final Map<String, String> LIQUIDS = Map.of("Filled_Water", "controlcore:water");

    private Buckets() {}

    /** @return the buckets this server has */
    static List<Bucket> all() {
        return ITEMS.stream().flatMap(Buckets::of).toList();
    }

    /** @return the liquid in a full bucket, or the item itself */
    static String liquidIn(String item) {
        return all().stream()
                .filter(bucket -> bucket.full().equals(item))
                .map(Bucket::liquid)
                .findFirst()
                .orElse(item);
    }

    private static Stream<Bucket> of(String empty) {
        Item item = Item.getAssetMap().getAsset(empty);
        return item == null
                ? Stream.empty()
                : LIQUIDS.entrySet().stream()
                        .filter(liquid -> item.getItemIdForState(liquid.getKey()) != null)
                        .map(liquid -> new Bucket(empty, item.getItemIdForState(liquid.getKey()), liquid.getValue()));
    }
}
