package net.thevpc.jeep.impl.types.host;

import net.thevpc.jeep.*;
import net.thevpc.jeep.core.JStaticObject;
import net.thevpc.jeep.impl.types.DefaultJType;
import net.thevpc.jeep.repo.JDescriptors;
import net.thevpc.jeep.util.JeepPlatformUtils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Run-time access to members of types that were described from class files. Declarations never
 * need a loaded class; only invoking, reading or writing does, and the class is then loaded
 * lazily through the host class loader of the {@link JTypes}.
 */
final class HostBridge {
    private HostBridge() {
    }

    static Class<?> load(JTypes types, String binaryName) {
        try {
            ClassLoader cl = types.hostClassLoader();
            return cl == null ? Class.forName(binaryName) : Class.forName(binaryName, false, cl);
        } catch (ClassNotFoundException | LinkageError e) {
            throw new IllegalStateException("class " + binaryName + " is known from its class file but cannot be loaded to run: " + e, e);
        }
    }

    static Method findMethod(Class<?> c, String name, String descriptor) {
        for (Method m : c.getDeclaredMethods()) {
            if (m.getName().equals(name) && JDescriptors.of(m).equals(descriptor)) {
                return m;
            }
        }
        throw new IllegalStateException("no method " + c.getName() + "." + name + descriptor);
    }

    static Constructor<?> findConstructor(Class<?> c, String descriptor) {
        for (Constructor<?> m : c.getDeclaredConstructors()) {
            if (JDescriptors.of(m).equals(descriptor)) {
                return m;
            }
        }
        throw new IllegalStateException("no constructor " + c.getName() + descriptor);
    }

    private static Object[] evaluate(JInvokeContext context) {
        JEvaluable[] rargs = context.getArguments();
        Object[] eargs = new Object[rargs.length];
        for (int i = 0; i < eargs.length; i++) {
            eargs[i] = rargs[i].evaluate(context);
        }
        return eargs;
    }

    private static RuntimeException unwrap(InvocationTargetException e) {
        Throwable c = e.getCause();
        if (c instanceof RuntimeException) {
            return (RuntimeException) c;
        }
        return new RuntimeException(c);
    }

    static JInvoke method(final JTypes types, final String owner, final String name, final String descriptor) {
        return new JInvoke() {
            private volatile Method method;

            @Override
            public Object invoke(JInvokeContext context) {
                try {
                    Method m = method;
                    if (m == null) {
                        m = findMethod(load(types, owner), name, descriptor);
                        JeepPlatformUtils.setAccessibleWorkaround(m);
                        method = m;
                    }
                    return m.invoke(context.getInstance(), evaluate(context));
                } catch (IllegalAccessException ex) {
                    throw new IllegalArgumentException(ex);
                } catch (InvocationTargetException e) {
                    throw unwrap(e);
                }
            }
        };
    }

    static JInvoke constructor(final JTypes types, final String owner, final String descriptor) {
        return new JInvoke() {
            private volatile Constructor<?> constructor;

            @Override
            public Object invoke(JInvokeContext context) {
                try {
                    Constructor<?> k = constructor;
                    if (k == null) {
                        k = findConstructor(load(types, owner), descriptor);
                        JeepPlatformUtils.setAccessibleWorkaround(k);
                        constructor = k;
                    }
                    return k.newInstance(evaluate(context));
                } catch (IllegalAccessException | InstantiationException ex) {
                    throw new IllegalArgumentException(ex);
                } catch (InvocationTargetException e) {
                    throw unwrap(e);
                }
            }
        };
    }

    private static Field findField(Class<?> c, String name) {
        try {
            Field f = c.getDeclaredField(name);
            JeepPlatformUtils.setAccessibleWorkaround(f);
            return f;
        } catch (NoSuchFieldException e) {
            throw new IllegalArgumentException("Field not found " + c.getName() + "." + name);
        }
    }

    static JRawField.Getter getter(final JTypes types, final String owner, final String name, final Object constant) {
        return new JRawField.Getter() {
            @Override
            public Object get(JRawField field, Object instance) {
                if (constant != null) {
                    return constant;
                }
                try {
                    return findField(load(types, owner), name).get(instance);
                } catch (IllegalAccessException e) {
                    throw new IllegalArgumentException(e);
                }
            }
        };
    }

    static JRawField.Setter setter(final JTypes types, final String owner, final String name) {
        return new JRawField.Setter() {
            @Override
            public void set(JRawField field, Object instance, Object value) {
                try {
                    findField(load(types, owner), name).set(instance, value);
                } catch (IllegalAccessException e) {
                    throw new IllegalArgumentException(e);
                }
            }
        };
    }

    static JStaticObject staticObject(final JTypes types, final DefaultJType type, final String owner, final java.util.Map<String, Object> constants) {
        return new JStaticObject() {
            @Override
            public JType type() {
                return type;
            }

            @Override
            public Object get(String name) {
                Object k = constants.get(name);
                if (k != null) {
                    return k;
                }
                try {
                    return findField(load(types, owner), name).get(null);
                } catch (IllegalAccessException e) {
                    throw new IllegalArgumentException("Field not accessible " + owner + "." + name);
                }
            }

            @Override
            public void set(String name, Object o) {
                try {
                    findField(load(types, owner), name).set(null, o);
                } catch (IllegalAccessException e) {
                    throw new IllegalArgumentException("Field not accessible " + owner + "." + name);
                }
            }
        };
    }
}
