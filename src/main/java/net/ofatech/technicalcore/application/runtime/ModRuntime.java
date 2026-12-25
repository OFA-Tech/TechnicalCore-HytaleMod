package net.ofatech.technicalcore.application.runtime;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.api.TechnicalCoreApiProvider;
import net.ofatech.technicalcore.api.TechnicalCoreEvents;
import net.ofatech.technicalcore.application.component.FeatureModule;
import net.ofatech.technicalcore.application.component.ModCommand;
import net.ofatech.technicalcore.application.component.ModEventHandler;
import net.ofatech.technicalcore.application.component.ModTask;
import net.ofatech.technicalcore.application.component.ModuleContext;
import net.ofatech.technicalcore.application.component.TaskSchedule;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.ports.command.CommandRegistrar;
import net.ofatech.technicalcore.domain.ports.event.EventPublisher;
import net.ofatech.technicalcore.domain.ports.game.Scheduler;
import net.ofatech.technicalcore.domain.ports.game.Scheduler.ScheduledTask;
import net.ofatech.technicalcore.domain.ports.mods.ModLookup;
import net.ofatech.technicalcore.domain.ports.platform.Capabilities;
import net.ofatech.technicalcore.domain.ports.platform.CapabilityBinder;
import net.ofatech.technicalcore.domain.ports.platform.ModPlatform;
import net.ofatech.technicalcore.domain.ports.platform.Platform;
import net.ofatech.technicalcore.domain.ports.system.Clock;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.rule.RuleCalls;

/**
 * Runs the mod: binds the host platform, builds and registers every discovered component, binds
 * other mods' platforms and publishes the API. Plain Java; driven by the plugin entry point.
 */
public final class ModRuntime {

    private final Platform platform;
    private final ComponentIndex index;
    private final Injector injector;
    private final CapabilityRegistry capabilities = new CapabilityRegistry();
    final List<Subscription> subscriptions = new ArrayList<>();
    private final List<FeatureModule> modules = new ArrayList<>();
    final List<ScheduledTask> scheduled = new ArrayList<>();
    private final List<ModTask> shutdownTasks = new ArrayList<>();
    private final List<Runnable> releaseActions = new ArrayList<>();

    private Log log;
    private DomainEventBus bus;
    private ModuleContext context;
    private TechnicalCoreApi api;

    public ModRuntime(Platform platform, ClassLoader classLoader) {
        this.platform = platform;
        this.index = new ComponentIndex(classLoader);
        this.injector = new Injector(index);
    }

    public void setup() {
        platform.bind(injector::bind);
        log = injector.get(Log.class);
        injector.bind(Capabilities.class, capabilities);
        bus = injector.get(DomainEventBus.class);
        injector.bind(EventPublisher.class, bus);
        injector.bind(TechnicalCoreEvents.class, bus);
        context = new ModuleContext(
                capabilities, injector.get(CommandRegistrar.class), bus, injector.get(Scheduler.class), log);
        injector.bind(ModuleContext.class, context);

        List<String> failures = new ArrayList<>();
        CommandRegistrar commands = context.commands();
        each(ModCommand.class, failures, command -> commands.register(command.spec(), command::execute));
        each(eventHandlerType(), failures, handler -> subscriptions.add(subscribe(handler)));
        each(FeatureModule.class, failures, module -> {
            if (module.isEnabled(context)) {
                module.setup(context);
                modules.add(module);
            } else {
                log.info("Module " + module.name() + " is disabled");
            }
        });
        if (!failures.isEmpty()) {
            failures.forEach(failure -> log.warn(failure));
            throw new IllegalStateException(
                    failures.size() + " component(s) could not be set up:\n- " + String.join("\n- ", failures));
        }

        platform.connect(bus);
        api = injector.get(TechnicalCoreApi.class);
        TechnicalCoreApiProvider.register(api);
        log.info("Set up on " + platform.name() + ": " + modules.size() + " module(s), " + subscriptions.size()
                + " event handler(s)");
    }

    public void start() {
        ModLookup mods = injector.get(ModLookup.class);
        for (Class<? extends ModPlatform> type : index.providers(ModPlatform.class)) {
            bindModPlatform(type, mods);
        }
        for (FeatureModule module : modules) {
            guarded("start module " + module.name(), () -> module.start(context));
        }
        Scheduler scheduler = context.scheduler();
        for (Class<? extends ModTask> type : index.providers(ModTask.class)) {
            guarded("schedule task " + type.getSimpleName(), () -> schedule(injector.get(type), scheduler));
        }
    }

    public void shutdown() {
        List<VirtualMachineError> passedOn = new ArrayList<>();
        if (api != null) {
            cleanUp(passedOn, "withdraw the API", () -> TechnicalCoreApiProvider.unregister(api));
            api = null;
        }
        scheduled.forEach(task -> cleanUp(passedOn, "cancel a task", task::cancel));
        scheduled.clear();
        shutdownTasks.forEach(
                task -> cleanUp(passedOn, "run task " + task.getClass().getSimpleName(), task::run));
        shutdownTasks.clear();
        reversed(modules).forEach(module -> cleanUp(passedOn, "shut down module " + module.name(), module::shutdown));
        modules.clear();
        reversed(releaseActions).forEach(action -> cleanUp(passedOn, "release a mod platform", action));
        releaseActions.clear();
        cleanUp(passedOn, "clear capabilities", capabilities::clear);
        subscriptions.forEach(subscription -> cleanUp(passedOn, "close a subscription", subscription::close));
        subscriptions.clear();
        if (bus != null) {
            cleanUp(passedOn, "clear the events", bus::clear);
        }
        if (!passedOn.isEmpty()) {
            VirtualMachineError first = passedOn.getFirst();
            passedOn.stream().filter(later -> later != first).forEach(first::addSuppressed);
            throw first;
        }
    }

    /** Like {@link #guarded}, but what the machine throws is kept until everything else is cleaned up. */
    private void cleanUp(List<VirtualMachineError> passedOn, String action, Runnable work) {
        try {
            guarded(action, work);
        } catch (VirtualMachineError e) {
            passedOn.add(e);
        }
    }

    private <T> void each(Class<T> type, List<String> failures, Consumer<T> action) {
        for (Class<? extends T> implementation : index.providers(type)) {
            try {
                action.accept(injector.get(implementation));
            } catch (RuntimeException e) {
                failures.add(implementation.getName() + ": " + e.getMessage());
                log.error("Could not set up " + implementation.getName(), e);
            }
        }
    }

    private Subscription subscribe(ModEventHandler<?> handler) {
        return subscribeTyped(handler);
    }

    private <E extends DomainEvent> Subscription subscribeTyped(ModEventHandler<E> handler) {
        return bus.subscribe(handler.eventType(), handler::handle);
    }

    private void bindModPlatform(Class<? extends ModPlatform> type, ModLookup mods) {
        ModPlatform descriptor;
        String modId;
        try {
            descriptor = injector.get(type);
            modId = descriptor.modId();
        } catch (LinkageError | RuntimeException e) {
            log.error("Could not create mod platform " + type.getName(), e);
            return;
        }
        if (!mods.isLoaded(modId)) {
            log.debug(modId + " is not installed; " + type.getSimpleName() + " stays inactive");
            return;
        }
        StagedBinding binding = new StagedBinding();
        try {
            descriptor.bind(binding);
            binding.commit();
            log.info("Integrated with " + modId);
        } catch (LinkageError | RuntimeException e) {
            binding.rollback();
            log.error("Integration with " + modId + " failed; it stays inactive", e);
        }
    }

    private void schedule(ModTask task, Scheduler scheduler) {
        Runnable work = repeated("run task " + task.getClass().getSimpleName(), task::run);
        TaskSchedule plan = task.schedule();
        scheduled.add(plan.period()
                .map(period -> scheduler.schedule(plan.initialDelay(), period, work))
                .orElseGet(() -> scheduler.runLater(plan.initialDelay(), work)));
        if (task.runOnShutdown()) {
            shutdownTasks.add(task);
        }
    }

    /** Like {@link #guarded}, but only the first failure is written in full, then at most one line a minute. */
    private Runnable repeated(String action, Runnable work) {
        Clock clock = injector.get(Clock.class);
        AtomicReference<Instant> written = new AtomicReference<>();
        return () -> {
            try {
                work.run();
            } catch (RuntimeException | Error e) {
                RuleCalls.rethrowIfTheMachines(e);
                Instant now = clock.now();
                if (written.get() == null) {
                    log.error("Failed to " + action, e);
                } else if (!now.isBefore(written.get().plus(Duration.ofMinutes(1)))) {
                    log.warn("Still failing to " + action + ": " + e);
                } else {
                    return;
                }
                written.set(now);
            }
        };
    }

    private void guarded(String action, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException | Error e) {
            // Another mod's classes may already be gone: only the machine's own errors end more than this step.
            RuleCalls.rethrowIfTheMachines(e);
            log.error("Failed to " + action, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Class<ModEventHandler<?>> eventHandlerType() {
        return (Class<ModEventHandler<?>>) (Class<?>) ModEventHandler.class;
    }

    private static <T> List<T> reversed(List<T> items) {
        List<T> copy = new ArrayList<>(items);
        Collections.reverse(copy);
        return copy;
    }

    private final class StagedBinding implements CapabilityBinder {

        private final Map<Class<?>, Object> provided = new LinkedHashMap<>();
        private final List<Runnable> releases = new ArrayList<>();

        @Override
        public <T> void provide(Class<T> capability, Supplier<? extends T> factory) {
            provided.put(capability, capability.cast(factory.get()));
        }

        @Override
        public <T> T service(Class<T> type) {
            return injector.get(type);
        }

        @Override
        public void onRelease(Runnable action) {
            releases.add(action);
        }

        void commit() {
            provided.forEach((capability, implementation) -> {
                if (!capabilities.offer(capability, implementation)) {
                    log.warn(capability.getSimpleName() + " is already provided by another mod; keeping the first");
                }
            });
            releaseActions.addAll(releases);
        }

        void rollback() {
            reversed(releases).forEach(action -> guarded("roll back a mod platform", action));
        }
    }
}
