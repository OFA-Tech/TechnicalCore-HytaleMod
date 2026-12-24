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
