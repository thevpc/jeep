package net.thevpc.jeep.repo;

/**
 * One row of the InnerClasses attribute. Names are dotted binary names ({@code java.util.Map$Entry}).
 */
public final class JInnerClassInfo {
    private final String innerName;
    private final String outerName;
    private final String simpleName;
    private final int access;

    public JInnerClassInfo(String innerName, String outerName, String simpleName, int access) {
        this.innerName = innerName;
        this.outerName = outerName;
        this.simpleName = simpleName;
        this.access = access;
    }

    public String getInnerName() {
        return innerName;
    }

    /** @return enclosing class, or null for local and anonymous classes */
    public String getOuterName() {
        return outerName;
    }

    /** @return source simple name, or null for anonymous classes */
    public String getSimpleName() {
        return simpleName;
    }

    public int getAccess() {
        return access;
    }

    @Override
    public String toString() {
        return innerName + " in " + outerName + " as " + simpleName;
    }
}
