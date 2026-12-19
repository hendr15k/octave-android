package de.hendr15k.octave;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OctaveTokenizerTest {

    private static List<String> texts(List<OctaveTokenizer.Token> tokens, OctaveTokenizer.Kind kind) {
        List<String> out = new ArrayList<>();
        for (OctaveTokenizer.Token t : tokens) if (t.kind == kind) out.add(t.start + ":" + t.end);
        return out;
    }

    private static String slice(String s, OctaveTokenizer.Token t) {
        return s.substring(t.start, t.end);
    }

    @Test
    public void nonConjugateTransposeIsNotAString() {
        String s = "x = A.';\ny = [1 2]';";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        assertTrue(".' darf keine Zeichenkette starten", texts(tokens, OctaveTokenizer.Kind.STRING).isEmpty());
    }

    @Test
    public void transposeAfterDoubleQuotedStringIsNotAString() {
        String s = "s = \"abc\"';";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        List<OctaveTokenizer.Token> strings = new ArrayList<>();
        for (OctaveTokenizer.Token t : tokens) {
            if (t.kind == OctaveTokenizer.Kind.STRING) strings.add(t);
        }
        assertEquals(1, strings.size());
        assertEquals("\"abc\"", slice(s, strings.get(0)));
    }

    @Test
    public void singleQuotedStringsHandleDoubledQuote() {
        String s = "s = 'it''s';";
        List<OctaveTokenizer.Token> strings = new ArrayList<>();
        for (OctaveTokenizer.Token t : OctaveTokenizer.tokenize(s)) {
            if (t.kind == OctaveTokenizer.Kind.STRING) strings.add(t);
        }
        assertEquals(1, strings.size());
        assertEquals("'it''s'", slice(s, strings.get(0)));
    }

    @Test
    public void commentsKeywordsNumbersAndFunctions() {
        String s = "for k = 1:8 % loop\ndisp(k); foo(2); end";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        List<String> comments = new ArrayList<>();
        List<String> keywords = new ArrayList<>();
        List<String> functions = new ArrayList<>();
        List<String> numbers = new ArrayList<>();
        for (OctaveTokenizer.Token t : tokens) {
            switch (t.kind) {
                case COMMENT: comments.add(slice(s, t)); break;
                case KEYWORD: keywords.add(slice(s, t)); break;
                case FUNCTION: functions.add(slice(s, t)); break;
                case NUMBER: numbers.add(slice(s, t)); break;
                default: break;
            }
        }
        assertEquals(List.of("% loop"), comments);
        assertEquals(List.of("for", "end"), keywords);
        assertEquals(List.of("disp", "foo"), functions);
        assertEquals(List.of("1", "8", "2"), numbers);
    }

    @Test
    public void keywordFollowedByParenthesisStaysKeyword() {
        String s = "if (x)";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        assertEquals(1, tokens.size());
        assertEquals(OctaveTokenizer.Kind.KEYWORD, tokens.get(0).kind);
        assertEquals("if", slice(s, tokens.get(0)));
    }

    @Test
    public void functionCallWithSpaceBeforeParenthesisIsHighlighted() {
        String s = "foo (1)";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        boolean hasFunc = false;
        for (OctaveTokenizer.Token t : tokens) {
            if (t.kind == OctaveTokenizer.Kind.FUNCTION && "foo".equals(slice(s, t))) hasFunc = true;
        }
        assertTrue(hasFunc);
    }

    @Test
    public void numbersWithDecimalsAndExponents() {
        String s = "a = 1.5e-3 + .5;";
        List<OctaveTokenizer.Token> tokens = OctaveTokenizer.tokenize(s);
        List<String> nums = new ArrayList<>();
        for (OctaveTokenizer.Token t : tokens) {
            if (t.kind == OctaveTokenizer.Kind.NUMBER) nums.add(slice(s, t));
        }
        assertEquals(List.of("1.5e-3", ".5"), nums);
    }

    @Test
    public void commentInsideStringIsNotAComment() {
        String s = "disp('100% fertig');";
        boolean hasComment = false;
        boolean hasString = false;
        for (OctaveTokenizer.Token t : OctaveTokenizer.tokenize(s)) {
            if (t.kind == OctaveTokenizer.Kind.COMMENT) hasComment = true;
            if (t.kind == OctaveTokenizer.Kind.STRING) hasString = true;
        }
        assertFalse(hasComment);
        assertTrue(hasString);
    }
}
