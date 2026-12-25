package net.thevpc.jeep.impl.types.host;

import net.thevpc.jeep.*;
import net.thevpc.jeep.core.types.DefaultJField;
import net.thevpc.jeep.impl.JTypesSPI;
import net.thevpc.jeep.impl.functions.JSignature;
import net.thevpc.jeep.impl.types.*;
import net.thevpc.jeep.repo.*;
import net.thevpc.jeep.util.JTypeUtils;
import net.thevpc.jeep.util.JeepPlatformUtils;

import java.util.*;
import java.util.function.Supplier;

/**
 * Builds {@link JType}s from class files instead of from loaded classes, the counterpart of
 * {@link HostHelper}. A type is created cheaply; supertypes, type parameters and members are
 * resolved when it is registered or first asked for them, and the class is never loaded unless a
 * member is run.
 * <p>
 * Differences with the reflection based types, on purpose: names of arguments come from the
 * MethodParameters attribute when present, constants of static final fields are served without
 * loading, synthetic and bridge members carry the matching modifier, annotation types are kind
 * ANNOTATION, class-retention annotations are listed too, and an enum or annotation value is
 * given as {@link JAnnotationInfo.EnumValue}.
 */
public final class ClassInfoHelper {
    private static final int TYPE_MASK = JClassAccess.PUBLIC | JClassAccess.PRIVATE | JClassAccess.PROTECTED
            | JClassAccess.STATIC | JClassAccess.FINAL | JClassAccess.INTERFACE | JClassAccess.ABSTRACT | JClassAccess.STRICT;
    private static final int FIELD_MASK = JClassAccess.PUBLIC | JClassAccess.PRIVATE | JClassAccess.PROTECTED
            | JClassAccess.STATIC | JClassAccess.FINAL | JClassAccess.VOLATILE | JClassAccess.TRANSIENT;
    private static final int METHOD_MASK = JClassAccess.PUBLIC | JClassAccess.PRIVATE | JClassAccess.PROTECTED
            | JClassAccess.STATIC | JClassAccess.FINAL | JClassAccess.SYNCHRONIZED | JClassAccess.NATIVE
            | JClassAccess.ABSTRACT | JClassAccess.STRICT;

    private ClassInfoHelper() {
    }

    public static DefaultJType createType(final JClassInfo info, final DefaultJTypes types, final JTypeRepository repo) {
        final Ctx c = new Ctx(info, types, repo);
        final DefaultJType jt = new DefaultJType(info.getName(), c.kind(), null, types);
        c.jt = jt;
        jt.setPackageName(info.getPackageName().isEmpty() ? null : info.getPackageName());
        jt.addModifiers(HostHelper.toJModifiers(info.getEffectiveAccess() & TYPE_MASK));
        if (info.isSynthetic()) {
            jt.addModifiers(DefaultJModifierList.SYNTHETIC);
        }
        jt.setPrimitiveType(false);
        jt.addOnPostRegister(new Runnable() {
            @Override
            public void run() {
                c.populate();
            }
        });
        return jt;
    }

    private static final class Scope {
        final Map<String, JTypeVariable> vars = new HashMap<String, JTypeVariable>();
        final Scope parent;

        Scope(Scope parent) {
            this.parent = parent;
        }

        JTypeVariable find(String name) {
            for (Scope s = this; s != null; s = s.parent) {
                JTypeVariable v = s.vars.get(name);
                if (v != null) {
                    return v;
                }
            }
            return null;
        }
    }

    private static final class Ctx {
        final JClassInfo info;
        final DefaultJTypes types;
        final JTypeRepository repo;
        final Scope classScope = new Scope(null);
        DefaultJType jt;

        Ctx(JClassInfo info, DefaultJTypes types, JTypeRepository repo) {
            this.info = info;
            this.types = types;
            this.repo = repo;
        }

        JTypeKind kind() {
            if (info.isAnnotation()) {
                return JTypeKind.ANNOTATION;
            }
            if (info.isEnum()) {
                return JTypeKind.ENUM;
            }
            if (info.isInterface()) {
                return JTypeKind.INTERFACE;
            }
            Set<String> seen = new HashSet<String>();
            JClassInfo cur = info;
            while (cur != null && seen.add(cur.getName())) {
                if ("java.lang.Throwable".equals(cur.getName())) {
                    return JTypeKind.EXCEPTION;
                }
                cur = cur.getSuperName() == null ? null : repo.find(cur.getSuperName());
            }
            return JTypeKind.CLASS;
        }

        // ---------------------------------------------------------------- type resolution

        JType resolveClass(String binaryName) {
            JTypesSPI spi = types;
            JType found = spi.getRegisteredOrAlias(binaryName);
            if (found != null) {
                return found;
            }
            JType created = spi.createHostType0(binaryName);
            if (created == null) {
                // not in the repository and not loadable: keep a bare placeholder so the type
                // still has an identity; it has no members
                created = spi.createMutableType0(binaryName, JTypeKind.CLASS);
            }
            JType again = spi.getRegisteredOrAlias(binaryName);
            if (again != null) {
                return again;
            }
            spi.registerType(created);
            return created;
        }

        JType resolve(JSignatures.Type t, Scope scope, JDeclaration decl) {
            if (t instanceof JSignatures.Prim) {
                return types.forName(((JSignatures.Prim) t).getName());
            }
            if (t instanceof JSignatures.Arr) {
                return resolve(((JSignatures.Arr) t).getComponent(), scope, decl).toArray();
            }
            if (t instanceof JSignatures.Var) {
                String name = ((JSignatures.Var) t).getName();
                JTypeVariable v = scope.find(name);
                if (v == null) {
                    for (JType d = jt.getDeclaringType(); d != null && v == null; d = d.getDeclaringType()) {
                        for (JTypeVariable dv : d.getTypeParameters()) {
                            if (dv.getName().equals(name)) {
                                v = dv;
                            }
                        }
                    }
                }
                if (v == null) {
                    v = (JTypeVariable) types.createVarType0(name, new JType[0], new JType[]{resolveClass("java.lang.Object")}, decl);
                }
                return v;
            }
            if (t instanceof JSignatures.Wild) {
                JSignatures.Wild w = (JSignatures.Wild) t;
                JType object = resolveClass("java.lang.Object");
                if (w.getKind() == '-') {
                    return types.createVarType0("?", new JType[]{resolve(w.getBound(), scope, decl)}, new JType[]{object}, decl);
                }
                if (w.getKind() == '+') {
                    return types.createVarType0("?", new JType[0], new JType[]{resolve(w.getBound(), scope, decl)}, decl);
                }
                return types.createVarType0("?", new JType[0], new JType[]{object}, decl);
            }
            JSignatures.Cls cls = (JSignatures.Cls) t;
            JType raw = resolveClass(cls.getBinaryName());
            JSignatures.Type[] args = cls.getArguments();
            if (args.length == 0) {
                return raw;
            }
            JType[] actual = new JType[args.length];
            for (int i = 0; i < args.length; i++) {
                actual[i] = resolve(args[i], scope, decl);
            }
            return types.findOrRegisterParameterizedType(raw, actual, raw.getDeclaringType());
        }

        JTypeVariable[] declareTypeParameters(JSignatures.TypeParam[] params, Scope scope, JDeclaration decl) {
            JTypeVariable[] out = new JTypeVariable[params.length];
            for (int i = 0; i < params.length; i++) {
                out[i] = (JTypeVariable) types.createVarType0(params[i].getName(), new JType[0], new JType[0], decl);
                scope.vars.put(params[i].getName(), out[i]);
            }
            for (int i = 0; i < params.length; i++) {
                JSignatures.Type[] bounds = params[i].getBounds();
                JType[] upper = new JType[Math.max(1, bounds.length)];
                if (bounds.length == 0) {
                    upper[0] = resolveClass("java.lang.Object");
                }
                for (int k = 0; k < bounds.length; k++) {
                    upper[k] = resolve(bounds[k], scope, decl);
                }
                ((DefaultJTypeVariable) out[i]).setUpperBounds(upper);
            }
            return out;
        }

        // ---------------------------------------------------------------- the type

        void populate() {
            final DefaultJType self = jt;
            JSignatures.ClassSig csig = info.getSignature() == null ? null : JSignatures.parseClass(info.getSignature());
            String outer = info.getOuterName();
            self.setDeclaringType(outer == null ? null : resolveClass(outer));
            JTypeVariable[] tp = csig == null ? new JTypeVariable[0] : declareTypeParameters(csig.getTypeParameters(), classScope, self);
            self.setTypeParameters(tp);
            // an interface has no super class: its class file names Object, reflection says null
            self.setSuperType(info.getSuperName() == null || info.isInterface() ? null : resolveClass(info.getSuperName()));

            Set<String> exports = new LinkedHashSet<String>();
            for (JTypesResolver r : types.resolvers()) {
                String[] e = r.resolveTypeExports(info);
                if (e != null) {
                    for (String s : e) {
                        if (s != null) {
                            exports.add(s);
                        }
                    }
                }
            }
            self.addExports(exports.toArray(new String[0]));

            self.fields.addSupplier(new Supplier<List<JField>>() {
                @Override
                public List<JField> get() {
                    List<JField> m = new ArrayList<JField>();
                    for (JFieldInfo f : info.getFields()) {
                        m.add(createField(f));
                    }
                    return m;
                }
            });
            self.methods.addSupplier(new Supplier<List<JMethod>>() {
                @Override
                public List<JMethod> get() {
                    List<JMethod> m = new ArrayList<JMethod>();
                    for (JMethodInfo mi : info.getMethods()) {
                        if (!mi.getName().startsWith("<")) {
                            m.add(createMethod(mi));
                        }
                    }
                    return m;
                }
            });
            self.constructors.addSupplier(new Supplier<List<JConstructor>>() {
                @Override
                public List<JConstructor> get() {
                    List<JConstructor> m = new ArrayList<JConstructor>();
                    for (JMethodInfo mi : info.getMethods()) {
                        if (mi.isConstructor()) {
                            m.add(createConstructor(mi));
                        }
                    }
                    return m;
                }
            });
            self.innerTypes.addSupplier(new Supplier<List<JType>>() {
                @Override
                public List<JType> get() {
                    List<JType> m = new ArrayList<JType>();
                    for (JInnerClassInfo ic : info.getInnerClasses()) {
                        if (info.getName().equals(ic.getOuterName()) && ic.getSimpleName() != null) {
                            m.add(resolveClass(ic.getInnerName()));
                        }
                    }
                    return m;
                }
            });
            self.interfaces.addSupplier(new Supplier<List<JType>>() {
                @Override
                public List<JType> get() {
                    List<JType> m = new ArrayList<JType>();
                    for (String i : info.getInterfaces()) {
                        m.add(resolveClass(i));
                    }
                    return m;
                }
            });

            String unboxed = unboxedOf(info.getName());
            if (unboxed != null) {
                self.setUnboxedType(types.forName(unboxed));
            }
            Map<String, Object> constants = new HashMap<String, Object>();
            for (JFieldInfo f : info.getFields()) {
                if (f.getConstantValue() != null && (f.getAccess() & JClassAccess.STATIC) != 0) {
                    constants.put(f.getName(), f.getConstantValue());
                }
            }
            self.setStaticObject(HostBridge.staticObject(types, self, info.getName(), constants));

            if (info.isAnnotation()) {
                self.annotationFields.addSupplier(new Supplier<List<JAnnotationField>>() {
                    @Override
                    public List<JAnnotationField> get() {
                        List<JAnnotationField> m = new ArrayList<JAnnotationField>();
                        for (JMethodInfo mi : info.getMethods()) {
                            if (!mi.getName().startsWith("<") && (mi.getAccess() & JClassAccess.STATIC) == 0
                                    && mi.getDescriptor().startsWith("()")) {
                                m.add(new DefaultJAnnotationField(mi.getName(), convertValue(mi.getDefaultValue()), self));
                            }
                        }
                        return m;
                    }
                });
            }
            for (JAnnotationInfo a : info.getAnnotations()) {
                self.addAnnotation(annotation(a));
            }
        }

        // ---------------------------------------------------------------- members

        JField createField(JFieldInfo f) {
            DefaultJField djf = new DefaultJField();
            djf.setName(f.getName());
            djf.setDeclaringType(jt);
            String sig = f.getSignature() != null ? f.getSignature() : f.getDescriptor();
            djf.setGenericType(resolve(JSignatures.parseField(sig), classScope, jt));
            for (JAnnotationInfo a : f.getAnnotations()) {
                djf.addAnnotation(annotation(a));
            }
            djf.addModifiers(HostHelper.toJModifiers(f.getAccess() & FIELD_MASK));
            if ((f.getAccess() & JClassAccess.SYNTHETIC) != 0) {
                djf.addModifiers(DefaultJModifierList.SYNTHETIC);
            }
            boolean isStatic = (f.getAccess() & JClassAccess.STATIC) != 0;
            djf.setGetter(HostBridge.getter(types, info.getName(), f.getName(), isStatic ? f.getConstantValue() : null));
            djf.setSetter(HostBridge.setter(types, info.getName(), f.getName()));
            return djf;
        }

        private JModifier[] memberModifiers(JMethodInfo mi) {
            List<JModifier> mods = new ArrayList<JModifier>(Arrays.asList(HostHelper.toJModifiers(mi.getAccess() & METHOD_MASK)));
            if ((mi.getAccess() & JClassAccess.SYNTHETIC) != 0) {
                mods.add(DefaultJModifierList.SYNTHETIC);
            }
            if ((mi.getAccess() & JClassAccess.BRIDGE) != 0 && !mi.isConstructor()) {
                mods.add(DefaultJModifierList.BRIDGE);
            }
            return mods.toArray(new JModifier[0]);
        }

        /** parameter types, the return type and the type variables, as the generic signature says */
        private Object[] shape(JMethodInfo mi, Scope scope, JDeclaration decl) {
            JSignatures.MethodSig desc = JSignatures.parseMethod(mi.getDescriptor());
            JSignatures.MethodSig sig = mi.getSignature() == null ? null : JSignatures.parseMethod(mi.getSignature());
            JTypeVariable[] tp = new JTypeVariable[0];
            if (sig != null) {
                tp = declareTypeParameters(sig.getTypeParameters(), scope, decl);
            }
            JSignatures.Type[] ptypes = sig != null && sig.getParameters().length == desc.getParameters().length
                    ? sig.getParameters() : desc.getParameters();
            JType[] params = new JType[ptypes.length];
            for (int i = 0; i < params.length; i++) {
                params[i] = resolve(ptypes[i], scope, decl);
            }
            JType ret = resolve(sig != null ? sig.getReturnType() : desc.getReturnType(), scope, decl);
            return new Object[]{params, ret, tp};
        }

        private String[] argNames(JMethodInfo mi, int count) {
            String[] given = mi.getParameterNames();
            String[] out = new String[count];
            for (int i = 0; i < count; i++) {
                out[i] = given != null && given.length == count && given[i] != null ? given[i] : "arg" + i;
            }
            return out;
        }

        private JSignature overridden(String resolverResult, JMethodInfo mi) {
            String s = resolverResult;
            if (s == null) {
                JAnnotationInfo ann = mi.getAnnotation(JSig.class.getName());
                if (ann != null && ann.getValue("value") instanceof String) {
                    s = (String) ann.getValue("value");
                }
            }
            return s == null ? null : JSignature.of(types, s);
        }

        private void check(JSignature generic, JType[] params) {
            if (generic.argTypes().length != params.length) {
                throw new IllegalArgumentException("Method parameters mismatch");
            }
            for (int i = 0; i < params.length; i++) {
                if (!params[i].typeName().name().equals(generic.argType(i).getName())) {
                    throw new IllegalArgumentException("Method parameters mismatch");
                }
            }
        }

        JRawMethod createMethod(JMethodInfo mi) {
            DefaultJRawMethod m = new DefaultJRawMethod();
            m.setDeclaringType(jt);
            for (JAnnotationInfo a : mi.getAnnotations()) {
                m.addAnnotation(annotation(a));
            }
            m.addModifiers(memberModifiers(mi));
            m.setDefaultMethod(info.isInterface() && (mi.getAccess() & (JClassAccess.ABSTRACT | JClassAccess.STATIC | JClassAccess.PRIVATE)) == 0);
            String fromResolver = null;
            for (JTypesResolver r : types.resolvers()) {
                fromResolver = r.resolveMethodSignature(info, mi);
                if (fromResolver != null) {
                    break;
                }
            }
            JSignature generic = overridden(fromResolver, mi);
            Scope scope = new Scope(classScope);
            Object[] shape = shape(mi, scope, m);
            JType[] params = (JType[]) shape[0];
            boolean varargs = (mi.getAccess() & JClassAccess.VARARGS) != 0;
            m.setArgNames(argNames(mi, params.length));
            m.setGenericReturnType((JType) shape[1]);
            m.setTypeParameters((JTypeVariable[]) shape[2]);
            if (generic != null) {
                check(generic, params);
            } else {
                generic = new JSignature(mi.getName(), params, varargs);
            }
            m.setGenericSignature(generic);
            m.setHandler(HostBridge.method(types, info.getName(), mi.getName(), mi.getDescriptor()));
            return m;
        }

        JConstructor createConstructor(JMethodInfo mi) {
            DefaultJConstructor m = new DefaultJConstructor();
            m.setDeclaringType(jt);
            for (JAnnotationInfo a : mi.getAnnotations()) {
                m.addAnnotation(annotation(a));
            }
            m.addModifiers(HostHelper.toJModifiers(mi.getAccess() & METHOD_MASK));
            String fromResolver = null;
            for (JTypesResolver r : types.resolvers()) {
                fromResolver = r.resolveConstructorSignature(info, mi);
                if (fromResolver != null) {
                    break;
                }
            }
            JSignature generic = overridden(fromResolver, mi);
            Scope scope = new Scope(classScope);
            Object[] shape = shape(mi, scope, m);
            JType[] params = (JType[]) shape[0];
            m.setArgNames(argNames(mi, params.length));
            if (generic != null) {
                check(generic, params);
            } else {
                generic = new JSignature(info.getName(), params, (mi.getAccess() & JClassAccess.VARARGS) != 0);
            }
            m.setGenericSignature(generic);
            m.setHandler(HostBridge.constructor(types, info.getName(), mi.getDescriptor()));
            return m;
        }

        // ---------------------------------------------------------------- annotations

        Object convertValue(Object v) {
            if (v instanceof JAnnotationInfo) {
                return annotation((JAnnotationInfo) v);
            }
            if (v instanceof JAnnotationInfo.ClassValue) {
                return resolve(JSignatures.parseField(((JAnnotationInfo.ClassValue) v).getDescriptor()), classScope, jt);
            }
            if (v instanceof Object[]) {
                Object[] a = (Object[]) v;
                Object[] out = new Object[a.length];
                for (int i = 0; i < a.length; i++) {
                    out[i] = convertValue(a[i]);
                }
                return out;
            }
            return v;
        }

        JAnnotationInstance annotation(JAnnotationInfo a) {
            DefaultJAnnotationInstance i = new DefaultJAnnotationInstance();
            JType annType = resolveClass(a.getTypeName());
            i.setName(a.getTypeName());
            i.setAnnotationType(annType);
            for (JAnnotationField f : annType.getAnnotationFields()) {
                Object explicit = a.getValues().get(f.getName());
                Object value = a.getValues().containsKey(f.getName()) ? convertValue(explicit) : f.getDefaultValue();
                i.add(new DefaultJAnnotationInstanceField(f, f.getName(), value, f.getDefaultValue()));
            }
            return i;
        }

        private static String unboxedOf(String binaryName) {
            for (Map.Entry<Class, Class> e : JeepPlatformUtils.REF_TO_PRIMITIVE_TYPES.entrySet()) {
                if (e.getKey().getName().equals(binaryName)) {
                    return e.getValue().getName();
                }
            }
            return null;
        }
    }
}
