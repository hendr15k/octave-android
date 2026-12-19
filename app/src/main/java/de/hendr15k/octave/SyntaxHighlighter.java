package de.hendr15k.octave;

import android.content.Context;
import android.text.Editable;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

/** Leichte Syntax-Hervorhebung fuer Octave-Quelltext (Kommentare, Zeichenketten, Schluesselwoerter, Zahlen, Funktionsaufrufe). */
final class SyntaxHighlighter {
    private SyntaxHighlighter() {}

    static final class SyntaxSpan extends ForegroundColorSpan {
        SyntaxSpan(int color) { super(color); }
    }

    static void highlight(Editable e, Context ctx) {
        int len = e.length();
        if (len == 0) return;
        // IME-Composing nicht stoeren: vor dem Entfernen pruefen, damit
        // laufende Eingaben ihre Hervorhebung nicht halb verlieren.
        Object[] spans = e.getSpans(0, len, Object.class);
        for (Object sp : spans) {
            if (!(sp instanceof SyntaxSpan) && sp.getClass().getName().contains("Composing")) return;
        }
        for (Object sp : spans) {
            if (sp instanceof SyntaxSpan) e.removeSpan(sp);
        }
        int cComment = ctx.getColor(R.color.comment);
        int cString = ctx.getColor(R.color.string_color);
        int cKeyword = ctx.getColor(R.color.keyword);
        int cNumber = ctx.getColor(R.color.number);
        int cFunc = ctx.getColor(R.color.func_color);

        for (OctaveTokenizer.Token t : OctaveTokenizer.tokenize(e)) {
            int start = Math.min(t.start, len);
            int end = Math.min(t.end, len);
            if (start >= end) continue;
            int color;
            switch (t.kind) {
                case COMMENT: color = cComment; break;
                case STRING: color = cString; break;
                case NUMBER: color = cNumber; break;
                case KEYWORD: color = cKeyword; break;
                case FUNCTION: color = cFunc; break;
                default: continue;
            }
            e.setSpan(new SyntaxSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
}
