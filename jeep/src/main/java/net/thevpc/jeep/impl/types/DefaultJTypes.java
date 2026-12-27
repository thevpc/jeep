package net.thevpc.jeep.impl.types;

import net.thevpc.jeep.*;
import net.thevpc.jeep.impl.types.host.*;
import net.thevpc.jeep.core.types.DefaultTypeName;
import net.thevpc.jeep.core.types.JTypeNameBounded;
import net.thevpc.jeep.impl.JTypesSPI;
import net.thevpc.jeep.repo.JClassInfo;
import net.thevpc.jeep.repo.JTypeRepository;

import java.lang.reflect.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

public class DefaultJTypes implements JTypes, JTypesSPI {
    private final ClassLoader hostClassLoader;
    private final JTypes parent;
    private final JTypeMap typesMap = new JTypeMap();
    private final Map<String, JType> aliases = new HashMap<>();
    private final List<JTypesLoader> loaders = new ArrayList<>();
    private final List<JTypesResolver> resolvers = new ArrayList<>();
    private Map<Type, JType> pending=new HashMap<>();
    private JTypeRepository repository;
    public DefaultJTypes() {
        this((JTypes) null, null);
    }

    public DefaultJTypes(JContext context, ClassLoader hostClassLoader) {
        this(
                context.parent() == null ? null : context.parent().types(),
                hostClassLoader
        );
    }

    public DefaultJTypes(JTypes parent, ClassLoader hostClassLoader) {
        this.parent = parent;
        this.hostClassLoader = hostClassLoader != null ? hostClassLoader : Thread.currentThread().getContextClassLoader();
//        if (parent == null) {
        //register null type...
        JType nullType0 = createNullType0();
        if (nullType0 != null) {
            registerType(nullType0);
        }
//        }
    }

    @Override
    public ClassLoader hostClassLoader() {
        return hostClassLoader;
    }

    /**
     * Declares where class files are read from. Once set, a type that is not already registered
     * is described from its class file, without loading the class; classes the repository does
     * not know are still found through the host class loader.
     */
    public DefaultJTypes setRepository(JTypeRepository repository) {
        this.repository = repository;
        return this;
    }

    /** @return the repository of this instance, else the one of its parent, else null */
    public JTypeRepository getRepository() {
        if (repository != null) {
            return repository;
        }
        return parent instanceof DefaultJTypes ? ((DefaultJTypes) parent).getRepository() : null;
    }

    /** @return a type described from its class file, or null when the repository has no such class */
    public JType createRepositoryType0(String binaryName) {
        JTypeRepository repo = getRepository();
        if (repo == null) {
            return null;
        }
        JClassInfo info = repo.find(binaryName);
        if (info == null) {
            info = repo.findCanonical(binaryName);
        }
        return info == null ? null : ClassInfoHelper.createType(info, this, repo);
    }

    @Override
    public JTypesResolver[] resolvers() {
        LinkedHashSet<JTypesResolver> all = new LinkedHashSet<>(resolvers);
        if (parent != null) {
            all.addAll(Arrays.asList(parent.resolvers()));
        }
        return all.toArray(new JTypesResolver[0]);
    }

    @Override
    public void addResolver(JTypesResolver r) {
        if (r != null) {
            resolvers.add(r);
        }
    }

    @Override
    public JTypesLoader[] loaders() {
        return loaders.toArray(new JTypesLoader[0]);
    }

    @Override
    public void addLoader(JTypesLoader loader) {
        loaders.add(loader);
    }

    @Override
    public void removeLoader(JTypesLoader loader) {
        loaders.remove(loader);
    }

    @Override
    public JTypeName parseName(String name) {
        return DefaultTypeName.of(name);
    }

    @Override
    public JType[] forName(String[] names) {
        JType[] jTypes = new JType[names.length];
        for (int i = 0; i < jTypes.length; i++) {
            jTypes[i] = forName(names[i]);
        }
        return jTypes;
    }

    @Override
    public JType forName(String name, JDeclaration enclosingDeclaration) {
        JType t = forNameOrNull(name, enclosingDeclaration);
        if (t == null) {
            throw new JParseException("type not found " + name);
        }
        return t;
    }

//    @Override
//    public JType forName(String name, int arrayDim) {
//        if (arrayDim < 0) {
//            throw new IllegalArgumentException("Negative Array Dimension");
//        }
//        JType n = forName(name);
//        if (arrayDim == 0) {
//            return n;
//        }
//        JType root = n;
//        if (n.isArray()) {
//            root = n.rootComponentType();
//            arrayDim += n.arrayDimension();
//        }
//        return ((AbstractJType) root).toArrayImpl(arrayDim);
//    }

    @Override
    public JType forName(String name) {
        JType t = forNameOrNull(name);
        if (t == null) {
            throw new JParseException("type not found " + name);
        }
        return t;
    }

    @Override
    public JType forNameOrNull(String name) {
        return forNameOrNull(name, null);
    }

    @Override
    public JType forNameOrNull(String name, JDeclaration enclosingDeclaration) {
        JTypeName tn = parseName(name);
        return forNameOrNull(tn, enclosingDeclaration);
    }

//    @Override
//    @Deprecated
//    public JType[] forName(Type[] clazz) {
//        return forName(clazz, null);
//    }

//    @Override
//    @Deprecated
//    public JType[] forName(Type[] names, JDeclaration declaration) {
//        JType[] jTypes = new JType[names.length];
//        for (int i = 0; i < jTypes.length; i++) {
//            jTypes[i] = forName(names[i], declaration);
//        }
//        return jTypes;
//    }

//    @Override
//    @Deprecated
//    public JType[] forNameOrVar(Type[] names, JDeclaration declaration) {
//        JType[] jTypes = new JType[names.length];
//        for (int i = 0; i < jTypes.length; i++) {
//            jTypes[i] = forNameOrVar(names[i], declaration);
//        }
//        return jTypes;
//    }

//    @Override
//    @Deprecated
//    public JType forName(Type ctype) {
//        return (JType) forNameOrVar(ctype, null);
//    }

//    @Override
//    @Deprecated
//    public JType forName(Type ctype, JDeclaration declaration) {
//        return (JType) forNameOrVar(ctype, declaration);
//    }

//    @Override
//    @Deprecated
//    public JType forNameOrVar(Type ctype, JDeclaration declaration) {
//        if (ctype instanceof Class) {
//            Class clazz = (Class) ctype;
//            if (clazz.isArray()) {
//                return forName(clazz.getComponentType(), declaration).toArray();
//            }
//            JType found = getRegisteredOrAlias(getCanonicalTypeName(ctype));
//            if (found != null) {
//                return found;
//            }
//            //each context should have its proper types repository...
//            //so wont inherit parent's

    /// /            if (parent != null) {
    /// /                found = parent.forName(ctype, declaration);
    /// /                if (found != null) {
    /// /                    return found;
    /// /                }
    /// /            }
//            found = new HostJRawType((Class) ctype, this);
//            registerType(found);
//            return found;
//        } else if (ctype instanceof ParameterizedType) {
//            ParameterizedType pt = (ParameterizedType) ctype;
//            Type rawType = pt.getRawType();
//            JType rootRaw = forNameOrVar(rawType, declaration);
//            return new JParameterizedTypeImpl(
//                    rootRaw,
//                    forNameOrVar(pt.getActualTypeArguments(), declaration),
//                    rootRaw.declaringType(),
//                    this
//            );
//        } else if (ctype instanceof TypeVariable) {
//            TypeVariable tv = (TypeVariable) ctype;
//            return new DefaultJTypeVariable(
//                    tv.getName(),
//                    new JType[0],
//                    forNameOrVar(tv.getBounds(),declaration),
//                    declaration,this
//            );
//        } else if (ctype instanceof WildcardType) {
//            WildcardType tv = (WildcardType) ctype;
//            return new DefaultJTypeVariable(
//                    "?",
//                    forNameOrVar(tv.getLowerBounds(),declaration),
//                    forNameOrVar(tv.getUpperBounds(),declaration),
//                    declaration,this
//            );
//        } else if (ctype instanceof GenericArrayType) {
//            Type c = ((GenericArrayType) ctype).getGenericComponentType();
//            return forNameOrVar(c,declaration).toArray();
//        } else {
//            throw new IllegalArgumentException("Unsupported");
//        }
//    }
    @Override
    public boolean isNull(Object object) {
        return object == null;
    }

    @Override
    public JType typeOf(Object object) {
        if (object == null) {
            return null;
        }
        return forName(object.getClass().getName());
    }

    @Override
    public String typenameOf(Object object) {
        if (object == null) {
            return null;
        }
        return typeOf(object).getName();
    }

//    private String classCanonicalName(Class clazz){
//        if(clazz.isArray()){
//            return classCanonicalName(clazz.getComponentType())+"[]";
//        }
//        return clazz.getName();
//    }

    @Override
    public JType declareType(String fullName, JTypeKind kind, boolean redefine) {
        if (fullName.endsWith("[]")) {
            throw new JParseException("Cannot declare arrays");
        }
        JType old = forNameOrNull(fullName);
        if (old != null) {
            if (redefine) {
                //old.dispose();
            } else {
                throw new JParseException("Type " + fullName + " declared Twice");
            }
        }
        JType jt = createMutableType0(fullName, kind);
        registerType(jt);
        return jt;
    }

    @Override
    public JType forName(JTypeName name) {
        if (name == null) {
            return null;
        }
        return forName(name.fullName());
    }

    @Override
    public JType forNameOrNull(JTypeName name) {
        if (name == null) {
            return null;
        }
        return forNameOrNull(name.fullName());
    }

    @Override
    public void addAlias(String name, JType type) {
        aliases.put(name, type);
    }

    public DefaultJTypes setResolvers(List<JTypesResolver> resolvers) {
        this.resolvers.clear();
        if (resolvers != null) {
            this.resolvers.addAll(resolvers);
        }
        return this;
    }


    @Override
    public JTypes parent() {
        return parent;
    }

    //    @Override
    public JType[] forNameOrNull(JTypeNameOrVariable[] tnov, JDeclaration enclosingDeclaration) {
        JType[] rr = new JType[tnov.length];
        for (int i = 0; i < rr.length; i++) {
            rr[i] = forNameOrNull(tnov[i], enclosingDeclaration);
        }
        return rr;
    }

    public JType forNameOrNull(JTypeNameOrVariable tnov, JDeclaration enclosingDeclaration) {
        if (tnov == null) {
            return null;
        }
        if (tnov instanceof JTypeNameBounded) {
            JTypeNameBounded b = (JTypeNameBounded) tnov;
            return createVarType0(
                    b.name(),
                    forNameOrNull(b.getLowerBound(), enclosingDeclaration),
                    forNameOrNull(b.getUpperBound(), enclosingDeclaration),
                    enclosingDeclaration
            );
        } else {
            JTypeName tn = (JTypeName) tnov;
            String name = tn.fullName();
            JType found = getRegisteredOrAlias(tn.fullName());
            if (found != null) {
                return found;
            }
            if (tn.arrayDimension() > 0) {
                JType root = forName(tn.rootComponentType().fullName());
                return root.toArray(tn.arrayDimension());
            }
            found = getRegisteredOrAlias(tn.name());
            if (found != null) {
                JTypeNameOrVariable[] vars = tn.vars();
                if (vars.length > 0) {
                    JType[] args = forNameOrNull(vars, found);
                    for (int i = 0; i < args.length; i++) {
                        if (args[i] == null) {
                            // an argument that names nothing (a type variable that never got bound): the closest type that is always right
                            args[i] = forNameOrNull("java.lang.Object");
                        }
                    }
                    return found.parametrize(args);
                }
                return found;
            }
            for (JTypesLoader loader : loaders()) {
                JType t = loader.loadType(name, this);
                if (t != null) {
                    return t;
                }
            }
            //each context should have its proper types repository...
            //so wont inherit parent's
            if (false/*parent != null*/) {
//                JType jType = parent.forNameOrNull(name);
//                if (jType != null) {
//                    return jType;
//                }
            } else {
                JType jType = createHostType0(tn.name());
                if (jType != null) {
                    registerType(jType);
                    // An alias ("String") reaches here although java.lang.String may already be
                    // registered, as another kind of type (read from the index, say). Registering is
                    // then a no-op, and the new object would be a second, non-equal String: exact
                    // matches would stop being exact. Hand out the one registered under that name.
                    JType registered = getRegisteredOrAlias(jType.getName());
                    if (registered != null) {
                        jType = registered;
                    }
                    JTypeNameOrVariable[] vars = tn.vars();
                    if (vars.length > 0) {
                        return jType.parametrize(forNameOrNull(vars, jType));
                    }
                    return jType;
                }
            }
            //check if declaring class exists
            int endIndex = name.lastIndexOf('.');
            if (endIndex > 0) {
                String dec = name.substring(0, endIndex);
                String sn = name.substring(endIndex + 1);
                JType ptype = forNameOrNull(dec);
                if (ptype != null) {
                    JType[] dit = ptype.getDeclaredInnerTypes();
                    for (JType cc : dit) {
                        if (cc.getSimpleName().equals(sn)) {
                            return cc;
                        }
                    }
                }
            }
            return null;
        }
    }


    @Override
    public JType getRegisteredOrAliasCurrent(String jt, boolean checkAliases, boolean checkTypes) {
        if (checkAliases) {
            JType jType = aliases.get(jt);
            if (jType != null) {
                return jType;
            }
        }
        if (checkTypes) {
            JType jType = typesMap.get(jt);
            if (jType != null) {
                return jType;
            }
        }
        return null;
    }

    @Override
    public JType getRegisteredOrAlias(String jt, boolean checkAliases, boolean checkTypes) {
        JType jType = getRegisteredOrAliasCurrent(jt, checkTypes, checkTypes);
        if (jType != null) {
            return jType;
        }
        JTypes p = parent();
        if (p instanceof JTypesSPI) {
            return ((JTypesSPI) p).getRegisteredOrAlias(jt);
        }
        return null;
    }

    @Override
    public JType getRegisteredOrAlias(String jt) {
        return getRegisteredOrAlias(jt, true, true);
    }

    @Override
    public JType getRegistered(String jt) {
        return getRegisteredOrAlias(jt, false, true);
    }

    @Override
    public void registerType(JType jt) {
        JTypes p = parent();
        if (p instanceof JTypesSPI) {
            ((JTypesSPI) p).registerType(jt);
            return;
        }
        //if (!typesMap.contains(jt)) {
        if (typesMap.add(jt)) {
            ((AbstractJType) jt).onPostRegister();
        }
        //}
    }


    @Override
    public JType createArrayType0(JType root, int dim) {
        return new DefaultJType(root, dim, this);
    }

    @Override
    public JType createNullType0() {
        return new NullJType(this);
    }

    public JType createHostType0(Class hostType) {
        if (!hostType.isPrimitive() && !hostType.isArray()) {
            JType fromClassFile = createRepositoryType0(hostType.getName());
            if (fromClassFile != null) {
                return fromClassFile;
            }
        }
        return HostHelper.createHostType(hostType, this);
    }

    @Override
    public JType createHostType0(String name) {
        switch (name) {
            case "Object":
            case "object":
                return createHostType0(Object.class);
            case "Date":
                return createHostType0(java.util.Date.class);
            case "Character":
                return createHostType0(Character.class);
            case "String":
            case "string":
                return createHostType0(String.class);
            case "stringb":
                return createHostType0(StringBuilder.class);
            case "Int":
            case "Integer":
                return createHostType0(Integer.class);
            case "Long":
                return createHostType0(Long.class);
            case "Double":
                return createHostType0(Double.class);
            case "Float":
                return createHostType0(Float.class);
            case "Short":
                return createHostType0(Short.class);
            case "Byte":
                return createHostType0(Byte.class);
            case "Boolean":
                return createHostType0(Boolean.class);
            case "Void":
                return createHostType0(Void.class);

            case "char":
                return createHostType0(char.class);
            case "int":
                return createHostType0(int.class);
            case "long":
                return createHostType0(long.class);
            case "double":
                return createHostType0(double.class);
            case "float":
                return createHostType0(float.class);
            case "short":
                return createHostType0(short.class);
            case "byte":
                return createHostType0(byte.class);
            case "bool":
            case "boolean":
                return createHostType0(boolean.class);
            case "void":
                return createHostType0(void.class);
            case "date":
                return createHostType0(LocalDate.class);
            case "datetime":
                return createHostType0(LocalDateTime.class);
            case "time":
                return createHostType0(LocalTime.class);
        }
        JType fromClassFile = createRepositoryType0(name);
        if (fromClassFile != null) {
            return fromClassFile;
        }
        ClassLoader hostClassLoader = this.hostClassLoader();
        Class<?> t = null;
        try {
            //i should replace this witch
            if (hostClassLoader == null) {
                return createHostType0(Class.forName(name));
            } else {
                return createHostType0(Class.forName(name, false, hostClassLoader));
            }
        } catch (ClassNotFoundException e) {
            //
        }
        // a nested type written with dots (java.util.Map.Entry): its binary name uses '$' for each nesting level
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1 && Character.isUpperCase(name.charAt(name.lastIndexOf('.', dot - 1) + 1))) {
            return createHostType0(name.substring(0, dot) + "$" + name.substring(dot + 1));
        }
        return null;
    }

    @Override
    public JType createMutableType0(String name, JTypeKind kind) {
        return new DefaultJType(name, kind, null, this);
    }

    @Override
    public JType createVarType0(String name, JType[] lowerBounds, JType[] upperBounds, JDeclaration declaration) {
        return new DefaultJTypeVariable(name, lowerBounds, upperBounds, declaration, this);
    }

    public JType findOrRegisterParameterizedType(JType rootRaw, JType[] parameters, JType declaringType) {

        StringBuilder pn = new StringBuilder();
        pn.append(rootRaw.getRawName());
        for (int i = 0; i < parameters.length; i++) {
            if (i == 0) {
                pn.append("<");
            } else {
                pn.append(",");
            }
            pn.append(parameters[i].getName());
            if (i == parameters.length - 1) {
                pn.append(">");
            }
        }
        String goodName = pn.toString();
        JType o = typesMap.get(goodName);
        if (o == null) {
            o = createParameterizedType0(rootRaw, parameters, declaringType);
            registerType(o);
        }
        return o;
    }

    protected JType createParameterizedType0(JType rootRaw, JType[] parameters, JType declaringType) {
        return new DefaultJType(rootRaw, parameters, declaringType, this);
    }


    @Override
    public JType forHostType(Type ctype, JDeclaration declaration) {
        final JType v = pending.get(ctype);
        if (v != null) {
            return v;
        }
        if (ctype instanceof Class) {
            Class clazz = (Class) ctype;
            Class<?> s = clazz.getSuperclass();
            if(s!=null){
                forHostType(s, declaration);
            }
            for (Class a : clazz.getInterfaces()) {
                forHostType(a, declaration);
            }
            if (clazz.isArray()) {
                return forHostType(clazz.getComponentType(), declaration).toArray();
            }
            JType found = getRegisteredOrAlias(((Class<?>) ctype).getName());
            if (found != null) {
                pending.put(ctype, found);
                return found;
            }
            //each context should have its proper types repository...
            //so wont inherit parent's
//            if (parent != null) {
//                found = parent.forName(ctype, declaration);
//                if (found != null) {
//                    return found;
//                }
//            }
            found = createHostType0((Class) ctype);
            registerType(found);
            pending.put(ctype, found);
            return found;
        } else if (ctype instanceof ParameterizedType) {
            ParameterizedType pt = (ParameterizedType) ctype;
            Type rawType = pt.getRawType();
            JType rootRaw = forHostType(rawType, declaration);
            //need to handle loopback in parameters
            // examples: interface OfField<F extends OfField<F>> extends TypeDescriptor;
            final JType found = findOrRegisterParameterizedType(
                    rootRaw,
                    forHostType(pt.getActualTypeArguments(), declaration),//forHostType(pt.getActualTypeArguments(), declaration,pending)
                    rootRaw.getDeclaringType()
            );
            pending.put(ctype, found);
            registerType(found);
            return found;
        } else if (ctype instanceof TypeVariable) {
            TypeVariable tv = (TypeVariable) ctype;
            final DefaultJTypeVariable found = (DefaultJTypeVariable) createVarType0(
                    tv.getName(),
                    new JType[0],
                    new JType[0],
                    declaration
            );
            pending.put(ctype, found);
//            registerType(found);
            found.setUpperBounds(forHostType(tv.getBounds(), declaration));
            return found;
        } else if (ctype instanceof WildcardType) {
            WildcardType tv = (WildcardType) ctype;
            final JType found = createVarType0(
                    "?",
                    forHostType(tv.getLowerBounds(), declaration),
                    forHostType(tv.getUpperBounds(), declaration),
                    declaration
            );
//            registerType(found);
            pending.put(ctype, found);
            return found;
        } else if (ctype instanceof GenericArrayType) {
            Type c = ((GenericArrayType) ctype).getGenericComponentType();
            return forHostType(c, declaration).toArray();
        } else {
            throw new IllegalArgumentException("Unsupported");
        }
    }

    public JType[] forHostType(Type[] clazz) {
        return forHostType(clazz, null);
    }

    @Override
    public JType[] forHostType(Type[] names, JDeclaration declaration) {
        JType[] jTypes = new JType[names.length];
        for (int i = 0; i < jTypes.length; i++) {
            jTypes[i] = forHostType(names[i], declaration);
        }
        return jTypes;
    }


    public String getCanonicalTypeName(Type ctype) {
        if (ctype instanceof Class) {
            return ((Class) ctype).getCanonicalName();
        }
        return ctype.getTypeName();
    }

    @Override
    public boolean isPublicType(JType c) {
        return c.getModifiers().contains(DefaultJModifierList.PUBLIC);
    }

    @Override
    public boolean isPublicConstructor(JConstructor c) {
        return c.getModifiers().contains(DefaultJModifierList.PUBLIC);
    }

    @Override
    public boolean isPublicMethod(JMethod c) {
        return c.getModifiers().contains(DefaultJModifierList.PUBLIC);
    }

    public boolean isSyntheticMethod(JMethod c) {
        return c.getModifiers().contains(DefaultJModifierList.SYNTHETIC);
    }

    public boolean isAbstractMethod(JMethod c) {
        return c.getModifiers().contains(DefaultJModifierList.ABSTRACT);
    }

    @Override
    public boolean isAbstractType(JType c) {
        return c.getModifiers().contains(DefaultJModifierList.ABSTRACT);
    }

    @Override
    public boolean isPublicField(JField c) {
        return c.getModifiers().contains(DefaultJModifierList.PUBLIC);
    }

    @Override
    public boolean isStaticType(JType c) {
        return c.getModifiers().contains(DefaultJModifierList.STATIC);
    }

    @Override
    public boolean isInterfaceType(JType c) {
        return c.getModifiers().contains(DefaultJModifierList.INTERFACE);
    }

    @Override
    public boolean isStaticMethod(JMethod c) {
        return c.getModifiers().contains(DefaultJModifierList.STATIC);
    }

    @Override
    public boolean isStaticField(JField c) {
        return c.getModifiers().contains(DefaultJModifierList.STATIC);
    }

    @Override
    public boolean isFinalField(JField c) {
        return c.getModifiers().contains(DefaultJModifierList.FINAL);
    }


}
