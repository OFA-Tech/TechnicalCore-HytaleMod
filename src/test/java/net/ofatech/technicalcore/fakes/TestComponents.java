package net.ofatech.technicalcore.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.application.component.FeatureModule;
import net.ofatech.technicalcore.application.component.ModCommand;
import net.ofatech.technicalcore.application.component.ModEventHandler;
import net.ofatech.technicalcore.application.component.ModuleContext;
import net.ofatech.technicalcore.domain.event.PlayerJoined;
import net.ofatech.technicalcore.domain.ports.command.ArgType;
import net.ofatech.technicalcore.domain.ports.command.CommandContext;
import net.ofatech.technicalcore.domain.ports.command.CommandSpec;
import net.ofatech.technicalcore.domain.ports.command.Reply;
import net.ofatech.technicalcore.domain.ports.game.Messenger;
import net.ofatech.technicalcore.domain.ports.mods.ModLookup;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/** One component of each kind that exists only in tests, so the runtime is tested without real features. */
public final class TestComponents {

    private TestComponents() {}

    @AutoService(ModCommand.class)
    public static final class Echo implements ModCommand {

        @Override
        public CommandSpec spec() {
            return CommandSpec.named("echo").arg("text", ArgType.STRING, "Text").permission("echo");
        }

        @Override
        public Result<Reply> execute(CommandContext context) {
            String text = context.string("text");
            return text.isBlank()
                    ? Result.failure(Error.validation("Echo.Empty", "Nothing to say."))
                    : Result.success(Reply.of(text));
        }
    }

    @SuppressWarnings("rawtypes")
    @AutoService(ModEventHandler.class)
    public static final class TellJoined implements ModEventHandler<PlayerJoined> {

        private final Messenger messenger;

        public TellJoined(Messenger messenger) {
            this.messenger = messenger;
        }

        @Override
        public Class<PlayerJoined> eventType() {
            return PlayerJoined.class;
        }

        @Override
        public void handle(PlayerJoined event) {
            messenger.send(event.player().id(), "Joined");
        }
    }

    /** Shut down after {@link Thrower}, because modules stop in the reverse order of their names. */
    @AutoService(FeatureModule.class)
    public static final class Quiet implements FeatureModule {

        private final Log log;

        public Quiet(Log log) {
            this.log = log;
        }

        @Override
        public void shutdown() {
            log.info("Quiet shut down");
        }
    }

    /** Throws from its shutdown what the fake mod list asks for, and nothing otherwise. */
    @AutoService(FeatureModule.class)
    public static final class Thrower implements FeatureModule {

        public static final String LINKAGE = "Test:Shutdown:linkage";
        public static final String STACK = "Test:Shutdown:stack";
        public static final String ASSERTION = "Test:Shutdown:assertion";
        public static final String MEMORY = "Test:Shutdown:memory";

        private final ModLookup mods;

        public Thrower(ModLookup mods) {
            this.mods = mods;
        }

        @Override
        public void shutdown() {
            if (mods.isLoaded(LINKAGE)) {
                throw new NoClassDefFoundError("at/example/Gone");
            }
            if (mods.isLoaded(STACK)) {
                throw new StackOverflowError();
            }
            if (mods.isLoaded(ASSERTION)) {
                throw new AssertionError("gone");
            }
            if (mods.isLoaded(MEMORY)) {
                throw new OutOfMemoryError();
            }
        }
    }

    @AutoService(FeatureModule.class)
    public static final class ShoutModule implements FeatureModule {

        @Override
        public void start(ModuleContext context) {
            context.capabilities()
                    .find(TestModPlatforms.Shout.class)
                    .ifPresent(shout -> context.log().info(shout.of("Started")));
        }
    }
}
