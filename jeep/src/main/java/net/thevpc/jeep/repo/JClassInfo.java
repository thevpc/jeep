package net.thevpc.jeep.repo;

/**
 * Immutable description of a class read from a class file. Method bodies are never kept.
 * All class names are dotted binary names ({@code java.util.Map$Entry}); descriptors and
 * generic signatures are kept in their JVM form.
 */
public final class JClassInfo {
    private final String name;
    private final int access;
    private final String superName;
    private final String[] interfaces;
    private final String signature;
    private final JFieldInfo[] fields;
    private final JMethodInfo[] methods;
    private final JAnnotationInfo[] annotations;
    private final JInnerClassInfo[] innerClasses;
    private final String sourceFile;
    private final int major;
    private final int minor;
    private final String[] permittedSubclasses;
    private final String nestHost;
    private final boolean deprecated;

    public JClassInfo(String name, int access, String superName, String[] interfaces, String signature,
                      JFieldInfo[] fields, JMethodInfo[] methods, JAnnotationInfo[] annotations,
                      JInnerClassInfo[] innerClasses, String sourceFile, int major, int minor,
                      String[] permittedSubclasses, String nestHost, boolean deprecated) {
        this.name = name;
        this.access = access;
        this.superName = superName;
        this.interfaces = interfaces;
        this.signature = signature;
        this.fields = fields;
        this.methods = methods;
        this.annotations = annotations;
        this.innerClasses = innerClasses;
        this.sourceFile = sourceFile;
        this.major = major;
        this.minor = minor;
        this.permittedSubclasses = permittedSubclasses;
        this.nestHost = nestHost;
        this.deprecated = deprecated;
    }

    public String getName() {
        return name;
    }

    public String getPackageName() {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(0, i);
    }

    /** @return class-level flags exactly as stored (a member class may be private or static only in {@link #getEffectiveAccess()}) */
    public int getAccess() {
        return access;
    }

    /** @return flags as declared in source: for a member class the InnerClasses entry wins */
    public int getEffectiveAccess() {
        JInnerClassInfo self = getSelfInnerEntry();
        return self == null ? access : self.getAccess();
    }

    public String getSuperName() {
        return superName;
    }

    public String[] getInterfaces() {
        return interfaces.clone();
    }

    public String getSignature() {
        return signature;
    }

    public JFieldInfo[] getFields() {
        return fields.clone();
    }

    public JMethodInfo[] getMethods() {
        return methods.clone();
    }

    public JAnnotationInfo[] getAnnotations() {
        return annotations.clone();
    }

    /** @return the annotation of this type, or null */
    public JAnnotationInfo getAnnotation(String typeName) {
        for (JAnnotationInfo a : annotations) {
            if (a.getTypeName().equals(typeName)) {
                return a;
            }
        }
        return null;
    }

    public boolean hasAnnotation(String typeName) {
        return getAnnotation(typeName) != null;
    }

    public JInnerClassInfo[] getInnerClasses() {
        return innerClasses.clone();
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public int getMajorVersion() {
        return major;
    }

    public int getMinorVersion() {
        return minor;
    }

    /** @return permitted direct subclasses of a sealed type, empty when not sealed */
    public String[] getPermittedSubclasses() {
        return permittedSubclasses.clone();
    }

    public String getNestHost() {
        return nestHost;
    }

    public boolean isDeprecated() {
        return deprecated;
    }

    public boolean isInterface() {
        return (access & JClassAccess.INTERFACE) != 0;
    }

    public boolean isAnnotation() {
        return (access & JClassAccess.ANNOTATION) != 0;
    }

    public boolean isEnum() {
        return (access & JClassAccess.ENUM) != 0;
    }

    public boolean isAbstract() {
        return (access & JClassAccess.ABSTRACT) != 0;
    }

    public boolean isFinal() {
        return (access & JClassAccess.FINAL) != 0;
    }

    public boolean isSynthetic() {
        return (access & JClassAccess.SYNTHETIC) != 0;
    }

    public boolean isRecord() {
        return "java.lang.Record".equals(superName);
    }

    public boolean isSealed() {
        return permittedSubclasses.length > 0;
    }

    /** @return true if this class is a member, local or anonymous class */
    public boolean isNested() {
        return getSelfInnerEntry() != null;
    }

    /** @return the enclosing class of a member class, else null */
    public String getOuterName() {
        JInnerClassInfo self = getSelfInnerEntry();
        return self == null ? null : self.getOuterName();
    }

    /** @return the source name of this class: simple name for nested, last segment for top-level */
    public String getSimpleName() {
        JInnerClassInfo self = getSelfInnerEntry();
        if (self != null) {
            return self.getSimpleName();
        }
        return name.substring(name.lastIndexOf('.') + 1);
    }

    private JInnerClassInfo getSelfInnerEntry() {
        for (JInnerClassInfo c : innerClasses) {
            if (c.getInnerName().equals(name)) {
                return c;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return name + " (" + fields.length + " fields, " + methods.length + " methods)";
    }
}
