package net.thevpc.jeep.repo;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class TestTypeRepository {
    private static DefaultJTypeRepository sdkOnly() throws IOException {
        return new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(null)));
    }

    @Test
    public void findsAndCaches() throws IOException {
        DefaultJTypeRepository r = sdkOnly();
        JClassInfo a = r.find("java.util.ArrayList");
        Assertions.assertEquals("java.util.ArrayList", a.getName());
        Assertions.assertSame(a, r.find("java.util.ArrayList"));
        Assertions.assertEquals(1, r.stats().getLoads());
        Assertions.assertEquals(1, r.stats().getHits());
        Assertions.assertNull(r.find("java.util.Nope"));
        Assertions.assertNull(r.find("java.util.Nope"));
        Assertions.assertEquals(1, r.stats().getNegativeHits());
        Assertions.assertNull(r.find(""));
        Assertions.assertNull(r.find("java/util/ArrayList"));
    }

    @Test
    public void canonicalNamesResolveNestedClasses() throws IOException {
        DefaultJTypeRepository r = sdkOnly();
        Assertions.assertEquals("java.util.Map$Entry", r.findCanonical("java.util.Map.Entry").getName());
        Assertions.assertEquals("java.util.Map", r.findCanonical("java.util.Map").getName());
        Assertions.assertEquals("java.util.AbstractMap$SimpleEntry", r.findCanonical("java.util.AbstractMap.SimpleEntry").getName());
        Assertions.assertNull(r.findCanonical("java.util.Nope.Entry"));
        Assertions.assertNull(r.findCanonical("no.such.Thing"));
        Assertions.assertNull(r.findCanonical("Entry"));
    }

    @Test
    public void packageQueries() throws IOException {
        DefaultJTypeRepository r = sdkOnly();
        Assertions.assertTrue(r.hasPackage("java.util"));
        Assertions.assertFalse(r.hasPackage("java.nope"));
        Set<String> top = r.typesInPackage("java.util", false);
        Assertions.assertTrue(top.contains("ArrayList"));
        Assertions.assertFalse(top.contains("Map$Entry"));
        Assertions.assertTrue(r.typesInPackage("java.util", true).contains("Map$Entry"));
        Assertions.assertTrue(r.contains("java.util.Map$Entry"));
        Assertions.assertFalse(r.contains("java.util.Nope"));
    }

    @Test
    public void firstSourceWinsAndShadowingIsReported(@TempDir Path dir) throws IOException {
        byte[] real = TestClassFileReader.bytesOf(net.thevpc.jeep.JToken.class);
        Path a = dir.resolve("a");
        Path b = dir.resolve("b");
        for (Path p : new Path[]{a, b}) {
            Files.createDirectories(p.resolve("net/thevpc/jeep"));
            Files.write(p.resolve("net/thevpc/jeep/JToken.class"), real);
        }
        DirTypeSource sa = new DirTypeSource(a.toFile());
        DirTypeSource sb = new DirTypeSource(b.toFile());
        DefaultJTypeRepository r = new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(null), sa, sb));
        Assertions.assertNotNull(r.find("net.thevpc.jeep.JToken"));
        List<JTypeSource> defining = r.sourcesDefining("net.thevpc.jeep.JToken");
        Assertions.assertEquals(Arrays.<JTypeSource>asList(sa, sb), defining);
        Assertions.assertEquals(1, r.sourcesDefining("java.lang.Object").size());
    }

    @Test
    public void unreadableClassesAreReportedAndDoNotThrow(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("p"));
        Files.write(dir.resolve("p/Bad.class"), new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11});
        Files.write(dir.resolve("p/Wrong.class"), TestClassFileReader.bytesOf(net.thevpc.jeep.JToken.class));
        DefaultJTypeRepository r = new DefaultJTypeRepository(Arrays.asList(new DirTypeSource(dir.toFile())));
        Assertions.assertNull(r.find("p.Bad"));
        Assertions.assertNull(r.find("p.Wrong"));
        Assertions.assertTrue(r.stats().getFailures().containsKey("p.Bad"));
        Assertions.assertTrue(r.stats().getFailures().get("p.Wrong").contains("declares"));
    }

    @Test
    public void invalidateFollowsABuild(@TempDir Path dir) throws IOException {
        DirTypeSource s = new DirTypeSource(dir.toFile());
        DefaultJTypeRepository r = new DefaultJTypeRepository(Arrays.asList(s));
        Assertions.assertNull(r.find("net.thevpc.jeep.JToken"));
        Files.createDirectories(dir.resolve("net/thevpc/jeep"));
        Files.write(dir.resolve("net/thevpc/jeep/JToken.class"), TestClassFileReader.bytesOf(net.thevpc.jeep.JToken.class));
        Assertions.assertNull(r.find("net.thevpc.jeep.JToken"), "absence is cached");
        r.invalidate("net.thevpc.jeep.JToken");
        Assertions.assertNotNull(r.find("net.thevpc.jeep.JToken"));
        r.invalidate();
        Assertions.assertEquals(0, r.stats().getFailures().size());
    }

    @Test
    public void readsTheWholePlatformWithoutFailure() throws IOException {
        DefaultJTypeRepository r = sdkOnly();
        JTypeSource sdk = r.sources().get(0);
        int count = 0;
        long t0 = System.nanoTime();
        for (String pkg : sdk.packages()) {
            if (!pkg.startsWith("java.") && !pkg.startsWith("javax.")) {
                continue;
            }
            for (String simple : sdk.listPackage(pkg)) {
                String name = pkg + "." + simple;
                JClassInfo ci = r.find(name);
                Assertions.assertNotNull(ci, name);
                Assertions.assertEquals(name, ci.getName());
                count++;
            }
        }
        long ms = (System.nanoTime() - t0) / 1000000;
        System.out.println("parsed " + count + " platform classes in " + ms + " ms; " + r.stats());
        Assertions.assertTrue(count > 3000, "classes: " + count);
        Assertions.assertEquals(0, r.stats().getFailures().size(), r.stats().getFailures().toString());
    }

    @Test
    public void standardFactoryAndOwnClasses() throws IOException {
        File classes = new File(net.thevpc.jeep.JToken.class.getProtectionDomain().getCodeSource().getLocation().getPath());
        DefaultJTypeRepository r = DefaultJTypeRepository.standard(null, classes.getPath());
        JClassInfo t = r.find("net.thevpc.jeep.JToken");
        Assertions.assertNotNull(t);
        Assertions.assertEquals("java.lang.Object", t.getSuperName());
        Assertions.assertTrue(Arrays.asList(t.getInterfaces()).contains("java.lang.Comparable"));
        Assertions.assertNotNull(r.find("java.lang.String"));
        Assertions.assertTrue(r.hasPackage("net.thevpc.jeep.repo"));
    }

    @Test
    public void sourcesCanBeAddedLaterAndAbsencesAreForgotten(@TempDir Path dir) throws IOException {
        DefaultJTypeRepository r = new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(null)));
        Assertions.assertNull(r.find("net.thevpc.jeep.JToken"));
        Assertions.assertFalse(r.hasPackage("net.thevpc.jeep"));
        Files.createDirectories(dir.resolve("net/thevpc/jeep"));
        Files.write(dir.resolve("net/thevpc/jeep/JToken.class"), TestClassFileReader.bytesOf(net.thevpc.jeep.JToken.class));
        DirTypeSource src = new DirTypeSource(dir.toFile());
        Assertions.assertTrue(r.addSource(src));
        Assertions.assertFalse(r.addSource(new DirTypeSource(dir.toFile())), "same id is not added twice");
        Assertions.assertEquals(2, r.sources().size());
        Assertions.assertNotNull(r.find("net.thevpc.jeep.JToken"), "the cached absence was dropped");
        Assertions.assertTrue(r.hasPackage("net.thevpc.jeep"));
    }

    @Test
    public void rawBytesAndPackageListing() throws IOException {
        DefaultJTypeRepository r = sdkOnly();
        byte[] b = r.findClassBytes("java.util.ArrayList");
        Assertions.assertEquals((byte) 0xCA, b[0]);
        Assertions.assertNull(r.findClassBytes("java.util.Nope"));
        Assertions.assertNull(r.findClassBytes("java/util/ArrayList"));
        Set<String> pk = r.packages();
        Assertions.assertTrue(pk.contains("java.util") && pk.contains("java.lang"));
        Assertions.assertTrue(pk.size() > 100);
    }
}
