package net.ofatech.technicalcore.fakes;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.domain.ports.platform.CapabilityBinder;
import net.ofatech.technicalcore.domain.ports.platform.ModPlatform;

/** Mod platforms that exist only in tests, discovered through the test component index. */
public final class TestModPlatforms {

    public static final String WORKING = "Test:Working";
    public static final String BROKEN = "Test:Broken";

    private TestModPlatforms() {}

    /** A capability only the working test mod offers. */
    public interface Shout {
        String of(String text);
    }

    @AutoService(ModPlatform.class)
    public static final class Working implements ModPlatform {

        @Override
        public String modId() {
            return WORKING;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            binder.provide(Shout.class, () -> text -> text + "!");
        }
    }

    /** Cannot even name its mod: the class it asks for that is gone. */
    @AutoService(ModPlatform.class)
    public static final class Nameless implements ModPlatform {

        @Override
        public String modId() {
            throw new NoClassDefFoundError("at/example/IdApi");
        }

        @Override
        public void bind(CapabilityBinder binder) {}
    }

    /** Its own class cannot be made: the other mod's API is gone. */
    @AutoService(ModPlatform.class)
    public static final class Unloadable implements ModPlatform {

        private static final Object API = gone();

        private static Object gone() {
            throw new NoClassDefFoundError("at/example/GoneApi");
        }

        @Override
        public String modId() {
            return "Test:Unloadable";
        }

        @Override
        public void bind(CapabilityBinder binder) {}
    }

    @AutoService(ModPlatform.class)
    public static final class Broken implements ModPlatform {

        @Override
        public String modId() {
            return BROKEN;
        }

        @Override
        public void bind(CapabilityBinder binder) {
            throw new NoClassDefFoundError("at/example/MissingApi");
        }
    }
}
