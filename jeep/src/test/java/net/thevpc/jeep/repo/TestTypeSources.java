package net.thevpc.jeep.repo;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class TestTypeSources {
    private static void put(ZipOutputStream z, String name, byte[] data) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }

    private File jar(Path dir, boolean multiRelease) throws IOException {
        File f = dir.resolve(multiRelease ? "mr.jar" : "plain.jar").toFile();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
            if (multiRelease) {
                put(z, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMulti-Release: true\n".getBytes(StandardCharsets.UTF_8));
            } else {
                put(z, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            }
            put(z, "a/b/C.class", new byte[]{8});
            put(z, "META-INF/versions/9/a/b/C.class", new byte[]{9});
            put(z, "META-INF/versions/11/a/b/C.class", new byte[]{11});
            put(z, "META-INF/versions/11/a/b/OnlyIn11.class", new byte[]{111});
            put(z, "a/b/C$D.class", new byte[]{4});
            put(z, "a/E.class", new byte[]{5});
            put(z, "F.class", new byte[]{6});
            put(z, "module-info.class", new byte[]{0});
            put(z, "a/b/package-info.class", new byte[]{0});
            put(z, "README.txt", new byte[]{0});
        }
        return f;
    }

    @Test
    public void jrtSource() throws IOException {
        if (!JrtTypeSource.isAvailable()) {
            return;
        }
        try (JrtTypeSource s = new JrtTypeSource()) {
            Assertions.assertTrue(s.hasPackage("java.util"));
            Assertions.assertFalse(s.hasPackage("no.such.pkg"));
            Assertions.assertFalse(s.hasPackage(""));
            Set<String> names = s.listPackage("java.util");
            Assertions.assertTrue(names.contains("ArrayList"));
            Assertions.assertTrue(names.contains("Map$Entry"));
            Assertions.assertFalse(names.contains("package-info"));
            Assertions.assertTrue(s.contains("java.util.ArrayList"));
            Assertions.assertFalse(s.contains("java.util.NoSuchThing"));
            Assertions.assertFalse(s.contains("ArrayList"));
            byte[] b = s.readClass("java.util.ArrayList");
            Assertions.assertEquals((byte) 0xCA, b[0]);
            Assertions.assertNull(s.readClass("java.util.NoSuchThing"));
            Assertions.assertTrue(s.packages().contains("java.lang"));
            Assertions.assertTrue(s.modules().contains("java.base"));
        }
    }

    @Test
    public void jrtModuleFilter() throws IOException {
        if (!JrtTypeSource.isAvailable()) {
            return;
        }
        try (JrtTypeSource s = new JrtTypeSource(null, new HashSet<String>(Arrays.asList("java.base")))) {
            Assertions.assertTrue(s.hasPackage("java.util"));
            Assertions.assertFalse(s.hasPackage("java.sql"));
        }
    }

    @Test
    public void jarSourceIndexesAndHidesNonClasses(@TempDir Path dir) throws IOException {
        try (JarTypeSource s = new JarTypeSource(jar(dir, false), 25)) {
            Assertions.assertEquals(4, s.size());
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("C", "C$D")), s.listPackage("a.b"));
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("E")), s.listPackage("a"));
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("F")), s.listPackage(""));
            Assertions.assertTrue(s.hasPackage("a.b"));
            Assertions.assertFalse(s.hasPackage("a.c"));
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("a.b", "a", "")), s.packages());
            Assertions.assertTrue(s.contains("a.b.C$D"));
            // no Multi-Release manifest: versioned entries are ignored whatever the release
            Assertions.assertArrayEquals(new byte[]{8}, s.readClass("a.b.C"));
            Assertions.assertFalse(s.contains("a.b.OnlyIn11"));
        }
    }

    @Test
    public void multiReleaseJarFollowsTheTargetRelease(@TempDir Path dir) throws IOException {
        File f = jar(dir, true);
        try (JarTypeSource s = new JarTypeSource(f, 8)) {
            Assertions.assertArrayEquals(new byte[]{8}, s.readClass("a.b.C"));
            Assertions.assertFalse(s.contains("a.b.OnlyIn11"));
        }
        try (JarTypeSource s = new JarTypeSource(f, 10)) {
            Assertions.assertArrayEquals(new byte[]{9}, s.readClass("a.b.C"));
        }
        try (JarTypeSource s = new JarTypeSource(f, 25)) {
            Assertions.assertArrayEquals(new byte[]{11}, s.readClass("a.b.C"));
            Assertions.assertTrue(s.contains("a.b.OnlyIn11"));
            Assertions.assertTrue(s.listPackage("a.b").contains("OnlyIn11"));
        }
    }

    @Test
    public void dirSourceFollowsTheFileSystem(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("p/q"));
        Files.write(dir.resolve("p/q/X.class"), new byte[]{1});
        Files.write(dir.resolve("p/q/X$Y.class"), new byte[]{2});
        Files.write(dir.resolve("p/q/package-info.class"), new byte[]{3});
        Files.write(dir.resolve("Top.class"), new byte[]{4});
        try (DirTypeSource s = new DirTypeSource(dir.toFile())) {
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("X", "X$Y")), s.listPackage("p.q"));
            Assertions.assertTrue(s.hasPackage("p.q"));
            Assertions.assertFalse(s.hasPackage("p"));
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("Top")), s.listPackage(""));
            Assertions.assertArrayEquals(new byte[]{1}, s.readClass("p.q.X"));
            Assertions.assertNull(s.readClass("p.q.Nope"));
            Assertions.assertEquals(new HashSet<String>(Arrays.asList("p.q", "")), s.packages());
            Files.write(dir.resolve("p/q/Late.class"), new byte[]{5});
            Assertions.assertTrue(s.contains("p.q.Late"));
        }
    }

    @Test
    public void sdkFactoryAndClasspath(@TempDir Path dir) throws IOException {
        JTypeSource sdk = JTypeSources.sdk(null);
        Assertions.assertTrue(sdk.hasPackage("java.lang"));
        sdk.close();
        Files.createDirectories(dir.resolve("cls"));
        File jar = jar(dir, false);
        String cp = dir.resolve("cls") + File.pathSeparator + jar + File.pathSeparator + dir.resolve("missing") + File.pathSeparator + dir + File.separator + "*";
        java.util.List<JTypeSource> list = JTypeSources.classpath(cp);
        Assertions.assertEquals(3, list.size());   // cls dir, plain.jar, plain.jar again via the wildcard; the missing entry is skipped
        Assertions.assertTrue(list.get(0) instanceof DirTypeSource);
        Assertions.assertTrue(list.get(1) instanceof JarTypeSource);
        for (JTypeSource s : list) {
            s.close();
        }
        Assertions.assertThrows(IOException.class, () -> JTypeSources.sdk(dir.toFile()));
    }
}
