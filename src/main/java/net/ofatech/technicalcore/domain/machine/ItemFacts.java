package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What an item says about itself, as plain data.
 *
 * @param material asked only when something names a material
 */
public record ItemFacts(
        String item, Supplier<Optional<Material>> material, Map<String, String[]> tags, List<String> resourceTypes)
        implements ItemMatch.Subject {

    public record Material(String id, String form) {}

    @Override
    public boolean isMaterial(String materialId, String form) {
        return material.get()
                .filter(found ->
                        found.id().equalsIgnoreCase(materialId) && found.form().equalsIgnoreCase(form))
                .isPresent();
    }

    @Override
    public boolean hasTag(String key, String value) {
        String[] values = tags.get(key);
        return values != null && List.of(values).contains(value);
    }

    @Override
    public boolean hasResourceType(String id) {
        return resourceTypes.contains(id);
    }
}
