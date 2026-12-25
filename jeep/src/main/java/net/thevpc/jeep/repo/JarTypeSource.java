package net.thevpc.jeep.repo;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Class files of a jar (or zip). The central directory is indexed once when the source is
 * created; class bytes are read on demand. Multi-release jars are honoured: an entry under
 * {@code META-INF/versions/N/} replaces the base entry for every target release of at least N.
 */
public final class JarTypeSource implements JTypeSource {
    private final File file;
    private final int release;
    private final ZipFile zip;
    private final Map<String, String> entryByName = new HashMap<String, String>();
    private final Map<String, Set<String>> classesByPackage = new HashMap<String, Set<String>>();

    public JarTypeSource(File file) throws IOException {
        this(file, currentRelease());
    }

    public JarTypeSource(File file, int release) throws IOException {
        this.file = file;
        this.release = release;
        this.zip = new ZipFile(file);
        try {
            index();
        } catch (IOException e) {
            zip.close();
            throw e;
        } catch (RuntimeException e) {
            zip.close();
            throw e;
        }
    }

    /** @return the feature release of the running JVM: 8, 11, 17, 25, ... */
    public static int currentRelease() {
        String v = System.getProperty("java.specification.version", "8");
        if (v.startsWith("1.")) {
            v = v.substring(2);
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            return 8;
        }
    }

    private void index() throws IOException {
        boolean multiRelease = isMultiRelease();
        Map<String, Integer> versionOf = new HashMap<String, Integer>();
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            String path = e.getName();
            if (e.isDirectory() || !path.endsWith(".class")) {
                continue;
            }
            int version = 0;
            if (path.startsWith("META-INF/versions/")) {
                if (!multiRelease) {
                    continue;
                }
                int slash = path.indexOf('/', 18);
                if (slash < 0) {
                    continue;
                }
                try {
                    version = Integer.parseInt(path.substring(18, slash));
                } catch (NumberFormatException x) {
                    continue;
                }
                if (version > release) {
                    continue;
                }
                path = path.substring(slash + 1);
            } else if (path.startsWith("META-INF/")) {
                continue;
            }
            if (path.endsWith("module-info.class") || path.endsWith("package-info.class")) {
                continue;
            }
            String name = path.substring(0, path.length() - 6).replace('/', '.');
            Integer previous = versionOf.get(name);
            if (previous == null || version > previous) {
                versionOf.put(name, version);
                entryByName.put(name, e.getName());
            }
        }
        for (String name : entryByName.keySet()) {
            int dot = name.lastIndexOf('.');
            String pkg = dot < 0 ? "" : name.substring(0, dot);
            Set<String> set = classesByPackage.get(pkg);
            if (set == null) {
                set = new HashSet<String>();
                classesByPackage.put(pkg, set);
            }
            set.add(dot < 0 ? name : name.substring(dot + 1));
        }
    }

    private boolean isMultiRelease() throws IOException {
        ZipEntry mf = zip.getEntry("META-INF/MANIFEST.MF");
        if (mf == null) {
            return false;
        }
        byte[] bytes = readAll(mf);
        String text = new String(bytes, "UTF-8");
        for (String line : text.split("\r?\n")) {
            if (line.regionMatches(true, 0, "Multi-Release:", 0, 14)) {
                return line.substring(14).trim().equalsIgnoreCase("true");
            }
        }
        return false;
    }

    private byte[] readAll(ZipEntry e) throws IOException {
        InputStream in = zip.getInputStream(e);
        try {
            long size = e.getSize();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(size > 0 ? (int) size : 4096);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    @Override
    public String id() {
        return "jar:" + file.getPath();
    }

    @Override
    public boolean contains(String binaryName) {
        return entryByName.containsKey(binaryName);
    }

    @Override
    public byte[] readClass(String binaryName) throws IOException {
        String entry = entryByName.get(binaryName);
        if (entry == null) {
            return null;
        }
        ZipEntry e = zip.getEntry(entry);
        return e == null ? null : readAll(e);
    }

    @Override
    public boolean hasPackage(String packageName) {
        return classesByPackage.containsKey(packageName);
    }

    @Override
    public Set<String> listPackage(String packageName) {
        Set<String> s = classesByPackage.get(packageName);
        return s == null ? Collections.<String>emptySet() : Collections.unmodifiableSet(s);
    }

    @Override
    public Set<String> packages() {
        return Collections.unmodifiableSet(classesByPackage.keySet());
    }

    /** @return the number of classes visible for the configured release */
    public int size() {
        return entryByName.size();
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }

    @Override
    public String toString() {
        return id() + " (release " + release + ", " + entryByName.size() + " classes)";
    }
}
