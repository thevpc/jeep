package net.thevpc.jeep.impl.types;

import net.thevpc.jeep.JDeclaration;
import net.thevpc.jeep.JType;
import net.thevpc.jeep.JTypes;
import net.thevpc.jeep.*;
import net.thevpc.jeep.util.ImplicitValue;

import java.util.ArrayList;
import java.util.List;

public class DefaultJTypeVariable extends AbstractJTypeVariable {
    private String name;
    private JType[] lowerBounds;
    private JType[] upperBounds;
    private JDeclaration declaration;
    public ImplicitValue.MapForListImplicitValue<String, JAnnotationInstance> annotations = new ImplicitValue.MapForListImplicitValue<>(x -> x.getName());
    public ImplicitValue.MapForListImplicitValue<String, JModifier> modifiers = new ImplicitValue.MapForListImplicitValue<>(x -> x.name());

    public DefaultJTypeVariable(String name, JType[] lowerBounds, JType[] upperBounds, JDeclaration declaration, JTypes types) {
        super(types);
        this.name = name;
        this.lowerBounds = lowerBounds;
        this.upperBounds = upperBounds;
        this.declaration = declaration;
    }

    public DefaultJTypeVariable setLowerBounds(JType[] lowerBounds) {
        this.lowerBounds = lowerBounds;
        return this;
    }

    public DefaultJTypeVariable setUpperBounds(JType[] upperBounds) {
        this.upperBounds = upperBounds;
        return this;
    }

    @Override
    public JDeclaration getDeclaration() {
        return declaration;
    }

    @Override
    public JType[] upperBounds() {
        return upperBounds;
    }

    public JType[] lowerBounds() {
        return lowerBounds;
    }


    /**
     * A wildcard is named with its bounds ({@code ? extends E}, {@code ? super E}) so that
     * {@code List<? extends E>} and {@code List<? super E>} do not share the registry key
     * {@code List<?>}.
     */
    @Override
    public String getName() {
        if ("?".equals(name)) {
            if (lowerBounds != null && lowerBounds.length > 0) {
                return "? super " + join(lowerBounds);
            }
            if (upperBounds != null && upperBounds.length > 0 && !"java.lang.Object".equals(upperBounds[0].getName())) {
                return "? extends " + join(upperBounds);
            }
        }
        return name;
    }

    private static String join(JType[] bounds) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bounds.length; i++) {
            if (i > 0) {
                sb.append('&');
            }
            sb.append(bounds[i].getName());
        }
        return sb.toString();
    }

    @Override
    public JType replaceParameter(String name, JType param) {
        if(name.equals(this.name)){
            return param;
        }
        if ("?".equals(this.name)) {
            // ? super E, ? extends E : the variable being replaced sits inside a bound
            JType[] lower = replaceAll(lowerBounds, name, param);
            JType[] upper = replaceAll(upperBounds, name, param);
            if (lower != lowerBounds || upper != upperBounds) {
                return ((net.thevpc.jeep.impl.JTypesSPI) getTypes()).createVarType0("?", lower, upper, declaration);
            }
        }
        return this;
    }

    private static JType[] replaceAll(JType[] bounds, String name, JType param) {
        if (bounds == null) {
            return null;
        }
        JType[] out = null;
        for (int i = 0; i < bounds.length; i++) {
            JType r = bounds[i] == null ? null : bounds[i].replaceParameter(name, param);
            if (r != bounds[i]) {
                if (out == null) {
                    out = bounds.clone();
                }
                out[i] = r;
            }
        }
        return out == null ? bounds : out;
    }


    @Override
    public List<JAnnotationInstance> getAnnotations() {
        return annotations.values();
    }

    @Override
    public List<JModifier> getModifiers() {
        return modifiers.values();
    }

    @Override
    public String getSourceName() {
        return null;
    }

    @Override
    public void addAnnotation(JAnnotationInstance jAnnotationInstance) {
        annotations.add(jAnnotationInstance);
    }
}
