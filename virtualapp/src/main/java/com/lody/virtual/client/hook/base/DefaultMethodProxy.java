package com.lody.virtual.client.hook.base;

import com.lody.virtual.helper.compat.ParceledListSliceCompat;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fallback proxy for framework binder interfaces.
 *
 * <p>Guest apps run inside CalcVault's process, so unhooked binder calls would reach the real
 * system services and expose the host device's state (other launchers, other users, widgets...)
 * or fail with permission errors. For any AIDL method that does not have a dedicated
 * {@link MethodProxy}, this fallback returns a type-aware empty/neutral value instead of
 * forwarding to the host service.
 *
 * <p>It intentionally never invokes the wrapped interface. Dedicated proxies remain responsible
 * for the methods whose behaviour matters (for example listing virtual launcher activities).
 */
public class DefaultMethodProxy extends MethodProxy {

    @Override
    public String getMethodName() {
        // Empty names are ignored by addMethodProxy; this proxy is installed as a fallback.
        return "";
    }

    @Override
    public Object call(Object who, Method method, Object... args) throws Throwable {
        if (method != null && method.getDeclaringClass() == Object.class) {
            String name = method.getName();
            if ("equals".equals(name)) {
                return args != null && args.length == 1 && args[0] == who;
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(who);
            }
            if ("toString".equals(name)) {
                return getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(who));
            }
        }
        return defaultValue(method != null ? method.getReturnType() : null);
    }

    /**
     * Returns a safe default value for the given AIDL return type.
     */
    public static Object defaultValue(Class<?> type) {
        if (type == null || type == void.class) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0f;
        }
        if (type == double.class) {
            return 0d;
        }
        if (type.isArray()) {
            return Array.newInstance(type.getComponentType(), 0);
        }
        String name = type.getName();
        if ("android.content.pm.ParceledListSlice".equals(name)) {
            try {
                return ParceledListSliceCompat.create(new ArrayList<>());
            } catch (Throwable ignored) {
                return null;
            }
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (Map.class.isAssignableFrom(type)) {
            return new HashMap<>();
        }
        if (Set.class.isAssignableFrom(type)) {
            return new HashSet<>();
        }
        return null;
    }
}
