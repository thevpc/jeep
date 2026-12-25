package net.thevpc.jeep.repo;

import net.thevpc.jeep.*;
import net.thevpc.jeep.impl.types.DefaultJType;
import net.thevpc.jeep.impl.types.DefaultJTypes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class TestRepositoryBackedTypes {
    private static DefaultJTypes withRepository() throws IOException {
        DefaultJTypes types = new DefaultJTypes();
        types.setRepository(new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(null))));
        return types;
    }

    private static final Set<String> CORE = new HashSet<String>(Arrays.asList("public", "private", "protected", "static", "final", "abstract", "interface"));

    private static String mods(List<JModifier> list) {
        TreeSet<String> out = new TreeSet<String>();
        for (JModifier m : list) {
            if (CORE.contains(m.name())) {
                out.add(m.name());
            }
        }
        return out.toString();
    }

    private static Set<String> names(JType[] ts) {
        Set<String> out = new TreeSet<String>();
        for (JType t : ts) {
            out.add(t.getName());
        }
        return out;
    }

    private static Map<String, Set<String>> describe(JType t) {
        Map<String, Set<String>> d = new LinkedHashMap<String, Set<String>>();
        d.put("header", new TreeSet<String>(Arrays.asList(
                t.getName(), "package=" + t.getPackageName(), "mods=" + mods(t.getModifiers()),
                "super=" + (t.getSuperType() == null ? null : t.getSuperType().getName()),
                "declaring=" + (t.getDeclaringType() == null ? null : t.getDeclaringType().getName()))));
        d.put("interfaces", names(t.getInterfaces()));
        Set<String> tp = new TreeSet<String>();
        for (JTypeVariable v : t.getTypeParameters()) {
            tp.add(v.getName() + " extends " + names(v.upperBounds()));
        }
        d.put("typeParameters", tp);
        Set<String> methods = new TreeSet<String>();
        for (JMethod m : t.getDeclaredMethods()) {
            JRawMethod rm = (JRawMethod) m;
            methods.add(rm.getGenericSignature() + " : " + rm.getGenericReturnType().getName() + " " + mods(m.getModifiers()));
        }
        d.put("methods", methods);
        d.put("innerTypes", names(t.getDeclaredInnerTypes()));
        return d;
    }

    @Test
    public void describedFromClassFilesNotFromLoadedClasses() throws IOException {
        DefaultJTypes types = withRepository();
        JType t = types.forName("java.util.ArrayList");
        Assertions.assertEquals("java.util.ArrayList", t.getName());
        Assertions.assertNull(((DefaultJType) t).getHostType(), "no reflection object behind it");
        Assertions.assertEquals("[E extends [java.lang.Object]]", Arrays.toString(Arrays.stream(t.getTypeParameters()).map(v -> v.getName() + " extends " + names(v.upperBounds())).toArray()));
        Assertions.assertSame(t, types.forName("java.util.ArrayList"));
    }

    @Test
    public void sameAnswersAsReflectionBackedTypes() throws IOException {
        String[] names = {
                "java.util.ArrayList", "java.util.HashMap", "java.util.Map", "java.util.Map$Entry", "java.util.Optional",
                "java.util.Collections", "java.util.function.Function", "java.util.Comparator", "java.lang.Enum",
                "java.lang.Thread", "java.io.IOException", "java.lang.Integer", "java.util.stream.Stream",
                "java.util.concurrent.ConcurrentHashMap", "java.math.BigDecimal", "java.lang.Object", "java.lang.String"
        };
        DefaultJTypes host = new DefaultJTypes();
        DefaultJTypes repo = withRepository();
        int differences = 0;
        StringBuilder report = new StringBuilder();
        for (String n : names) {
            JType h = host.forName(n);
            JType r = repo.forName(n);
            Assertions.assertNotNull(((DefaultJType) h).getHostType(), n);
            Assertions.assertNull(((DefaultJType) r).getHostType(), n);
            Map<String, Set<String>> dh = describe(h);
            Map<String, Set<String>> dr = describe(r);
            for (String k : dh.keySet()) {
                if (!dh.get(k).equals(dr.get(k))) {
                    differences++;
                    Set<String> onlyHost = new TreeSet<String>(dh.get(k));
                    onlyHost.removeAll(dr.get(k));
                    Set<String> onlyRepo = new TreeSet<String>(dr.get(k));
                    onlyRepo.removeAll(dh.get(k));
                    report.append("\n").append(n).append(" / ").append(k).append("\n  host only: ").append(onlyHost).append("\n  repo only: ").append(onlyRepo);
                }
            }
        }
        Assertions.assertEquals(0, differences, report.toString());
    }

    /**
     * The reflection based types are not a reliable oracle for fields and constructors (they drop
     * fields whose annotations are not accessible and leave constructors without a declaring
     * type), so these are compared with reflection itself.
     */
    @Test
    public void fieldsAndConstructorsAgreeWithReflection() throws IOException {
        DefaultJTypes repo = withRepository();
        Class<?>[] sample = {
                java.util.ArrayList.class, java.util.HashMap.class, java.util.Optional.class, java.lang.Integer.class,
                java.util.Collections.class, java.math.BigDecimal.class, java.lang.Thread.class, java.io.File.class
        };
        for (Class<?> c : sample) {
            JType t = repo.forName(c.getName());
            Set<String> expF = new TreeSet<String>();
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                expF.add(f.getName() + ":" + TestSignatures.render(f.getGenericType()) + ":" + (f.getModifiers() & 0x1F));
            }
            Set<String> gotF = new TreeSet<String>();
            for (JField f : t.getDeclaredFields()) {
                int flags = 0;
                for (JModifier m : f.getModifiers()) {
                    flags |= "public".equals(m.name()) ? 1 : "private".equals(m.name()) ? 2 : "protected".equals(m.name()) ? 4
                            : "static".equals(m.name()) ? 8 : "final".equals(m.name()) ? 16 : 0;
                }
                gotF.add(f.name() + ":" + ((JRawField) f).genericType().getName() + ":" + flags);
            }
            Assertions.assertEquals(expF, gotF, c.getName() + " fields");

            Set<String> expC = new TreeSet<String>();
            for (java.lang.reflect.Constructor<?> k : c.getDeclaredConstructors()) {
                StringBuilder sb = new StringBuilder();
                for (java.lang.reflect.Type p : k.getGenericParameterTypes()) {
                    sb.append(sb.length() == 0 ? "" : ",").append(TestSignatures.render(p));
                }
                expC.add(sb.toString());
            }
            Set<String> gotC = new TreeSet<String>();
            for (JConstructor k : t.getDeclaredConstructors()) {
                Assertions.assertSame(t, k.getDeclaringType(), c.getName());
                StringBuilder sb = new StringBuilder();
                for (JType p : ((JRawConstructor) k).getGenericSignature().argTypes()) {
                    sb.append(sb.length() == 0 ? "" : ",").append(p.getName());
                }
                gotC.add(sb.toString());
            }
            Assertions.assertEquals(expC, gotC, c.getName() + " constructors");
        }
    }

    @Test
    public void wildcardsWithDifferentBoundsAreDifferentTypes() throws IOException {
        DefaultJTypes types = withRepository();
        JType collections = types.forName("java.util.Collections");
        Set<String> sigs = new TreeSet<String>();
        for (JMethod m : collections.getDeclaredMethods("copy")) {
            sigs.add(((JRawMethod) m).getGenericSignature().toString());
        }
        Assertions.assertEquals("[copy(java.util.List<? super T>,java.util.List<? extends T>)]", sigs.toString());
        JType a = types.forName("java.util.List<Integer>");
        Assertions.assertNotSame(a, types.forName("java.util.List<String>"));
    }

    @Test
    public void multiDimensionalArraysKeepTheirDimension() throws IOException {
        DefaultJTypes types = withRepository();
        Assertions.assertEquals("long[][]", types.forName("long").toArray().toArray().getName());
        Assertions.assertEquals(2, types.forName("long").toArray().toArray().arrayDimension());
        Assertions.assertEquals("java.lang.String[][][]", types.forName("java.lang.String").toArray(2).toArray().getName());
        Assertions.assertEquals("long[][]", new DefaultJTypes().forName("long").toArray().toArray().getName());
    }

    /** a synthetic `int()` made every value convertible to int: Object to int was accepted */
    @Test
    public void primitivesAndArraysHaveNoConstructors() throws IOException {
        for (DefaultJTypes types : new DefaultJTypes[]{new DefaultJTypes(), withRepository()}) {
            for (String name : new String[]{"int", "long", "boolean", "char", "double"}) {
                JType t = types.forName(name);
                Assertions.assertEquals(0, t.getDeclaredConstructors().length, name);
                Assertions.assertNull(((DefaultJType) t).findDeclaredConstructorOrNull(
                        net.thevpc.jeep.impl.functions.JSignature.of(name, types.forName("java.lang.Object")), true), name);
            }
            Assertions.assertEquals(0, types.forName("int").toArray().getDeclaredConstructors().length);
            Assertions.assertEquals(0, types.forName("java.lang.String").toArray().getDeclaredConstructors().length);
            // an ordinary class still has its constructors
            Assertions.assertTrue(types.forName("java.lang.StringBuilder").getDeclaredConstructors().length > 0);
        }
    }

    @Test
    public void interfacesHaveNoConstructorsAndNoSuperclass() throws IOException {
        JType map = withRepository().forName("java.util.Map");
        Assertions.assertEquals(0, map.getDeclaredConstructors().length);
        Assertions.assertNull(map.getSuperType());
    }

    @Test
    public void genericArraysOfTypeVariablesErase() throws IOException {
        JType list = withRepository().forName("java.util.ArrayList");
        JMethod toArray = null;
        for (JMethod m : list.getDeclaredMethods("toArray")) {
            if (m.getArgTypes().length == 1) {
                toArray = m;
            }
        }
        Assertions.assertNotNull(toArray);
        Assertions.assertEquals("T[]", ((JRawMethod) toArray).getGenericSignature().argType(0).getName());
        Assertions.assertEquals("java.lang.Object[]", toArray.getSignature().argType(0).getName(), "erased like the JVM descriptor");
    }

    @Test
    public void parameterizedNamesAndParentsLikeBefore() throws IOException {
        DefaultJTypes types = withRepository();
        Assertions.assertEquals("java.util.Map<java.lang.String,java.lang.Integer>", types.forName("java.util.Map<String,Integer>").getName());
        Assertions.assertEquals("java.util.Map<java.lang.String,int>", types.forName("java.util.Map<String,int>").getName());
        JType a = types.forName("java.util.HashMap<String,Integer>");
        Assertions.assertEquals("java.util.HashMap<java.lang.String,java.lang.Integer>", a.getName());
        Assertions.assertArrayEquals(new String[]{
                "java.util.AbstractMap<java.lang.String,java.lang.Integer>",
                "java.util.Map<java.lang.String,java.lang.Integer>",
                "java.lang.Cloneable",
                "java.io.Serializable"}, Arrays.stream(a.getParents()).map(JType::getName).toArray(String[]::new));
    }

    @Test
    public void nestedAndCanonicalNames() throws IOException {
        DefaultJTypes types = withRepository();
        JType e = types.forName("java.util.Map.Entry");
        Assertions.assertEquals("java.util.Map$Entry", e.getName());
        Assertions.assertEquals("java.util.Map", e.getDeclaringType().getName());
        Assertions.assertTrue(names(types.forName("java.util.Map").getDeclaredInnerTypes()).contains("java.util.Map$Entry"));
        Assertions.assertNull(types.forNameOrNull("java.util.NoSuchThing"));
    }

    @Test
    public void innerTypesByFullOrSimpleName() throws IOException {
        DefaultJTypes types = withRepository();
        JType map = types.forName("java.util.Map");
        Assertions.assertEquals("java.util.Map$Entry", map.getDeclaredInnerType("Entry").getName());
        Assertions.assertEquals("java.util.Map$Entry", map.getDeclaredInnerType("java.util.Map$Entry").getName());
        Assertions.assertThrows(JEvalException.class, () -> map.getDeclaredInnerType("Nope"));
    }

    @Test
    public void constantsAreServedWithoutRunningAnything() throws IOException {
        DefaultJTypes types = withRepository();
        JType i = types.forName("java.lang.Integer");
        Assertions.assertEquals(Integer.MAX_VALUE, i.getStaticObject().get("MAX_VALUE"));
        Assertions.assertSame(i, types.forName("int").boxed(), "the primitive and the class-file type agree on identity");
    }

    @Test
    public void annotationsAreDescribed() throws IOException {
        DefaultJTypes types = withRepository();
        JType retention = types.forName("java.lang.annotation.Retention");
        Assertions.assertEquals(JTypeKind.ANNOTATION, retention.getKind());
        JAnnotationInstance own = null;
        for (JAnnotationInstance a : retention.getAnnotations()) {
            if (a.getName().equals("java.lang.annotation.Retention")) {
                own = a;
            }
        }
        Assertions.assertNotNull(own);
        Assertions.assertEquals(new JAnnotationInfo.EnumValue("java.lang.annotation.RetentionPolicy", "RUNTIME"), own.getField("value").getValue());
        JType dep = types.forName("java.lang.Deprecated");
        Assertions.assertEquals("", dep.getAnnotationField("since").getDefaultValue());
        Assertions.assertEquals(JTypeKind.EXCEPTION, types.forName("java.io.IOException").getKind());
    }

    @Test
    public void membersRunThroughTheHostClassOnDemand() throws IOException {
        DefaultJTypes types = withRepository();
        JType math = types.forName("java.lang.Math");
        JMethod abs = null;
        for (JMethod m : math.getDeclaredMethods("abs")) {
            if (m.getArgTypes().length == 1 && m.getArgTypes()[0].getName().equals("int")) {
                abs = m;
            }
        }
        Assertions.assertNotNull(abs);
        Assertions.assertEquals("int", abs.getReturnType().getName());
        Assertions.assertTrue(abs.getModifiers().stream().anyMatch(m -> m.name().equals("static")));
    }

    /** the point of the repository: a platform the JVM is not running */
    @Test
    public void classesTheRunningJvmCannotLoad() throws IOException {
        File jdk8 = new File("/usr/lib64/jvm/java-1.8.0-openjdk");
        Assumptions.assumeTrue(new File(jdk8, "lib/rt.jar").isFile() || new File(jdk8, "jre/lib/rt.jar").isFile());
        Assertions.assertThrows(ClassNotFoundException.class, () -> Class.forName("sun.misc.BASE64Encoder"));
        DefaultJTypes types = new DefaultJTypes();
        types.setRepository(new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(jdk8))));
        JType b = types.forName("sun.misc.BASE64Encoder");
        Assertions.assertEquals("sun.misc.BASE64Encoder", b.getName());
        Assertions.assertEquals("sun.misc.CharacterEncoder", b.getSuperType().getName());
        Set<String> methodNames = new TreeSet<String>();
        for (JMethod m : b.getDeclaredMethods()) {
            methodNames.add(m.getName());
        }
        Assertions.assertTrue(methodNames.contains("encodeAtom"));
        JType base = b.getSuperType();
        JMethod encode = null;
        for (JMethod m : base.getDeclaredMethods("encode")) {
            if (m.getArgTypes().length == 1 && m.getArgTypes()[0].getName().equals("byte[]")) {
                encode = m;
            }
        }
        Assertions.assertNotNull(encode);
        Assertions.assertEquals("java.lang.String", encode.getReturnType().getName());
    }
}
