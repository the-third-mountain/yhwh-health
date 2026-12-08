package com.thedynamiclinker.yhwh.health;

import android.content.SharedPreferences;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class MemoryPreferences {
    static SharedPreferences create(Map<String, Object> values) {
        return fake(SharedPreferences.class, (proxy, method, args) -> switch (method.getName()) {
            case "contains" -> values.containsKey(args[0]);
            case "getAll" -> new HashMap<>(values);
            case "getBoolean", "getInt", "getLong", "getString" -> values.getOrDefault(args[0], args[1]);
            case "edit" -> fake(SharedPreferences.Editor.class, new MemoryEditor(values));
            default -> throw new AssertionError(method.getName());
        });
    }

    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
    }

    private static final class MemoryEditor implements InvocationHandler {
        private final Map<String, Object> values;
        private final Map<String, Object> writes = new HashMap<>();
        private final Set<String> removals = new HashSet<>();

        MemoryEditor(Map<String, Object> values) { this.values = values; }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "putBoolean", "putInt", "putLong", "putString" -> writes.put((String) args[0], args[1]);
                case "remove" -> removals.add((String) args[0]);
                case "apply" -> {
                    removals.forEach(values::remove);
                    values.putAll(writes);
                    return null;
                }
                default -> throw new AssertionError(method.getName());
            }
            return proxy;
        }
    }
}
