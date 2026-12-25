package net.thevpc.jeep.repo;

import net.thevpc.jeep.JMethod;
import net.thevpc.jeep.JType;
import net.thevpc.jeep.impl.types.DefaultJTypes;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/** a method inherited from a generic supertype sees the type arguments of the receiver */
public class TestParameterizedInheritance {
    @Test
    public void inheritedMethodOfParameterizedReceiverIsSubstituted() {
        DefaultJTypes t = new DefaultJTypes();
        JType list = t.forName("java.util.List").parametrize(t.forName("java.lang.Integer"));
        StringBuilder tree = new StringBuilder();
        dump(list, 0, tree);
        tree.append("RAW\n");
        dump(t.forName("java.util.List"), 0, tree);
        JMethod[] forEach = list.getDeclaredMethods(new String[]{"forEach"}, 1, true);
        Assertions.assertEquals(1, forEach.length, tree.toString());
        String arg = forEach[0].getSignature().argType(0).getName();
        Assertions.assertTrue(arg.contains("Integer"), "forEach argument is " + arg + "\n" + tree);
    }

    private static void dump(JType t, int depth, StringBuilder sb) {
        for (int i = 0; i < depth; i++) {
            sb.append("  ");
        }
        sb.append(t.getName()).append('\n');
        if (depth < 4) {
            for (JType p : t.getParents()) {
                dump(p, depth + 1, sb);
            }
        }
    }
}
