package net.thevpc.jeep.repo;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An annotation as stored in a class file: its type and the explicitly written element values.
 * Element values are: boxed primitives ({@code Byte, Character, Short, Integer, Long, Float,
 * Double, Boolean}), {@code String}, {@link EnumValue}, {@link ClassValue}, a nested
 * {@code JAnnotationInfo}, or {@code Object[]} of those. Defaults declared by the annotation
 * type are not applied here (see {@link JMethodInfo#getDefaultValue()}).
 */
public final class JAnnotationInfo {
    private final String typeName;
    private final boolean runtimeVisible;
    private final Map<String, Object> values;

    public JAnnotationInfo(String typeName, boolean runtimeVisible, Map<String, Object> values) {
        this.typeName = typeName;
        this.runtimeVisible = runtimeVisible;
        this.values = Collections.unmodifiableMap(new LinkedHashMap<String, Object>(values));
    }

    /** @return dotted binary name of the annotation type */
    public String getTypeName() {
        return typeName;
    }

    /** @return true for RUNTIME retention, false for CLASS retention (SOURCE is never stored) */
    public boolean isRuntimeVisible() {
        return runtimeVisible;
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public Object getValue(String element) {
        return values.get(element);
    }

    @Override
    public String toString() {
        return "@" + typeName + (values.isEmpty() ? "" : values.toString());
    }

    public static final class EnumValue {
        private final String typeName;
        private final String constantName;

        public EnumValue(String typeName, String constantName) {
            this.typeName = typeName;
            this.constantName = constantName;
        }

        public String getTypeName() {
            return typeName;
        }

        public String getConstantName() {
            return constantName;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof EnumValue && ((EnumValue) o).typeName.equals(typeName) && ((EnumValue) o).constantName.equals(constantName);
        }

        @Override
        public int hashCode() {
            return typeName.hashCode() * 31 + constantName.hashCode();
        }

        @Override
        public String toString() {
            return typeName + "." + constantName;
        }
    }

    public static final class ClassValue {
        private final String descriptor;

        public ClassValue(String descriptor) {
            this.descriptor = descriptor;
        }

        /** @return a field descriptor, or {@code V} for {@code void.class} */
        public String getDescriptor() {
            return descriptor;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ClassValue && ((ClassValue) o).descriptor.equals(descriptor);
        }

        @Override
        public int hashCode() {
            return descriptor.hashCode();
        }

        @Override
        public String toString() {
            return descriptor + ".class";
        }
    }
}
