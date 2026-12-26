package net.thevpc.jeep.core.types;

import net.thevpc.jeep.*;
import net.thevpc.jeep.impl.JTypesSPI;
import net.thevpc.jeep.util.ImplicitValue;
import net.thevpc.jeep.util.JTypeUtils;
import net.thevpc.jeep.util.JeepReflectUtils;
import net.thevpc.jeep.core.JObject;

import java.util.Arrays;
import java.util.List;

public class DefaultJField extends AbstractJField implements JRawField {
    private String name;
    private JType declaringType;
    private JType genericType;
    private JType type;
    public ImplicitValue.MapForListImplicitValue<String, JAnnotationInstance> annotations = new ImplicitValue.MapForListImplicitValue<>(x -> x.getName());
    public ImplicitValue.MapForListImplicitValue<String, JModifier> modifiers = new ImplicitValue.MapForListImplicitValue<>(x -> x.name());
    private Getter getter = new Getter() {
        @Override
        public Object get(JRawField field, Object instance) {
            if(field.isStatic()){
                return field.getDeclaringType().getStaticObject().get(field.name());
            }else if(instance instanceof JObject){
                return ((JObject)instance).get(name());
            }else{
                return JeepReflectUtils.getInstanceFieldValue(instance,field.name());
            }
        }
    }; ;
    private Setter setter = new Setter() {
        @Override
        public void set(JRawField field, Object instance, Object value) {
            if(field.isStatic()){
                field.getDeclaringType().getStaticObject().set(name(),value);
            }else if(instance instanceof JObject){
                ((JObject)instance).set(name(),value);
            }else{
                JeepReflectUtils.setInstanceFieldValue(instance,field.name(),value);
            }
        }
    }; ;

    public DefaultJField() {
    }

    public List<JModifier> getModifiers() {
        return modifiers.values();
    }

    private JTypesSPI typesSpi() {
        return (JTypesSPI) getTypes();
    }

    public DefaultJField setName(String name) {
        this.name = name;
        return this;
    }

    public DefaultJField setGetter(Getter getter) {
        this.getter = getter;
        return this;
    }

    public DefaultJField setSetter(Setter setter) {
        this.setter = setter;
        return this;
    }

    public DefaultJField setDeclaringType(JType declaringType) {
        this.declaringType = declaringType;
        return this;
    }

    private static boolean declaresVariable(JType declaringType, JType variable) {
        if (declaringType == null || variable == null) {
            return false;
        }
        for (net.thevpc.jeep.JTypeVariable v : declaringType.getTypeParameters()) {
            if (v.getName().equals(variable.getName())) {
                return true;
            }
        }
        return false;
    }

    public JType getType() {
        return type;
    }

    public DefaultJField setGenericType(JType genericType) {
        this.genericType = genericType;
        if ((genericType instanceof net.thevpc.jeep.JTypeVariable && declaresVariable(getDeclaringType(), genericType))
                || mentionsOwnVariable(genericType, 0)) {
            // a field typed with a type parameter of its own class keeps it (T v), it is not erased to the bound
            this.type = genericType;
        } else {
            this.type = JTypeUtils.buildRawType(genericType, getDeclaringType());
        }
        return this;
    }

    /** `Node<T>` in a class that declares T: the parameterized type keeps its variable, it is not erased to `Node<Object>` */
    private boolean mentionsOwnVariable(JType t, int depth) {
        if (t == null || depth > 6 || getDeclaringType() == null) {
            return false;
        }
        if (t instanceof net.thevpc.jeep.JTypeVariable) {
            return declaresVariable(getDeclaringType(), t);
        }
        if (t.isArray()) {
            return mentionsOwnVariable(t.componentType(), depth + 1);
        }
        if (t.isParametrizedType()) {
            for (JType a : t.getActualTypeArguments()) {
                if (mentionsOwnVariable(a, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public JType type() {
        return type;
    }

    @Override
    public Object get(Object instance) {
        if(isStatic()){
            return declaringType.getStaticObject().get(name);
        }else if(instance instanceof JObject){
            return ((JObject)instance).get(name());
        }else{
            return JeepReflectUtils.getInstanceFieldValue(instance,name);
        }
    }

    @Override
    public void set(Object instance, Object value) {
        if(isStatic()){
            getDeclaringType().getStaticObject().set(name(),value);
        }else if(instance instanceof JObject){
            ((JObject)instance).set(name(),value);
        }else{
            JeepReflectUtils.setInstanceFieldValue(instance,name,value);
        }
    }
    public void addAnnotation(JAnnotationInstance jAnnotationInstance){
        annotations.add(jAnnotationInstance);
    }

    @Override
    public boolean isFinal() {
        return typesSpi().isFinalField(this);
    }


    @Override
    public boolean isPublic() {
        return typesSpi().isPublicField(this);
    }

    @Override
    public boolean isStatic() {
        return typesSpi().isStaticField(this);
    }

    @Override
    public JType getDeclaringType() {
        return declaringType;
    }

    @Override
    public JType genericType() {
        return genericType;
    }

    @Override
    public List<JAnnotationInstance> getAnnotations() {
        return annotations.values();
    }

    @Override
    public JTypes getTypes() {
        return getDeclaringType().getTypes();
    }

    public void addModifiers(JModifier... jModifiers) {
        modifiers.addAll(Arrays.asList(jModifiers));
    }
}
