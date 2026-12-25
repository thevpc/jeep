package net.thevpc.jeep.repo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * JVM descriptors of reflection objects, to match class-file members with loaded ones.
 */
public final class JDescriptors {
    private JDescriptors() {
    }

    public static String of(Class<?> c) {
        if (c.isPrimitive()) {
            if (c == int.class) return "I";
            if (c == long.class) return "J";
            if (c == boolean.class) return "Z";
            if (c == byte.class) return "B";
            if (c == char.class) return "C";
            if (c == short.class) return "S";
            if (c == float.class) return "F";
            if (c == double.class) return "D";
            return "V";
        }
        if (c.isArray()) {
            return "[" + of(c.getComponentType());
        }
        return "L" + c.getName().replace('.', '/') + ";";
    }

    public static String of(Class<?>[] params, Class<?> returnType) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : params) {
            sb.append(of(p));
        }
        return sb.append(')').append(of(returnType)).toString();
    }

    public static String of(Method m) {
        return of(m.getParameterTypes(), m.getReturnType());
    }

    public static String of(Constructor<?> c) {
        return of(c.getParameterTypes(), void.class);
    }
}
