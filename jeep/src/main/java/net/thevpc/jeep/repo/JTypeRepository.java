package net.thevpc.jeep.repo;

import java.util.List;
import java.util.Set;

/**
 * The classes visible to a compilation, from the platform and from libraries, read from class
 * files without loading them. Sources are consulted in order and the first one that holds a
 * name wins, like a class path; use {@link #sourcesDefining(String)} to find what a name hides.
 * Implementations are thread safe.
 */
public interface JTypeRepository {
    /** @return the sources in resolution order */
    List<JTypeSource> sources();

    /**
     * @param binaryName dotted binary name, {@code java.util.Map$Entry}
     * @return the class, or null when no source defines it (or its bytes are unreadable, see
     * {@link JTypeRepositoryStats#getFailures()})
     */
    JClassInfo find(String binaryName);

    /**
     * Resolves a canonical (source) name such as {@code java.util.Map.Entry}: the longest package
     * prefix wins, the remaining segments are nested classes.
     *
     * @return the class, or null
     */
    JClassInfo findCanonical(String canonicalName);

    boolean contains(String binaryName);

    /**
     * @return the class file bytes from the first source that defines the name, or null; for
     * consumers that have their own class-file reader (an ASM based indexer, for example) and only
     * want the repository for discovery and ordering
     */
    byte[] findClassBytes(String binaryName);

    /** @return every package that holds at least one class, over all sources */
    Set<String> packages();

    boolean hasPackage(String packageName);

    /**
     * @param includeNested keep names such as {@code Map$Entry}; without it only top-level
     *                      classes are returned, which is what a wildcard import brings in
     * @return simple names of the classes directly in the package, over all sources
     */
    Set<String> typesInPackage(String packageName, boolean includeNested);

    /** @return the sources that define the name, in resolution order; the first one is the visible one */
    List<JTypeSource> sourcesDefining(String binaryName);

    /** Forgets everything cached, for example after a build changed a directory source. */
    void invalidate();

    /** Forgets one name, including a cached absence. */
    void invalidate(String binaryName);

    JTypeRepositoryStats stats();
}
