package net.ofatech.technicalcore.application.component;

import net.ofatech.technicalcore.api.TechnicalCoreEvents;
import net.ofatech.technicalcore.domain.ports.command.CommandRegistrar;
import net.ofatech.technicalcore.domain.ports.game.Scheduler;
import net.ofatech.technicalcore.domain.ports.platform.Capabilities;
import net.ofatech.technicalcore.domain.ports.system.Log;

/** What a {@link FeatureModule} receives in its lifecycle hooks. */
public record ModuleContext(
        Capabilities capabilities,
        CommandRegistrar commands,
        TechnicalCoreEvents events,
        Scheduler scheduler,
        Log log) {}
