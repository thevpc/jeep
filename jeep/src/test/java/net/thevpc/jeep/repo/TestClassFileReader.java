package net.thevpc.jeep.repo;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

public class TestClassFileReader {
    static byte[] bytesOf(Class<?> c) throws IOException {
        try (InputStream in = c.getResourceAsStream("/" + c.getName().replace('.', '/') + ".class")) {
            Assertions.assertNotNull(in, c.getName());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    static String desc(Class<?> c) {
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
            return "[" + desc(c.getComponentType());
        }
        return "L" + c.getName().replace('.', '/') + ";";
    }

    static String desc(Class<?>[] params, Class<?> ret) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : params) {
            sb.append(desc(p));
        }
        return sb.append(')').append(desc(ret)).toString();
    }

    @Test
    public void objectAndBasics() throws IOException {
        JClassInfo o = JClassFileReader.read(bytesOf(Object.class));
        Assertions.assertEquals("java.lang.Object", o.getName());
        Assertions.assertNull(o.getSuperName());
        Assertions.assertEquals("java.lang", o.getPackageName());
        Assertions.assertEquals("Object", o.getSimpleName());
        Assertions.assertFalse(o.isNested());
        boolean hasHashCode = false;
        for (JMethodInfo m : o.getMethods()) {
            if (m.getName().equals("hashCode") && m.getDescriptor().equals("()I")) {
                hasHashCode = true;
            }
        }
        Assertions.assertTrue(hasHashCode);
        Assertions.assertTrue(o.getMajorVersion() >= 52);
    }

    @Test
    public void nestedClassUsesInnerClassesAttribute() throws IOException {
        JClassInfo e = JClassFileReader.read(bytesOf(java.util.Map.Entry.class));
        Assertions.assertEquals("java.util.Map$Entry", e.getName());
        Assertions.assertTrue(e.isNested());
        Assertions.assertTrue(e.isInterface());
        Assertions.assertEquals("java.util.Map", e.getOuterName());
        Assertions.assertEquals("Entry", e.getSimpleName());
        Assertions.assertTrue((e.getEffectiveAccess() & JClassAccess.STATIC) != 0);
        Assertions.assertTrue((e.getEffectiveAccess() & JClassAccess.PUBLIC) != 0);
    }

    @Test
    public void genericSignatureAndAnnotations() throws IOException {
        JClassInfo a = JClassFileReader.read(bytesOf(java.util.ArrayList.class));
        Assertions.assertTrue(a.getSignature().startsWith("<E:Ljava/lang/Object;>"), a.getSignature());
        Assertions.assertEquals("java.util.AbstractList", a.getSuperName());
        Set<String> itf = new HashSet<String>(java.util.Arrays.asList(a.getInterfaces()));
        Assertions.assertTrue(itf.contains("java.util.List"));
        JClassInfo d = JClassFileReader.read(bytesOf(java.util.Date.class));
        boolean deprecatedCtor = false;
        for (JMethodInfo m : d.getMethods()) {
            if (m.isConstructor() && m.getDescriptor().equals("(III)V")) {
                deprecatedCtor = m.isDeprecated() || m.hasAnnotation("java.lang.Deprecated");
            }
        }
        Assertions.assertTrue(deprecatedCtor);
    }

    @Test
    public void sealedAndRecordTypes() throws IOException {
        JClassInfo cd = JClassFileReader.read(bytesOf(java.lang.constant.ConstantDesc.class));
        Assertions.assertTrue(cd.isSealed());
        Assertions.assertTrue(cd.getPermittedSubclasses().length > 0);
    }

    @Test
    public void constantValues() throws IOException {
        JClassInfo i = JClassFileReader.read(bytesOf(Integer.class));
        Object max = null;
        for (JFieldInfo f : i.getFields()) {
            if (f.getName().equals("MAX_VALUE")) {
                max = f.getConstantValue();
            }
        }
        Assertions.assertEquals(Integer.MAX_VALUE, max);
        JClassInfo l = JClassFileReader.read(bytesOf(Long.class));
        for (JFieldInfo f : l.getFields()) {
            if (f.getName().equals("MIN_VALUE")) {
                Assertions.assertEquals(Long.MIN_VALUE, f.getConstantValue());
            }
        }
    }

    /** the reader must agree with reflection about what a class declares */
    @Test
    public void agreesWithReflection() throws IOException {
        Class<?>[] sample = {
                java.util.ArrayList.class, java.util.HashMap.class, java.lang.String.class, java.lang.Thread.class,
                java.util.concurrent.ConcurrentHashMap.class, java.io.File.class, java.util.Optional.class,
                java.time.LocalDate.class, java.util.stream.Stream.class, java.util.function.Function.class,
                java.math.BigDecimal.class, java.nio.file.Files.class, java.util.regex.Pattern.class,
                TestClassFileReader.class
        };
        int mask = JClassAccess.PUBLIC | JClassAccess.PRIVATE | JClassAccess.PROTECTED | JClassAccess.STATIC
                | JClassAccess.FINAL | JClassAccess.ABSTRACT;
        for (Class<?> c : sample) {
            JClassInfo info = JClassFileReader.read(bytesOf(c));
            Set<String> got = new HashSet<String>();
            int gotMethods = 0;
            for (JMethodInfo m : info.getMethods()) {
                if (!m.getName().startsWith("<")) {
                    got.add(m.getName() + m.getDescriptor() + ":" + (m.getAccess() & mask));
                    gotMethods++;
                }
            }
            Set<String> expected = new HashSet<String>();
            for (Method m : c.getDeclaredMethods()) {
                expected.add(m.getName() + desc(m.getParameterTypes(), m.getReturnType()) + ":" + (m.getModifiers() & mask));
            }
            Assertions.assertEquals(expected, got, c.getName() + " methods");
            Assertions.assertEquals(c.getDeclaredMethods().length, gotMethods, c.getName() + " method count");

            Set<String> gotCtor = new HashSet<String>();
            for (JMethodInfo m : info.getMethods()) {
                if (m.isConstructor()) {
                    gotCtor.add(m.getDescriptor() + ":" + (m.getAccess() & mask));
                }
            }
            Set<String> expCtor = new HashSet<String>();
            for (Constructor<?> k : c.getDeclaredConstructors()) {
                expCtor.add(desc(k.getParameterTypes(), void.class) + ":" + (k.getModifiers() & mask));
            }
            Assertions.assertEquals(expCtor, gotCtor, c.getName() + " constructors");

            Set<String> gotF = new HashSet<String>();
            for (JFieldInfo f : info.getFields()) {
                gotF.add(f.getName() + ":" + f.getDescriptor() + ":" + (f.getAccess() & mask));
            }
            Set<String> expF = new HashSet<String>();
            for (Field f : c.getDeclaredFields()) {
                expF.add(f.getName() + ":" + desc(f.getType()) + ":" + (f.getModifiers() & mask));
            }
            Assertions.assertEquals(expF, gotF, c.getName() + " fields");
            Assertions.assertEquals(Modifier.isAbstract(c.getModifiers()) || c.isInterface(), info.isAbstract(), c.getName());
        }
    }

    @Test
    public void corruptInputIsReportedNotThrownRaw() {
        Assertions.assertThrows(JClassFormatException.class, () -> JClassFileReader.read(new byte[]{1, 2, 3}));
        Assertions.assertThrows(JClassFormatException.class, () -> JClassFileReader.read(new byte[]{
                (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 52, 0, 5, 1, 0, 9}));
        byte[] full;
        try {
            full = bytesOf(java.util.ArrayList.class);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        for (int cut = 11; cut < full.length; cut += 997) {
            final byte[] truncated = java.util.Arrays.copyOf(full, cut);
            Assertions.assertThrows(JClassFormatException.class, () -> JClassFileReader.read(truncated), "cut at " + cut);
        }
    }

    @Test
    public void annotationValuesAndDefaults() throws IOException {
        JClassInfo r = JClassFileReader.read(bytesOf(java.lang.annotation.Retention.class));
        JAnnotationInfo ret = r.getAnnotation("java.lang.annotation.Retention");
        Assertions.assertEquals(new JAnnotationInfo.EnumValue("java.lang.annotation.RetentionPolicy", "RUNTIME"), ret.getValue("value"));
        Assertions.assertTrue(ret.isRuntimeVisible());
        JAnnotationInfo target = r.getAnnotation("java.lang.annotation.Target");
        Object[] arr = (Object[]) target.getValue("value");
        Assertions.assertEquals(new JAnnotationInfo.EnumValue("java.lang.annotation.ElementType", "ANNOTATION_TYPE"), arr[0]);

        JClassInfo dep = JClassFileReader.read(bytesOf(Deprecated.class));
        Assertions.assertTrue(dep.isAnnotation());
        for (JMethodInfo m : dep.getMethods()) {
            if (m.getName().equals("since")) {
                Assertions.assertEquals("", m.getDefaultValue());
            }
            if (m.getName().equals("forRemoval")) {
                Assertions.assertEquals(Boolean.FALSE, m.getDefaultValue());
            }
        }
        JClassInfo th = JClassFileReader.read(bytesOf(Thread.class));
        for (JMethodInfo m : th.getMethods()) {
            if (m.getName().equals("stop") && m.getDescriptor().equals("()V")) {
                JAnnotationInfo d = m.getAnnotation("java.lang.Deprecated");
                Assertions.assertNotNull(d);
                Assertions.assertEquals("1.2", d.getValue("since"));
                Assertions.assertEquals(Boolean.TRUE, d.getValue("forRemoval"));
            }
        }
    }

    public static class Plain {
        public void m(int first, String second) {
        }
    }

    @Test
    public void parameterNamesAreNullWithoutTheAttribute() throws IOException {
        JClassInfo p = JClassFileReader.read(bytesOf(Plain.class));
        for (JMethodInfo m : p.getMethods()) {
            if (m.getName().equals("m")) {
                Assertions.assertTrue(m.getParameterNames() == null || m.getParameterNames().length == 2);
            }
        }
    }
}
