package net.thevpc.jeep;

import net.thevpc.jeep.core.tokens.KeywordsPattern;
import net.thevpc.jeep.core.tokens.OperatorsPattern;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class TestKeywordsPattern {

    @Test
    public void test1() {
        KeywordsPattern p = new KeywordsPattern(true, "abc", "abd", "gthg");
        JTokenMatcher matcher = p.matcher();
        check(matcher, "a", true, false);
        check(matcher, "abc", true, true);
        check(matcher, "abcd", false, false);
        check(matcher, "abd", true, true);
        check(matcher, "gt", true, false);
        check(matcher, "", true, false);
//        System.out.println(matcher.reset().push("a"));
//        System.out.println(matcher.reset().push("ab"));
//        System.out.println(matcher.reset().push("abc"));
//        System.out.println(matcher.reset().push("abd"));
//        System.out.println(matcher.reset().push("abf"));
    }

    @Test
    public void test2() {
        OperatorsPattern p = new OperatorsPattern("*", "**", "***");
        JTokenMatcher matcher = p.matcher();
//        check(matcher,"*",true,true);
//        check(matcher,"**",true,true);
//        check(matcher,"***",true,true);
        check(matcher, "****", false, true);
    }

    private static String firstTokenKind(boolean caseSensitive, String text) {
        JTokenConfig cfg = new JTokenConfigBuilder().addKeywords("string", "object").setIdPattern(new net.thevpc.jeep.core.tokens.JavaIdPattern()).setCaseSensitive(caseSensitive);
        JTokenizer tz = new net.thevpc.jeep.impl.tokens.JTokenizerImpl(
                new net.thevpc.jeep.impl.tokens.DefaultJTokenizerReader(new java.io.StringReader(text)), cfg);
        tz.setSkipSpaces(true).setSkipEof(true);
        return tz.next().def.idName;
    }

    @Test
    public void keywordsHonourTheCaseSensitiveFlag() {
        // case sensitive (the default): only the exact spelling is a keyword
        Assertions.assertEquals("KEYWORD_STRING", firstTokenKind(true, "string"));
        Assertions.assertEquals("IDENTIFIER", firstTokenKind(true, "String"));
        Assertions.assertEquals("IDENTIFIER", firstTokenKind(true, "Object"));
        Assertions.assertEquals("IDENTIFIER", firstTokenKind(true, "STRING"));
        // case insensitive: every spelling is
        Assertions.assertEquals("KEYWORD_STRING", firstTokenKind(false, "String"));
        Assertions.assertEquals("KEYWORD_OBJECT", firstTokenKind(false, "OBJECT"));
        // a longer word is never cut into a keyword and a rest
        Assertions.assertEquals("IDENTIFIER", firstTokenKind(true, "stringBuilder"));
        Assertions.assertEquals("IDENTIFIER", firstTokenKind(false, "StringBuilder"));
    }

    private void check(JTokenMatcher matcher, String value, boolean accept, boolean valid) {
        boolean _accept = matcher.reset().matches(value);
        boolean _valid = matcher.valid();
        Assertions.assertEquals(accept, _accept);
        Assertions.assertEquals(valid, _valid);

    }
}
