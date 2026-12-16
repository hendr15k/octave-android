package de.hendr15k.octave.engine;

public final class Token {
    public enum Type { NUM, IMAG, IDENT, KW, STR, OP, NL, EOF }

    public final Type type;
    public final String text;
    public final double num;
    public final int line;
    public final boolean spaceBefore;
    public final boolean spaceAfter;

    public Token(Type type, String text, double num, int line, boolean spaceBefore, boolean spaceAfter) {
        this.type = type;
        this.text = text;
        this.num = num;
        this.line = line;
        this.spaceBefore = spaceBefore;
        this.spaceAfter = spaceAfter;
    }

    @Override
    public String toString() {
        return type + "(" + (type == Type.NUM || type == Type.IMAG ? String.valueOf(num) : text) + ")";
    }
}
