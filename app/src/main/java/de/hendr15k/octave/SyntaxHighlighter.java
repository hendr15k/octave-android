package de.hendr15k.octave;

import android.content.Context;
import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Leichte Syntax-Hervorhebung fuer Octave-Quelltext (Kommentare, Zeichenketten, Schluesselwoerter, Zahlen, Funktionsaufrufe). */
final class SyntaxHighlighter {
    private SyntaxHighlighter() {}

    static final class SyntaxSpan extends ForegroundColorSpan {
        SyntaxSpan(int color) { super(color); }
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

    static void highlight(Editable e, Context ctx) {
        int len = e.length();
        if (len == 0) return;
        // IME-Composing nicht stoeren
        Object[] spans = e.getSpans(0, len, Object.class);
        for (Object sp : spans) {
            if (sp instanceof SyntaxSpan) e.removeSpan(sp);
            else if (sp.getClass().getName().contains("Composing")) return;
        }
        int cComment = ctx.getColor(R.color.comment);
        int cString = ctx.getColor(R.color.string_color);
        int cKeyword = ctx.getColor(R.color.keyword);
        int cNumber = ctx.getColor(R.color.number);
        int cFunc = ctx.getColor(R.color.func_color);

        int i = 0;
        while (i < len) {
            char c = e.charAt(i);
            // Kommentar
            if (c == '%' || c == '#') {
                int start = i;
                while (i < len && e.charAt(i) != '\n') i++;
                e.setSpan(new SyntaxSpan(cComment), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
                e.setSpan(new SyntaxSpan(cString), start, Math.min(i, len), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            // Zeichenkette in einfachen Anfuehrungszeichen (Transposition ausnehmen)
            if (c == '\'') {
                int prev = i - 1;
                while (prev >= 0 && (e.charAt(prev) == ' ' || e.charAt(prev) == '\t')) prev--;
                boolean transpose = false;
                if (prev >= 0) {
                    char p = e.charAt(prev);
                    if (Character.isLetterOrDigit(p) || p == ')' || p == ']' || p == '}' || p == '\'') transpose = true;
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
                e.setSpan(new SyntaxSpan(cString), start, Math.min(i, len), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
                e.setSpan(new SyntaxSpan(cNumber), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            // Bezeichner
            if (Character.isLetter(c) || c == '_') {
                int start = i;
                while (i < len && (Character.isLetterOrDigit(e.charAt(i)) || e.charAt(i) == '_')) i++;
                String word = e.subSequence(start, i).toString();
                boolean isFunc = i < len && e.charAt(i) == '(';
                if (KEYWORDS.contains(word)) {
                    e.setSpan(new SyntaxSpan(cKeyword), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } else if (isFunc || BUILTINS.contains(word)) {
                    e.setSpan(new SyntaxSpan(cFunc), start, i, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }
            i++;
        }
    }
}
