package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.model.PlayerInfo;

/** A player disconnected. */
public record PlayerLeft(PlayerInfo player) implements DomainEvent {}
