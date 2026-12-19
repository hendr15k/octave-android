package de.hendr15k.octave;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Reiner Octave-Tokenizer fuer die Syntax-Hervorhebung (ohne Android-Abhaengigkeiten,
 * damit die Regeln auf der JVM getestet werden koennen).
 */
final class OctaveTokenizer {
    private OctaveTokenizer() {}

    enum Kind { COMMENT, STRING, NUMBER, KEYWORD, FUNCTION }

    static final class Token {
        final int start;
        final int end;
        final Kind kind;

        Token(int start, int end, Kind kind) {
            this.start = start;
            this.end = end;
            this.kind = kind;
        }
    }

    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "if", "elseif", "else", "end", "for", "while", "do", "until", "switch", "case",
            "otherwise", "function", "return", "break", "continue", "try", "catch", "global",
            "persistent", "endif", "endfor", "endwhile", "endswitch", "endfunction"));

    private static final Set<String> BUILTINS = new HashSet<>(Arrays.asList(
            "disp", "printf", "fprintf", "sprintf", "plot", "sin", "cos", "tan", "exp", "log",
            "sqrt", "abs", "zeros", "ones", "eye", "size", "length", "sum", "max", "min", "inv",
            "det", "eig", "fft", "ifft", "format", "clear", "clc", "who", "error", "warning",
            "linspace", "logspace", "num2str", "mat2str", "str2num", "strcmp", "find", "sort",
            "grid", "hold", "xlabel", "ylabel", "title", "legend", "figure", "close"));

    static List<Token> tokenize(CharSequence e) {
        List<Token> out = new ArrayList<>();
        int len = e.length();
        int i = 0;
        while (i < len) {
            char c = e.charAt(i);
            // Kommentar
            if (c == '%' || c == '#') {
                int start = i;
                while (i < len && e.charAt(i) != '\n') i++;
                out.add(new Token(start, i, Kind.COMMENT));
                continue;
            }
            // Zeichenkette in doppelten Anfuehrungszeichen
            if (c == '"') {
                int start = i;
                i++;
                while (i < len) {
                    char d = e.charAt(i);
                    if (d == '\\') { i += 2; continue; }
                    i++;
                    if (d == '"') break;
                }
                out.add(new Token(start, Math.min(i, len), Kind.STRING));
                continue;
            }
            // Zeichenkette in einfachen Anfuehrungszeichen (Transposition ausnehmen)
            if (c == '\'') {
                int prev = i - 1;
                while (prev >= 0 && (e.charAt(prev) == ' ' || e.charAt(prev) == '\t')) prev--;
                boolean transpose = false;
                if (prev >= 0) {
                    char p = e.charAt(prev);
                    // auch .' (nicht-konjugierte Transposition) und "abc"' sind Transpositionen
                    if (Character.isLetterOrDigit(p) || p == ')' || p == ']' || p == '}'
                            || p == '\'' || p == '"' || p == '.') {
                        transpose = true;
                    }
                }
                if (transpose) {
                    i++;
                    continue;
                }
                int start = i;
                i++;
                while (i < len) {
                    char d = e.charAt(i);
                    i++;
                    if (d == '\'') {
                        if (i < len && e.charAt(i) == '\'') { i++; continue; }
                        break;
                    }
                    if (d == '\n') break;
                }
                out.add(new Token(start, Math.min(i, len), Kind.STRING));
                continue;
            }
            // Zahl
            if (Character.isDigit(c) || (c == '.' && i + 1 < len && Character.isDigit(e.charAt(i + 1)))) {
                int start = i;
                boolean dotSeen = c == '.';
                if (dotSeen) i++;
                while (i < len && Character.isDigit(e.charAt(i))) i++;
                if (!dotSeen && i < len && e.charAt(i) == '.') {
                    // Dezimalpunkt nur konsumieren, wenn nicht ".." (Fortsetzung) folgt
                    if (!(i + 1 < len && e.charAt(i + 1) == '.')) {
                        i++;
                        while (i < len && Character.isDigit(e.charAt(i))) i++;
                    }
                }
                if (i < len && (e.charAt(i) == 'e' || e.charAt(i) == 'E')) {
                    int save = i;
                    i++;
                    if (i < len && (e.charAt(i) == '+' || e.charAt(i) == '-')) i++;
                    int d0 = i;
                    while (i < len && Character.isDigit(e.charAt(i))) i++;
                    if (d0 == i) i = save;
                }
                out.add(new Token(start, i, Kind.NUMBER));
                continue;
            }
            // Bezeichner
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < len && (Character.isLetterOrDigit(e.charAt(i)) || e.charAt(i) == '_')) i++;
                String word = e.subSequence(start, i).toString();
                int look = i;
                while (look < len && (e.charAt(look) == ' ' || e.charAt(look) == '\t')) look++;
                boolean isFunc = look < len && e.charAt(look) == '(';
                if (KEYWORDS.contains(word)) {
                    out.add(new Token(start, i, Kind.KEYWORD));
                } else if (isFunc || BUILTINS.contains(word)) {
                    out.add(new Token(start, i, Kind.FUNCTION));
                }
                continue;
            }
            i++;
        }
        return out;
    }
}
