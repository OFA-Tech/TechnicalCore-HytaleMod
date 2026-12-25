package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * One of the four ways to name items.
 *
 * @param name the item id, the material id, the tag as {@code Family=Seeds}, or the resource type id
 * @param form the form of a material, such as {@code bar}; empty for the other ways
 */
public record ItemMatch(By by, String name, String form) {

    /** From the most exact way to the least. */
    public enum By {
        ITEM,
        MATERIAL,
        TAG,
        RESOURCE_TYPE
    }

    /** What the game knows about one item. */
    public interface Subject {

        String item();

        /** @return whether ControlCore lists the item as this material in this form */
        boolean isMaterial(String materialId, String form);

        boolean hasTag(String key, String value);

        boolean hasResourceType(String id);
    }

    public ItemMatch {
        Guard.notNull(by, "by");
        Guard.notBlank(name, "name");
        Guard.notNull(form, "form");
        if (by == By.MATERIAL) {
            Guard.notBlank(form, "form");
        }
        if (by == By.TAG) {
            int split = name.indexOf('=');
            Guard.inRange(split, 1, name.length() - 2, "the place of = in a tag");
        }
    }

    public static ItemMatch item(String id) {
        return new ItemMatch(By.ITEM, id, "");
    }

    public static ItemMatch material(String materialId, String form) {
        return new ItemMatch(By.MATERIAL, materialId, form);
    }

    public static ItemMatch tag(String tag) {
        return new ItemMatch(By.TAG, tag, "");
    }

    public static ItemMatch resourceType(String id) {
        return new ItemMatch(By.RESOURCE_TYPE, id, "");
    }

    public boolean matches(Subject subject) {
        return switch (by) {
            case ITEM -> subject.item().equals(name);
            case MATERIAL -> subject.isMaterial(name, form);
            case TAG -> {
                int split = name.indexOf('=');
                yield subject.hasTag(name.substring(0, split), name.substring(split + 1));
            }
            case RESOURCE_TYPE -> subject.hasResourceType(name);
        };
    }
}
