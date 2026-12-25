package net.thevpc.jeep.repo;

import java.util.Arrays;

public final class JMethodInfo {
    private final String name;
    private final String descriptor;
    private final String signature;
    private final int access;
    private final String[] exceptions;
    private final JAnnotationInfo[] annotations;
    private final boolean deprecated;
    private final Object defaultValue;
    private final String[] parameterNames;

    public JMethodInfo(String name, String descriptor, String signature, int access, String[] exceptions, JAnnotationInfo[] annotations, boolean deprecated,
                       Object defaultValue, String[] parameterNames) {
        this.name = name;
        this.descriptor = descriptor;
        this.signature = signature;
        this.access = access;
        this.exceptions = exceptions;
        this.annotations = annotations;
        this.deprecated = deprecated;
        this.defaultValue = defaultValue;
        this.parameterNames = parameterNames;
    }

    /** @return method name; {@code <init>} for constructors, {@code <clinit>} for the static initializer */
    public String getName() {
        return name;
    }

    /** @return JVM descriptor, for example {@code (I)Ljava/lang/String;} */
    public String getDescriptor() {
        return descriptor;
    }

    /** @return generic signature, or null when the method is not generic */
    public String getSignature() {
        return signature;
    }

    public int getAccess() {
        return access;
    }

    /** @return dotted names of the declared thrown types */
    public String[] getExceptions() {
        return exceptions.clone();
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

    public boolean isDeprecated() {
        return deprecated;
    }

    /** @return the default value of an annotation element (same value kinds as {@link JAnnotationInfo}), or null */
    public Object getDefaultValue() {
        return defaultValue;
    }

    /**
     * @return parameter names from the MethodParameters attribute (class compiled with
     * {@code -parameters}); null when absent, individual entries may be null
     */
    public String[] getParameterNames() {
        return parameterNames == null ? null : parameterNames.clone();
    }

    public boolean isConstructor() {
        return "<init>".equals(name);
    }

    @Override
    public String toString() {
        return name + descriptor + (annotations.length > 0 ? Arrays.toString(annotations) : "");
    }
}
