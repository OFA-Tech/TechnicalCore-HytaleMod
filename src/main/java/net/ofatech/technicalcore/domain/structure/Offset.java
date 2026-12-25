package net.ofatech.technicalcore.domain.structure;

/**
 * A place seen from the main block, by somebody who stands in front of it and looks at it.
 *
 * @param right blocks to their right
 * @param up blocks above
 * @param back blocks away from them
 */
public record Offset(int right, int up, int back) {}
