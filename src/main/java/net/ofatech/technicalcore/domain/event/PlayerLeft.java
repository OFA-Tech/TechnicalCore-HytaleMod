package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.model.PlayerInfo;

/** A player disconnected. May come more than once for one leave, so a listener must take the second one without harm. */
public record PlayerLeft(PlayerInfo player) implements DomainEvent {}
