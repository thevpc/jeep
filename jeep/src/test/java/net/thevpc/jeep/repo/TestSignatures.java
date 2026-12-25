package net.thevpc.jeep.repo;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.*;

public class TestSignatures {
    /** shape of a reflection type, ignoring owner parameters, same notation as JSignatures.Type#toString */
    static String render(Type t) {
        if (t instanceof Class) {
            Class<?> c = (Class<?>) t;
            if (c.isArray()) {
                return render(c.getComponentType()) + "[]";
            }
            return c.getName();
        }
        if (t instanceof ParameterizedType) {
            ParameterizedType p = (ParameterizedType) t;
            StringBuilder sb = new StringBuilder(render(p.getRawType())).append('<');
            Type[] a = p.getActualTypeArguments();
            for (int i = 0; i < a.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(render(a[i]));
            }
            return sb.append('>').toString();
        }
        if (t instanceof TypeVariable) {
            return ((TypeVariable<?>) t).getName();
        }
        if (t instanceof GenericArrayType) {
            return render(((GenericArrayType) t).getGenericComponentType()) + "[]";
        }
        WildcardType w = (WildcardType) t;
        if (w.getLowerBounds().length > 0) {
            return "? super " + render(w.getLowerBounds()[0]);
        }
        Type[] up = w.getUpperBounds();
        if (up.length == 0 || up[0] == Object.class) {
            return "?";
        }
        return "? extends " + render(up[0]);
    }

    @Test
    public void parsesBasicForms() {
        Assertions.assertEquals("java.util.List<? extends java.lang.Number>", JSignatures.parseField("Ljava/util/List<+Ljava/lang/Number;>;").toString());
        Assertions.assertEquals("int[][]", JSignatures.parseField("[[I").toString());
        Assertions.assertEquals("T[]", JSignatures.parseField("[TT;").toString());
        JSignatures.Cls inner = (JSignatures.Cls) JSignatures.parseField("Ljava/util/Map<TK;TV;>.Entry<TK;TV;>;");
        Assertions.assertEquals("java.util.Map$Entry", inner.getBinaryName());
        Assertions.assertEquals("java.util.Map", inner.getOuter().getBinaryName());
        JSignatures.MethodSig m = JSignatures.parseMethod("<T::Ljava/lang/Comparable<-TT;>;>(Ljava/util/List<TT;>;)TT;^Ljava/io/IOException;");
        Assertions.assertEquals(1, m.getTypeParameters().length);
        Assertions.assertNull(m.getTypeParameters()[0].getClassBound());
        Assertions.assertEquals(1, m.getTypeParameters()[0].getInterfaceBounds().length);
        Assertions.assertEquals(1, m.getThrows().length);
        JSignatures.ClassSig c = JSignatures.parseClass("<E:Ljava/lang/Object;>Ljava/util/AbstractList<TE;>;Ljava/util/List<TE;>;");
        Assertions.assertEquals("java.util.AbstractList<E>", c.getSuperclass().toString());
        Assertions.assertEquals(1, c.getInterfaces().length);
        Assertions.assertEquals("void", JSignatures.parseMethod("()V").getReturnType().toString());
    }

    @Test
    public void rejectsGarbage() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> JSignatures.parseField("Ljava/util/List"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JSignatures.parseField("Q"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JSignatures.parseMethod("(I"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> JSignatures.parseField("II"));
    }

    @Test
    public void agreesWithReflectionOnGenerics() throws IOException {
        Class<?>[] sample = {
                java.util.ArrayList.class, java.util.HashMap.class, java.util.concurrent.ConcurrentHashMap.class,
                java.util.Optional.class, java.util.stream.Stream.class, java.util.Collections.class,
                java.util.Map.Entry.class, java.util.function.Function.class, java.lang.Enum.class,
                java.util.stream.Collectors.class, java.util.Comparator.class, java.lang.Class.class
        };
        int checked = 0;
        for (Class<?> c : sample) {
            JClassInfo info = JClassFileReader.read(TestClassFileReader.bytesOf(c));
            if (info.getSignature() != null) {
                JSignatures.ClassSig cs = JSignatures.parseClass(info.getSignature());
                Assertions.assertEquals(c.getTypeParameters().length, cs.getTypeParameters().length, c.getName());
                if (c.getGenericSuperclass() != null) {
                    Assertions.assertEquals(render(c.getGenericSuperclass()), cs.getSuperclass().toString(), c.getName());
                }
                Type[] gi = c.getGenericInterfaces();
                Assertions.assertEquals(gi.length, cs.getInterfaces().length, c.getName());
                for (int i = 0; i < gi.length; i++) {
                    Assertions.assertEquals(render(gi[i]), cs.getInterfaces()[i].toString(), c.getName());
                }
            }
            for (JMethodInfo mi : info.getMethods()) {
                if (mi.getSignature() == null || mi.getName().startsWith("<")) {
                    continue;
                }
                JSignatures.MethodSig ms = JSignatures.parseMethod(mi.getSignature());
                Method found = null;
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals(mi.getName()) && TestClassFileReader.desc(m.getParameterTypes(), m.getReturnType()).equals(mi.getDescriptor())) {
                        found = m;
                    }
                }
                Assertions.assertNotNull(found, c.getName() + "." + mi);
                Type[] gp = found.getGenericParameterTypes();
                if (gp.length == ms.getParameters().length) {
                    for (int i = 0; i < gp.length; i++) {
                        Assertions.assertEquals(render(gp[i]), ms.getParameters()[i].toString(), c.getName() + "." + mi);
                    }
                }
                Assertions.assertEquals(render(found.getGenericReturnType()), ms.getReturnType().toString(), c.getName() + "." + mi);
                Assertions.assertEquals(found.getTypeParameters().length, ms.getTypeParameters().length, c.getName() + "." + mi);
                checked++;
            }
            for (JFieldInfo fi : info.getFields()) {
                if (fi.getSignature() != null) {
                    Field f = null;
                    try {
                        f = c.getDeclaredField(fi.getName());
                    } catch (NoSuchFieldException e) {
                        Assertions.fail(e);
                    }
                    Assertions.assertEquals(render(f.getGenericType()), JSignatures.parseField(fi.getSignature()).toString(), c.getName() + "." + fi);
                    checked++;
                }
            }
        }
        Assertions.assertTrue(checked > 300, "checked " + checked);
    }
}
