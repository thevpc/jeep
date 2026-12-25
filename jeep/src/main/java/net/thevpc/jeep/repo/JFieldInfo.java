package net.thevpc.jeep.repo;

import java.util.Arrays;

public final class JFieldInfo {
    private final String name;
    private final String descriptor;
    private final String signature;
    private final int access;
    private final Object constantValue;
    private final JAnnotationInfo[] annotations;
    private final boolean deprecated;

    public JFieldInfo(String name, String descriptor, String signature, int access, Object constantValue, JAnnotationInfo[] annotations, boolean deprecated) {
        this.name = name;
        this.descriptor = descriptor;
        this.signature = signature;
        this.access = access;
        this.constantValue = constantValue;
        this.annotations = annotations;
        this.deprecated = deprecated;
    }

    public String getName() {
        return name;
    }

    /** @return JVM descriptor, for example {@code Ljava/util/List;} */
    public String getDescriptor() {
        return descriptor;
    }

    /** @return generic signature, or null when the type is not generic */
    public String getSignature() {
        return signature;
    }

    public int getAccess() {
        return access;
    }

    /** @return Integer, Long, Float, Double or String for a constant field, else null */
    public Object getConstantValue() {
        return constantValue;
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

    @Override
    public String toString() {
        return name + ":" + descriptor + (annotations.length > 0 ? Arrays.toString(annotations) : "");
    }
}
