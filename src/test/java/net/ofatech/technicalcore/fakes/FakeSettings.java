package net.ofatech.technicalcore.fakes;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.ofatech.controlcore.api.Setting;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.result.Result;

/** Registers settings and reads them. Everything else of ControlCore's settings does nothing. */
public final class FakeSettings {

    /** What an admin set, by setting id, for example {@code technicalcore:generator-watts}. */
    public final Map<String, Object> values = new HashMap<>();

    public final Map<String, SettingDefinition<?>> registered = new LinkedHashMap<>();
    public final SettingsApi api = proxy(SettingsApi.class, (self, method, args) -> {
        if (!method.getName().equals("register")) {
            return null;
        }
        SettingDefinition<?> definition = (SettingDefinition<?>) args[0];
        String id = definition.id().toString();
        registered.put(id, definition);
        return Result.success(
                proxy(Setting.class, (setting, called, with) -> values.getOrDefault(id, definition.defaultValue())));
    });

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }
}
