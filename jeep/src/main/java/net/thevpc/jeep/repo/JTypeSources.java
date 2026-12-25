package net.thevpc.jeep.repo;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Factories for the usual sources: the JDK, a class path.
 */
public final class JTypeSources {
    private JTypeSources() {
    }

    /**
     * The platform classes of a JDK.
     * <ul>
     * <li>JDK 9+ (the image of the running JVM, or any JDK whose {@code lib/jrt-fs.jar} exists):
     * read through {@code jrt:/}, no {@code rt.jar} involved;</li>
     * <li>JDK 8: {@code lib/rt.jar} or {@code jre/lib/rt.jar}.</li>
     * </ul>
     *
     * @param javaHome JDK home or null for the running JVM
     */
    public static JTypeSource sdk(File javaHome) throws IOException {
        File home = javaHome;
        if (home == null) {
            home = new File(System.getProperty("java.home"));
            if (JrtTypeSource.isAvailable()) {
                return new JrtTypeSource();
            }
        } else if (new File(home, "lib" + File.separator + "jrt-fs.jar").isFile() || sameAsRunning(home) && JrtTypeSource.isAvailable()) {
            return new JrtTypeSource(home, null);
        }
        File[] candidates = {
                new File(home, "lib" + File.separator + "rt.jar"),
                new File(home, "jre" + File.separator + "lib" + File.separator + "rt.jar")
        };
        for (File c : candidates) {
            if (c.isFile()) {
                return new JarTypeSource(c);
            }
        }
        throw new IOException("no platform classes found under " + home
                + " (expected lib/jrt-fs.jar for JDK 9+, or lib/rt.jar for JDK 8)");
    }

    private static boolean sameAsRunning(File home) {
        try {
            return home.getCanonicalFile().equals(new File(System.getProperty("java.home")).getCanonicalFile());
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Sources for a class path string. A directory becomes a {@link DirTypeSource}, a jar or zip
     * a {@link JarTypeSource}, {@code dir/*} every jar of that directory (sorted by name).
     * Entries that do not exist are skipped, as the JVM does.
     */
    public static List<JTypeSource> classpath(String classpath) throws IOException {
        List<JTypeSource> out = new ArrayList<JTypeSource>();
        if (classpath == null || classpath.isEmpty()) {
            return out;
        }
        for (String item : classpath.split(File.pathSeparator)) {
            if (item.isEmpty()) {
                continue;
            }
            if (item.endsWith("*")) {
                File dir = new File(item.substring(0, item.length() - 1));
                File[] jars = dir.listFiles();
                if (jars != null) {
                    java.util.Arrays.sort(jars);
                    for (File j : jars) {
                        String n = j.getName().toLowerCase();
                        if (j.isFile() && (n.endsWith(".jar") || n.endsWith(".zip"))) {
                            out.add(new JarTypeSource(j));
                        }
                    }
                }
                continue;
            }
            File f = new File(item);
            if (f.isDirectory()) {
                out.add(new DirTypeSource(f));
            } else if (f.isFile()) {
                out.add(new JarTypeSource(f));
            }
        }
        return out;
    }
}
