package net.thevpc.jeep.repo;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser for JVM descriptors and generic signatures (JVMS 4.3 and 4.7.9.1) into a small syntax
 * tree. Descriptors are the non-generic subset, so one parser reads both.
 */
public final class JSignatures {
    private JSignatures() {
    }

    public abstract static class Type {
    }

    /** a primitive type or {@code void}; the code is the descriptor character */
    public static final class Prim extends Type {
        private final char code;

        Prim(char code) {
            this.code = code;
        }

        public char getCode() {
            return code;
        }

        public String getName() {
            switch (code) {
                case 'B':
                    return "byte";
                case 'C':
                    return "char";
                case 'D':
                    return "double";
                case 'F':
                    return "float";
                case 'I':
                    return "int";
                case 'J':
                    return "long";
                case 'S':
                    return "short";
                case 'Z':
                    return "boolean";
                default:
                    return "void";
            }
        }

        @Override
        public String toString() {
            return getName();
        }
    }

    public static final class Var extends Type {
        private final String name;

        Var(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class Arr extends Type {
        private final Type component;

        Arr(Type component) {
            this.component = component;
        }

        public Type getComponent() {
            return component;
        }

        @Override
        public String toString() {
            return component + "[]";
        }
    }

    /**
     * A class type with the type arguments of its last segment. {@code outer} is the enclosing
     * parameterized type when the signature wrote one ({@code Map<K,V>.Entry<K,V>}), else null.
     */
    public static final class Cls extends Type {
        private final String binaryName;
        private final Type[] args;
        private final Cls outer;

        Cls(String binaryName, Type[] args, Cls outer) {
            this.binaryName = binaryName;
            this.args = args;
            this.outer = outer;
        }

        /** @return dotted binary name, {@code java.util.Map$Entry} */
        public String getBinaryName() {
            return binaryName;
        }

        public Type[] getArguments() {
            return args.clone();
        }

        public Cls getOuter() {
            return outer;
        }

        @Override
        public String toString() {
            if (args.length == 0) {
                return binaryName;
            }
            StringBuilder sb = new StringBuilder(binaryName).append('<');
            for (int i = 0; i < args.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(args[i]);
            }
            return sb.append('>').toString();
        }
    }

    /** a wildcard type argument: kind {@code *} (unbounded), {@code +} (extends) or {@code -} (super) */
    public static final class Wild extends Type {
        private final char kind;
        private final Type bound;

        Wild(char kind, Type bound) {
            this.kind = kind;
            this.bound = bound;
        }

        public char getKind() {
            return kind;
        }

        public Type getBound() {
            return bound;
        }

        @Override
        public String toString() {
            return kind == '*' ? "?" : (kind == '+' ? "? extends " : "? super ") + bound;
        }
    }

    public static final class TypeParam {
        private final String name;
        private final Type classBound;
        private final Type[] interfaceBounds;

        TypeParam(String name, Type classBound, Type[] interfaceBounds) {
            this.name = name;
            this.classBound = classBound;
            this.interfaceBounds = interfaceBounds;
        }

        public String getName() {
            return name;
        }

        /** @return the class bound, or null when the first bound is an interface */
        public Type getClassBound() {
            return classBound;
        }

        public Type[] getInterfaceBounds() {
            return interfaceBounds.clone();
        }

        /** @return every bound in declaration order */
        public Type[] getBounds() {
            List<Type> all = new ArrayList<Type>();
            if (classBound != null) {
                all.add(classBound);
            }
            for (Type t : interfaceBounds) {
                all.add(t);
            }
            return all.toArray(new Type[0]);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public static final class ClassSig {
        private final TypeParam[] typeParams;
        private final Type superclass;
        private final Type[] interfaces;

        ClassSig(TypeParam[] typeParams, Type superclass, Type[] interfaces) {
            this.typeParams = typeParams;
            this.superclass = superclass;
            this.interfaces = interfaces;
        }

        public TypeParam[] getTypeParameters() {
            return typeParams.clone();
        }

        public Type getSuperclass() {
            return superclass;
        }

        public Type[] getInterfaces() {
            return interfaces.clone();
        }
    }

    public static final class MethodSig {
        private final TypeParam[] typeParams;
        private final Type[] params;
        private final Type returnType;
        private final Type[] throwsTypes;

        MethodSig(TypeParam[] typeParams, Type[] params, Type returnType, Type[] throwsTypes) {
            this.typeParams = typeParams;
            this.params = params;
            this.returnType = returnType;
            this.throwsTypes = throwsTypes;
        }

        public TypeParam[] getTypeParameters() {
            return typeParams.clone();
        }

        public Type[] getParameters() {
            return params.clone();
        }

        public Type getReturnType() {
            return returnType;
        }

        /** @return the thrown types written in the signature (empty when it declares none; use the Exceptions attribute then) */
        public Type[] getThrows() {
            return throwsTypes.clone();
        }
    }

    public static Type parseField(String signature) {
        Parser p = new Parser(signature);
        Type t = p.type();
        p.end();
        return t;
    }

    public static ClassSig parseClass(String signature) {
        Parser p = new Parser(signature);
        TypeParam[] tp = p.typeParams();
        Type sup = p.type();
        List<Type> itf = new ArrayList<Type>();
        while (!p.atEnd()) {
            itf.add(p.type());
        }
        return new ClassSig(tp, sup, itf.toArray(new Type[0]));
    }

    public static MethodSig parseMethod(String signature) {
        Parser p = new Parser(signature);
        TypeParam[] tp = p.typeParams();
        p.expect('(');
        List<Type> params = new ArrayList<Type>();
        while (p.peek() != ')') {
            params.add(p.type());
        }
        p.expect(')');
        Type ret = p.type();
        List<Type> thr = new ArrayList<Type>();
        while (!p.atEnd()) {
            p.expect('^');
            thr.add(p.type());
        }
        return new MethodSig(tp, params.toArray(new Type[0]), ret, thr.toArray(new Type[0]));
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s;
        }

        boolean atEnd() {
            return i >= s.length();
        }

        char peek() {
            if (atEnd()) {
                throw error("unexpected end");
            }
            return s.charAt(i);
        }

        void expect(char c) {
            if (peek() != c) {
                throw error("expected '" + c + "'");
            }
            i++;
        }

        void end() {
            if (!atEnd()) {
                throw error("trailing characters");
            }
        }

        IllegalArgumentException error(String m) {
            return new IllegalArgumentException("bad signature '" + s + "' at " + i + ": " + m);
        }

        TypeParam[] typeParams() {
            if (atEnd() || s.charAt(i) != '<') {
                return new TypeParam[0];
            }
            i++;
            List<TypeParam> out = new ArrayList<TypeParam>();
            while (peek() != '>') {
                int colon = s.indexOf(':', i);
                if (colon < 0) {
                    throw error("type parameter without bound");
                }
                String name = s.substring(i, colon);
                i = colon;
                Type classBound = null;
                List<Type> itf = new ArrayList<Type>();
                i++;
                if (peek() != ':') {
                    classBound = type();
                }
                while (peek() == ':') {
                    i++;
                    itf.add(type());
                }
                out.add(new TypeParam(name, classBound, itf.toArray(new Type[0])));
            }
            i++;
            return out.toArray(new TypeParam[0]);
        }

        Type type() {
            char c = peek();
            switch (c) {
                case 'B':
                case 'C':
                case 'D':
                case 'F':
                case 'I':
                case 'J':
                case 'S':
                case 'Z':
                case 'V':
                    i++;
                    return new Prim(c);
                case 'T': {
                    int semi = s.indexOf(';', i);
                    if (semi < 0) {
                        throw error("unterminated type variable");
                    }
                    String name = s.substring(i + 1, semi);
                    i = semi + 1;
                    return new Var(name);
                }
                case '[':
                    i++;
                    return new Arr(type());
                case 'L':
                    return classType();
                default:
                    throw error("unexpected '" + c + "'");
            }
        }

        Type classType() {
            i++;
            int start = i;
            while (peek() != '<' && s.charAt(i) != ';' && s.charAt(i) != '.') {
                i++;
            }
            Cls cur = new Cls(s.substring(start, i).replace('/', '.'), typeArgsIfAny(), null);
            while (peek() == '.') {
                i++;
                start = i;
                while (peek() != '<' && s.charAt(i) != ';' && s.charAt(i) != '.') {
                    i++;
                }
                cur = new Cls(cur.getBinaryName() + "$" + s.substring(start, i), typeArgsIfAny(), cur);
            }
            expect(';');
            return cur;
        }

        Type[] typeArgsIfAny() {
            if (peek() != '<') {
                return new Type[0];
            }
            i++;
            List<Type> out = new ArrayList<Type>();
            while (peek() != '>') {
                char c = peek();
                if (c == '*') {
                    i++;
                    out.add(new Wild('*', null));
                } else if (c == '+' || c == '-') {
                    i++;
                    out.add(new Wild(c, type()));
                } else {
                    out.add(type());
                }
            }
            i++;
            return out.toArray(new Type[0]);
        }
    }
}
