package net.thevpc.jeep.repo;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the declaration of a class (names, flags, signatures, annotations, inner classes) from
 * class file bytes without loading the class and without decoding method bodies.
 * <p>
 * The constant pool is indexed once and strings are decoded on demand, so cost is proportional
 * to what is read, not to the size of the file. Class files of any version are accepted as long
 * as the constant pool only uses tags defined up to JVMS 21; unknown attributes are skipped.
 */
public final class JClassFileReader {
    private static final String[] NO_STRINGS = new String[0];
    private static final JAnnotationInfo[] NO_ANNOTATIONS = new JAnnotationInfo[0];
    private static final JFieldInfo[] NO_FIELDS = new JFieldInfo[0];
    private static final JMethodInfo[] NO_METHODS = new JMethodInfo[0];
    private static final JInnerClassInfo[] NO_INNER = new JInnerClassInfo[0];

    private final byte[] b;
    private int cpCount;
    private int[] cpOff;
    private byte[] cpTag;
    private String[] utf8Cache;
    private int pos;

    // attribute results, reset for each member
    private String aSignature;
    private Object aConstant;
    private String[] aExceptions;
    private List<JAnnotationInfo> aAnnotations;
    private Object aDefault;
    private String[] aParamNames;
    private int cur;
    private boolean curVisible;
    private boolean aDeprecated;
    private String aSourceFile;
    private JInnerClassInfo[] aInner;
    private String[] aPermitted;
    private String aNestHost;

    private JClassFileReader(byte[] bytes) {
        this.b = bytes;
    }

    public static JClassInfo read(byte[] bytes) throws JClassFormatException {
        try {
            return new JClassFileReader(bytes).parse();
        } catch (JClassFormatException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new JClassFormatException("truncated or corrupt class file", e);
        }
    }

    private JClassInfo parse() throws JClassFormatException {
        if (b.length < 10 || u4(0) != 0xCAFEBABE) {
            throw new JClassFormatException("bad magic number");
        }
        int minor = u2(4);
        int major = u2(6);
        cpCount = u2(8);
        cpOff = new int[cpCount];
        cpTag = new byte[cpCount];
        utf8Cache = new String[cpCount];
        pos = 10;
        for (int i = 1; i < cpCount; i++) {
            int tag = b[pos] & 0xFF;
            cpTag[i] = (byte) tag;
            cpOff[i] = pos + 1;
            switch (tag) {
                case 1:
                    pos += 3 + u2(pos + 1);
                    break;
                case 3:
                case 4:
                case 9:
                case 10:
                case 11:
                case 12:
                case 17:
                case 18:
                    pos += 5;
                    break;
                case 5:
                case 6:
                    pos += 9;
                    i++;
                    break;
                case 7:
                case 8:
                case 16:
                case 19:
                case 20:
                    pos += 3;
                    break;
                case 15:
                    pos += 4;
                    break;
                default:
                    throw new JClassFormatException("unknown constant pool tag " + tag + " at offset " + pos);
            }
        }
        int access = u2(pos);
        String name = className(u2(pos + 2));
        int superIdx = u2(pos + 4);
        String superName = superIdx == 0 ? null : className(superIdx);
        int ifCount = u2(pos + 6);
        pos += 8;
        String[] interfaces = ifCount == 0 ? NO_STRINGS : new String[ifCount];
        for (int i = 0; i < ifCount; i++) {
            interfaces[i] = className(u2(pos));
            pos += 2;
        }
        int fieldCount = u2(pos);
        pos += 2;
        JFieldInfo[] fields = fieldCount == 0 ? NO_FIELDS : new JFieldInfo[fieldCount];
        for (int i = 0; i < fieldCount; i++) {
            fields[i] = readField();
        }
        int methodCount = u2(pos);
        pos += 2;
        JMethodInfo[] methods = methodCount == 0 ? NO_METHODS : new JMethodInfo[methodCount];
        for (int i = 0; i < methodCount; i++) {
            methods[i] = readMethod();
        }
        resetAttributes();
        readAttributes();
        return new JClassInfo(name, access, superName, interfaces, aSignature, fields, methods,
                annotationsOrEmpty(), aInner == null ? NO_INNER : aInner, aSourceFile, major, minor,
                aPermitted == null ? NO_STRINGS : aPermitted, aNestHost, aDeprecated);
    }

    private JFieldInfo readField() throws JClassFormatException {
        int access = u2(pos);
        String name = utf8(u2(pos + 2));
        String desc = utf8(u2(pos + 4));
        pos += 6;
        resetAttributes();
        readAttributes();
        return new JFieldInfo(name, desc, aSignature, access, aConstant, annotationsOrEmpty(), aDeprecated);
    }

    private JMethodInfo readMethod() throws JClassFormatException {
        int access = u2(pos);
        String name = utf8(u2(pos + 2));
        String desc = utf8(u2(pos + 4));
        pos += 6;
        resetAttributes();
        readAttributes();
        return new JMethodInfo(name, desc, aSignature, access, aExceptions == null ? NO_STRINGS : aExceptions,
                annotationsOrEmpty(), aDeprecated, aDefault, aParamNames);
    }

    private void resetAttributes() {
        aSignature = null;
        aConstant = null;
        aExceptions = null;
        aAnnotations = null;
        aDeprecated = false;
        aSourceFile = null;
        aInner = null;
        aPermitted = null;
        aNestHost = null;
        aDefault = null;
        aParamNames = null;
    }

    private JAnnotationInfo[] annotationsOrEmpty() {
        return aAnnotations == null || aAnnotations.isEmpty() ? NO_ANNOTATIONS : aAnnotations.toArray(new JAnnotationInfo[0]);
    }

    private void readAttributes() throws JClassFormatException {
        int count = u2(pos);
        pos += 2;
        for (int i = 0; i < count; i++) {
            String attr = utf8(u2(pos));
            int len = u4(pos + 2);
            int start = pos + 6;
            int end = start + len;
            if (len < 0 || end > b.length) {
                throw new JClassFormatException("attribute " + attr + " overruns the file");
            }
            switch (attr) {
                case "Signature":
                    aSignature = utf8(u2(start));
                    break;
                case "SourceFile":
                    aSourceFile = utf8(u2(start));
                    break;
                case "Deprecated":
                    aDeprecated = true;
                    break;
                case "ConstantValue":
                    aConstant = constant(u2(start));
                    break;
                case "NestHost":
                    aNestHost = className(u2(start));
                    break;
                case "Exceptions": {
                    int n = u2(start);
                    String[] ex = new String[n];
                    for (int k = 0; k < n; k++) {
                        ex[k] = className(u2(start + 2 + 2 * k));
                    }
                    aExceptions = ex;
                    break;
                }
                case "PermittedSubclasses": {
                    int n = u2(start);
                    String[] ps = new String[n];
                    for (int k = 0; k < n; k++) {
                        ps[k] = className(u2(start + 2 + 2 * k));
                    }
                    aPermitted = ps;
                    break;
                }
                case "InnerClasses": {
                    int n = u2(start);
                    JInnerClassInfo[] ic = new JInnerClassInfo[n];
                    for (int k = 0; k < n; k++) {
                        int o = start + 2 + 8 * k;
                        int inner = u2(o);
                        int outer = u2(o + 2);
                        int simple = u2(o + 4);
                        ic[k] = new JInnerClassInfo(className(inner), outer == 0 ? null : className(outer),
                                simple == 0 ? null : utf8(simple), u2(o + 6));
                    }
                    aInner = ic;
                    break;
                }
                case "RuntimeVisibleAnnotations":
                case "RuntimeInvisibleAnnotations": {
                    if (aAnnotations == null) {
                        aAnnotations = new ArrayList<JAnnotationInfo>(4);
                    }
                    cur = start;
                    curVisible = attr.equals("RuntimeVisibleAnnotations");
                    int n = u2(cur);
                    cur += 2;
                    for (int k = 0; k < n; k++) {
                        aAnnotations.add(annotationAt());
                    }
                    break;
                }
                case "AnnotationDefault": {
                    cur = start;
                    curVisible = true;
                    aDefault = elementValueAt();
                    break;
                }
                case "MethodParameters": {
                    int n = b[start] & 0xFF;
                    String[] names = new String[n];
                    for (int k = 0; k < n; k++) {
                        int idx = u2(start + 1 + 4 * k);
                        names[k] = idx == 0 ? null : utf8(idx);
                    }
                    aParamNames = names;
                    break;
                }
                default:
                    break;
            }
            pos = end;
        }
    }

    private JAnnotationInfo annotationAt() throws JClassFormatException {
        String type = typeDescriptorToName(utf8(u2(cur)));
        int pairs = u2(cur + 2);
        cur += 4;
        java.util.LinkedHashMap<String, Object> values = new java.util.LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs; i++) {
            String name = utf8(u2(cur));
            cur += 2;
            values.put(name, elementValueAt());
        }
        return new JAnnotationInfo(type, curVisible, values);
    }

    private Object elementValueAt() throws JClassFormatException {
        int tag = b[cur++] & 0xFF;
        switch (tag) {
            case 'B': {
                int v = u4(cpOff[u2(cur)]);
                cur += 2;
                return Byte.valueOf((byte) v);
            }
            case 'C': {
                int v = u4(cpOff[u2(cur)]);
                cur += 2;
                return Character.valueOf((char) v);
            }
            case 'S': {
                int v = u4(cpOff[u2(cur)]);
                cur += 2;
                return Short.valueOf((short) v);
            }
            case 'Z': {
                int v = u4(cpOff[u2(cur)]);
                cur += 2;
                return Boolean.valueOf(v != 0);
            }
            case 'I':
            case 'J':
            case 'F':
            case 'D': {
                Object v = constant(u2(cur));
                cur += 2;
                return v;
            }
            case 's': {
                String v = utf8(u2(cur));
                cur += 2;
                return v;
            }
            case 'e': {
                String t = typeDescriptorToName(utf8(u2(cur)));
                String c = utf8(u2(cur + 2));
                cur += 4;
                return new JAnnotationInfo.EnumValue(t, c);
            }
            case 'c': {
                String d = utf8(u2(cur));
                cur += 2;
                return new JAnnotationInfo.ClassValue(d);
            }
            case '@':
                return annotationAt();
            case '[': {
                int n = u2(cur);
                cur += 2;
                Object[] arr = new Object[n];
                for (int i = 0; i < n; i++) {
                    arr[i] = elementValueAt();
                }
                return arr;
            }
            default:
                throw new JClassFormatException("unknown annotation element tag " + (char) tag);
        }
    }

    private Object constant(int idx) throws JClassFormatException {
        int o = cpOff[idx];
        switch (cpTag[idx]) {
            case 3:
                return u4(o);
            case 4:
                return Float.intBitsToFloat(u4(o));
            case 5:
                return (((long) u4(o)) << 32) | (u4(o + 4) & 0xFFFFFFFFL);
            case 6:
                return Double.longBitsToDouble((((long) u4(o)) << 32) | (u4(o + 4) & 0xFFFFFFFFL));
            case 8:
                return utf8(u2(o));
            default:
                throw new JClassFormatException("ConstantValue of unexpected kind " + cpTag[idx]);
        }
    }

    private String className(int idx) throws JClassFormatException {
        if (idx <= 0 || idx >= cpCount || cpTag[idx] != 7) {
            throw new JClassFormatException("constant " + idx + " is not a class");
        }
        return utf8(u2(cpOff[idx])).replace('/', '.');
    }

    private String utf8(int idx) throws JClassFormatException {
        if (idx <= 0 || idx >= cpCount || cpTag[idx] != 1) {
            throw new JClassFormatException("constant " + idx + " is not a utf8 string");
        }
        String s = utf8Cache[idx];
        if (s != null) {
            return s;
        }
        int o = cpOff[idx];
        int len = u2(o);
        o += 2;
        int end = o + len;
        char[] buf = new char[len];
        int n = 0;
        while (o < end) {
            int c = b[o++] & 0xFF;
            if (c < 0x80) {
                buf[n++] = (char) c;
            } else if ((c & 0xE0) == 0xC0) {
                buf[n++] = (char) (((c & 0x1F) << 6) | (b[o++] & 0x3F));
            } else if ((c & 0xF0) == 0xE0) {
                int c2 = b[o++] & 0x3F;
                int c3 = b[o++] & 0x3F;
                buf[n++] = (char) (((c & 0x0F) << 12) | (c2 << 6) | c3);
            } else {
                throw new JClassFormatException("malformed modified UTF-8");
            }
        }
        s = new String(buf, 0, n);
        utf8Cache[idx] = s;
        return s;
    }

    /**
     * Converts an object type descriptor ({@code Ljava/util/Map$Entry;}) to a dotted binary name.
     */
    public static String typeDescriptorToName(String desc) {
        if (desc.length() > 2 && desc.charAt(0) == 'L' && desc.charAt(desc.length() - 1) == ';') {
            return desc.substring(1, desc.length() - 1).replace('/', '.');
        }
        return desc;
    }

    private int u2(int o) {
        return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
    }

    private int u4(int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }
}
