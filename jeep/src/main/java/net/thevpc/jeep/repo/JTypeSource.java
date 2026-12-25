package net.thevpc.jeep.repo;

import java.io.Closeable;
import java.io.IOException;
import java.util.Set;

/**
 * A place class files can be read from: a jar, a directory of classes, or a JDK runtime image.
 * Names are dotted binary names ({@code java.util.Map$Entry}); a package is a dotted name
 * ({@code java.util}). Implementations must be thread safe and must not load classes.
 */
public interface JTypeSource extends Closeable {
    /** @return a stable human readable identity, used in diagnostics and cache keys */
    String id();

    /** @return true if a class with this binary name is present */
    boolean contains(String binaryName);

    /** @return the class file bytes, or null when absent */
    byte[] readClass(String binaryName) throws IOException;

    /** @return true if at least one class lives directly in this package */
    boolean hasPackage(String packageName);

    /**
     * @return simple binary names of the classes directly in a package, nested classes included
     * ({@code Map}, {@code Map$Entry}); empty when the package is unknown
     */
    Set<String> listPackage(String packageName);

    /** @return every package that holds at least one class; may be expensive for large sources */
    Set<String> packages();
}
