package net.thevpc.jeep.repo;

import net.thevpc.jeep.JType;
import net.thevpc.jeep.impl.types.DefaultJTypes;
import net.thevpc.jeep.util.JTypeUtils;
import net.thevpc.jeep.JTypePattern;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

/** the same class modelled by two JType implementations must still be an exact (cost 0) match */
public class TestCrossImplementationCost {
    @Test
    public void sameClassFromRepositoryAndHostIsExact() throws Exception {
        DefaultJTypes host = new DefaultJTypes();
        DefaultJTypes repo = new DefaultJTypes();
        repo.setRepository(new DefaultJTypeRepository(Arrays.asList(JTypeSources.sdk(null))));
        JType a = host.forName("java.lang.String");
        JType b = repo.forName("java.lang.String");
        Assertions.assertNotSame(a, b);
        Assertions.assertEquals(0, JTypeUtils.getAssignationCost(a, JTypePattern.of(b)));
        Assertions.assertEquals(0, JTypeUtils.getAssignationCost(b, JTypePattern.of(a)));
        // a genuine widening is still not exact
        Assertions.assertEquals(2, JTypeUtils.getAssignationCost(host.forName("java.lang.Object"), JTypePattern.of(b)));
    }

    @Test
    public void toArrayZeroIsTheComponent() {
        DefaultJTypes t = new DefaultJTypes();
        JType i = t.forName("int");
        Assertions.assertSame(i, i.toArray(0));
        Assertions.assertEquals("int[]", i.toArray(1).getName());
        Assertions.assertEquals("int[][]", i.toArray(2).getName());
    }
}
