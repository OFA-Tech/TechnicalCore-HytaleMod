package net.ofatech.technicalcore.domain.save;

import net.ofatech.technicalcore.domain.result.Result;

/**
 * The outcome of reading saved data.
 *
 * @param saved exactly what was read. If {@code value} is a failure, this must be saved again, so nothing is lost.
 * @param value what it means, or why it cannot be used
 */
public record Loaded<T>(SavedData saved, Result<T> value) {}
