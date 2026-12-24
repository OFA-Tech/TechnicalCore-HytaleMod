package net.ofatech.technicalcore.api;

import java.util.function.Consumer;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.domain.event.Subscription;

/**
 * Events of this mod and translated game events, for example {@code PlayerJoined}.
 * Listeners run synchronously on the thread that published the event.
 */
public interface TechnicalCoreEvents {

    /** Listens to {@code type} and its subtypes until the returned subscription is closed. */
    <E extends DomainEvent> Subscription subscribe(Class<E> type, Consumer<? super E> listener);
}
