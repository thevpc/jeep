package net.thevpc.jeep.repo;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Class files of a JDK 9+ runtime image, read through the {@code jrt:/} file system, so no
 * {@code rt.jar} is needed. The image of another JDK than the running one can be read when its
 * {@code lib/jrt-fs.jar} is present. Packages are resolved through {@code /packages/<pkg>} and
 * listed lazily, so nothing proportional to the size of the JDK is done up front.
 * On a Java 8 runtime there is no such file system: use {@link JTypeSources#sdk(File)}, which
 * falls back to {@code rt.jar}.
 */
public final class JrtTypeSource implements JTypeSource {
    private final FileSystem fs;
    private final URLClassLoader loader;
    private final boolean ownsFileSystem;
    private final String id;
    private final Set<String> moduleFilter;
    private final Path modules;
    private final Path packagesRoot;
    private final ConcurrentHashMap<String, String[]> modulesOfPackage = new ConcurrentHashMap<String, String[]>();
    private final ConcurrentHashMap<String, Set<String>> listings = new ConcurrentHashMap<String, Set<String>>();
    private volatile Set<String> allPackages;

    /** the image of the running JVM, every module */
    public JrtTypeSource() throws IOException {
        this(null, null);
    }

    /**
     * @param javaHome   JDK or JRE home, or null for the running JVM
     * @param moduleSet  names of the modules to expose, or null for all of them
     */
    public JrtTypeSource(File javaHome, Set<String> moduleSet) throws IOException {
        this.moduleFilter = moduleSet == null ? null : new HashSet<String>(moduleSet);
        FileSystem f;
        URLClassLoader l = null;
        boolean owns = false;
        String idName;
        if (javaHome == null || sameHome(javaHome)) {
            try {
                f = FileSystems.getFileSystem(URI.create("jrt:/"));
            } catch (RuntimeException e) {
                throw new IOException("this JVM has no jrt: file system (Java 8?); use JTypeSources.sdk(...)", e);
            }
            idName = "jrt:" + System.getProperty("java.home");
        } else {
            File jrtFs = new File(javaHome, "lib" + File.separator + "jrt-fs.jar");
            if (!jrtFs.isFile()) {
                throw new IOException("not a JDK 9+ runtime image (no lib/jrt-fs.jar): " + javaHome);
            }
            l = new URLClassLoader(new URL[]{jrtFs.toURI().toURL()});
            try {
                f = FileSystems.newFileSystem(URI.create("jrt:/"), Collections.singletonMap("java.home", javaHome.getPath()), l);
            } catch (IOException e) {
                l.close();
                throw e;
            }
            owns = true;
            idName = "jrt:" + javaHome.getPath();
        }
        this.fs = f;
        this.loader = l;
        this.ownsFileSystem = owns;
        this.id = idName;
        this.modules = f.getPath("/modules");
        this.packagesRoot = f.getPath("/packages");
    }

    /** @return true if the running JVM can read its own runtime image */
    public static boolean isAvailable() {
        try {
            FileSystems.getFileSystem(URI.create("jrt:/"));
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean sameHome(File javaHome) {
        try {
            return javaHome.getCanonicalFile().equals(new File(System.getProperty("java.home")).getCanonicalFile());
        } catch (IOException e) {
            return false;
        }
    }

    private String[] modulesOf(String pkg) {
        String[] mods = modulesOfPackage.get(pkg);
        if (mods != null) {
            return mods;
        }
        List<String> found = new ArrayList<String>(1);
        Path p = packagesRoot.resolve(pkg);
        if (!pkg.isEmpty() && Files.isDirectory(p)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(p)) {
                for (Path m : ds) {
                    String name = m.getFileName().toString();
                    if (moduleFilter == null || moduleFilter.contains(name)) {
                        found.add(name);
                    }
                }
            } catch (IOException e) {
                // treated as an empty package
            }
        }
        mods = found.toArray(new String[0]);
        modulesOfPackage.put(pkg, mods);
        return mods;
    }

    private Path classFile(String module, String pkg, String simple) {
        Path dir = modules.resolve(module);
        if (!pkg.isEmpty()) {
            dir = dir.resolve(pkg.replace('.', '/'));
        }
        return dir.resolve(simple + ".class");
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public boolean contains(String binaryName) {
        int dot = binaryName.lastIndexOf('.');
        if (dot <= 0) {
            return false;
        }
        String pkg = binaryName.substring(0, dot);
        String simple = binaryName.substring(dot + 1);
        for (String m : modulesOf(pkg)) {
            if (Files.exists(classFile(m, pkg, simple))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public byte[] readClass(String binaryName) throws IOException {
        int dot = binaryName.lastIndexOf('.');
        if (dot <= 0) {
            return null;
        }
        String pkg = binaryName.substring(0, dot);
        String simple = binaryName.substring(dot + 1);
        for (String m : modulesOf(pkg)) {
            try {
                return Files.readAllBytes(classFile(m, pkg, simple));
            } catch (NoSuchFileException e) {
                // try the next module that exports the package
            }
        }
        return null;
    }

    @Override
    public boolean hasPackage(String packageName) {
        return modulesOf(packageName).length > 0;
    }

    @Override
    public Set<String> listPackage(String packageName) {
        Set<String> cached = listings.get(packageName);
        if (cached != null) {
            return cached;
        }
        Set<String> out = new HashSet<String>();
        for (String m : modulesOf(packageName)) {
            Path dir = modules.resolve(m).resolve(packageName.replace('.', '/'));
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.class")) {
                for (Path p : ds) {
                    String n = p.getFileName().toString();
                    n = n.substring(0, n.length() - 6);
                    if (!n.equals("module-info") && !n.equals("package-info")) {
                        out.add(n);
                    }
                }
            } catch (IOException e) {
                // the module does not hold classes in this package
            }
        }
        Set<String> result = Collections.unmodifiableSet(out);
        listings.put(packageName, result);
        return result;
    }

    @Override
    public Set<String> packages() {
        Set<String> all = allPackages;
        if (all == null) {
            Set<String> out = new HashSet<String>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(packagesRoot)) {
                for (Path p : ds) {
                    String name = p.getFileName().toString();
                    if (modulesOf(name).length > 0) {
                        out.add(name);
                    }
                }
            } catch (IOException e) {
                // return what was found
            }
            all = Collections.unmodifiableSet(out);
            allPackages = all;
        }
        return all;
    }

    /** @return names of the modules of the image that are visible through this source */
    public Set<String> modules() throws IOException {
        Set<String> out = new HashSet<String>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(modules)) {
            for (Path p : ds) {
                String name = p.getFileName().toString();
                if (moduleFilter == null || moduleFilter.contains(name)) {
                    out.add(name);
                }
            }
        }
        return out;
    }

    @Override
    public void close() throws IOException {
        if (ownsFileSystem) {
            fs.close();
        }
        if (loader != null) {
            loader.close();
        }
    }

    @Override
    public String toString() {
        return id;
    }
}
