package net.thevpc.jeep.repo;

import java.io.IOException;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lazy, cached, thread-safe {@link JTypeRepository} over an ordered list of {@link JTypeSource}.
 * Found classes are kept behind soft references (they are cheap to read again), absences are
 * kept for good, because name resolution asks about many candidate names that do not exist.
 */
public final class DefaultJTypeRepository implements JTypeRepository {
    private static final Object MISSING = new Object();

    private volatile List<JTypeSource> sources;
    private final ConcurrentHashMap<String, Object> classes = new ConcurrentHashMap<String, Object>();
    private final ConcurrentHashMap<String, Boolean> packageExists = new ConcurrentHashMap<String, Boolean>();
    private final ConcurrentHashMap<String, Set<String>> listings = new ConcurrentHashMap<String, Set<String>>();
    private final ConcurrentHashMap<String, String> failures = new ConcurrentHashMap<String, String>();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong negativeHits = new AtomicLong();
    private final AtomicLong loads = new AtomicLong();
    private final AtomicLong bytesRead = new AtomicLong();
    private final AtomicLong parseNanos = new AtomicLong();

    public DefaultJTypeRepository(List<? extends JTypeSource> sources) {
        this.sources = Collections.unmodifiableList(new ArrayList<JTypeSource>(sources));
    }

    /**
     * Appends a source after the existing ones, unless a source with the same id is already
     * present. Cached absences are forgotten, since the new source may define them.
     *
     * @return true if the source was added
     */
    public synchronized boolean addSource(JTypeSource source) {
        for (JTypeSource s : sources) {
            if (s.id().equals(source.id())) {
                return false;
            }
        }
        List<JTypeSource> all = new ArrayList<JTypeSource>(sources);
        all.add(source);
        sources = Collections.unmodifiableList(all);
        for (java.util.Iterator<Object> it = classes.values().iterator(); it.hasNext(); ) {
            if (it.next() == MISSING) {
                it.remove();
            }
        }
        packageExists.clear();
        listings.clear();
        return true;
    }

    /** The platform of a JDK first, then a class path, as a JVM and javac resolve names. */
    public static DefaultJTypeRepository standard(java.io.File javaHome, String classpath) throws IOException {
        List<JTypeSource> all = new ArrayList<JTypeSource>();
        all.add(JTypeSources.sdk(javaHome));
        all.addAll(JTypeSources.classpath(classpath));
        return new DefaultJTypeRepository(all);
    }

    @Override
    public List<JTypeSource> sources() {
        return sources;
    }

    @Override
    @SuppressWarnings("unchecked")
    public JClassInfo find(String binaryName) {
        Object o = classes.get(binaryName);
        if (o == MISSING) {
            negativeHits.incrementAndGet();
            return null;
        }
        if (o != null) {
            JClassInfo ci = ((SoftReference<JClassInfo>) o).get();
            if (ci != null) {
                hits.incrementAndGet();
                return ci;
            }
        }
        return load(binaryName);
    }

    private JClassInfo load(String binaryName) {
        if (binaryName.isEmpty() || binaryName.indexOf('/') >= 0) {
            return null;
        }
        for (JTypeSource s : sources) {
            byte[] bytes;
            try {
                bytes = s.readClass(binaryName);
            } catch (IOException e) {
                failures.put(binaryName, s.id() + ": " + e.getMessage());
                continue;
            }
            if (bytes == null) {
                continue;
            }
            long t0 = System.nanoTime();
            try {
                JClassInfo ci = JClassFileReader.read(bytes);
                if (!ci.getName().equals(binaryName)) {
                    throw new JClassFormatException("file declares " + ci.getName());
                }
                loads.incrementAndGet();
                bytesRead.addAndGet(bytes.length);
                parseNanos.addAndGet(System.nanoTime() - t0);
                classes.put(binaryName, new SoftReference<JClassInfo>(ci));
                return ci;
            } catch (JClassFormatException e) {
                failures.put(binaryName, s.id() + ": " + e.getMessage());
                return null;
            }
        }
        classes.put(binaryName, MISSING);
        return null;
    }

    @Override
    public byte[] findClassBytes(String binaryName) {
        if (binaryName.isEmpty() || binaryName.indexOf('/') >= 0) {
            return null;
        }
        for (JTypeSource s : sources) {
            try {
                byte[] b = s.readClass(binaryName);
                if (b != null) {
                    return b;
                }
            } catch (IOException e) {
                failures.put(binaryName, s.id() + ": " + e.getMessage());
            }
        }
        return null;
    }

    @Override
    public Set<String> packages() {
        Set<String> out = new HashSet<String>();
        for (JTypeSource s : sources) {
            out.addAll(s.packages());
        }
        return out;
    }

    @Override
    public JClassInfo findCanonical(String canonicalName) {
        JClassInfo direct = find(canonicalName);
        if (direct != null) {
            return direct;
        }
        String[] seg = canonicalName.split("\\.");
        for (int k = seg.length - 1; k >= 0; k--) {
            StringBuilder pkg = new StringBuilder();
            for (int i = 0; i < k; i++) {
                if (i > 0) {
                    pkg.append('.');
                }
                pkg.append(seg[i]);
            }
            if (k > 0 && !hasPackage(pkg.toString())) {
                continue;
            }
            StringBuilder name = new StringBuilder(pkg);
            if (k > 0) {
                name.append('.');
            }
            name.append(seg[k]);
            if (!contains(name.toString())) {
                continue;
            }
            for (int i = k + 1; i < seg.length; i++) {
                name.append('$').append(seg[i]);
            }
            return find(name.toString());
        }
        return null;
    }

    @Override
    public boolean contains(String binaryName) {
        Object o = classes.get(binaryName);
        if (o == MISSING) {
            return false;
        }
        if (o != null) {
            return true;
        }
        for (JTypeSource s : sources) {
            if (s.contains(binaryName)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean hasPackage(String packageName) {
        Boolean b = packageExists.get(packageName);
        if (b == null) {
            boolean found = false;
            for (JTypeSource s : sources) {
                if (s.hasPackage(packageName)) {
                    found = true;
                    break;
                }
            }
            b = found;
            packageExists.put(packageName, b);
        }
        return b;
    }

    @Override
    public Set<String> typesInPackage(String packageName, boolean includeNested) {
        String key = (includeNested ? "+" : "-") + packageName;
        Set<String> cached = listings.get(key);
        if (cached != null) {
            return cached;
        }
        Set<String> out = new HashSet<String>();
        for (JTypeSource s : sources) {
            for (String n : s.listPackage(packageName)) {
                if (includeNested || n.indexOf('$') < 0) {
                    out.add(n);
                }
            }
        }
        Set<String> result = Collections.unmodifiableSet(out);
        listings.put(key, result);
        return result;
    }

    @Override
    public List<JTypeSource> sourcesDefining(String binaryName) {
        List<JTypeSource> out = new ArrayList<JTypeSource>(1);
        for (JTypeSource s : sources) {
            if (s.contains(binaryName)) {
                out.add(s);
            }
        }
        return out;
    }

    @Override
    public void invalidate() {
        classes.clear();
        packageExists.clear();
        listings.clear();
        failures.clear();
    }

    @Override
    public void invalidate(String binaryName) {
        classes.remove(binaryName);
        failures.remove(binaryName);
        int dot = binaryName.lastIndexOf('.');
        String pkg = dot < 0 ? "" : binaryName.substring(0, dot);
        packageExists.remove(pkg);
        listings.remove("+" + pkg);
        listings.remove("-" + pkg);
    }

    @Override
    public JTypeRepositoryStats stats() {
        Map<String, String> f = new LinkedHashMap<String, String>(failures);
        return new JTypeRepositoryStats(hits.get(), negativeHits.get(), loads.get(), bytesRead.get(), parseNanos.get(), f);
    }
}
