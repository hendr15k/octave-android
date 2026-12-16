package de.hendr15k.octave.engine;

import java.util.Locale;

/** Zahlen- und Matrixformatierung im Stil von Octave (format short / format long). */
public final class Format {
    private Format() {}

    public static String display(Value v, boolean longFmt) {
        if (v == null || v.isVoid()) return "";
        if (v.kind == Value.Kind.CHAR) return v.text;
        if (v.kind == Value.Kind.NUM) {
            if (v.numel() == 1) return scalarDisplay(v, longFmt);
            return matrix(v, longFmt);
        }
        if (v.kind == Value.Kind.FUNC) return String.valueOf(v.data);
        return "";
    }

    public static String scalarDisplay(Value v, boolean longFmt) {
        double a = v.re[0], b = v.im[0];
        if (b == 0) return fmtReal(a, longFmt, false);
        return fmtComplex(a, b, longFmt, false);
    }

    /** Formatierung eines einzelnen reellen Skalars (fuer num2str etc.). */
    public static String realScalar(double v, boolean longFmt) {
        return fmtReal(v, longFmt, false);
    }

    static String fmtReal(double v, boolean longFmt, boolean forceFraction) {
        if (Double.isNaN(v)) return "NaN";
        if (Double.isInfinite(v)) return v > 0 ? "Inf" : "-Inf";
        if (v == 0) return "0";
        boolean isInt = v == Math.rint(v) && Math.abs(v) < 1e10;
        if (isInt && !forceFraction) return String.valueOf((long) v);
        double av = Math.abs(v);
        if (longFmt) {
            if (av >= 1e10 || av < 1e-4) return sci(v, 15);
            String s = String.format(Locale.US, "%.15f", v);
            return trimZeros(s);
        }
        if (av >= 1e5 || av < 1e-4) return sci(v, 4);
        return String.format(Locale.US, "%.4f", v);
    }

    static String sci(double v, int prec) {
        return String.format(Locale.US, "%." + prec + "e", v);
    }

    static String trimZeros(String s) {
        if (s.indexOf('.') < 0) return s;
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') end--;
        if (end > 0 && s.charAt(end - 1) == '.') end--;
        return s.substring(0, end);
    }

    static String fmtComplex(double a, double b, boolean longFmt, boolean forceFraction) {
        String imagStr = fmtReal(Math.abs(b), longFmt, forceFraction) + "i";
        if (a == 0) return (b < 0 ? "-" : "") + imagStr;
        return fmtReal(a, longFmt, forceFraction) + (b < 0 ? " - " : " + ") + imagStr;
    }

    static String matrix(Value v, boolean longFmt) {
        if (v.rows == 0 || v.cols == 0) return "[]";
        boolean anyImag = !v.isRealExact();
        boolean allInt = true;
        boolean anySci = false;
        for (int i = 0; i < v.re.length; i++) {
            for (int part = 0; part < 2; part++) {
                double val = part == 0 ? v.re[i] : v.im[i];
                double av = Math.abs(val);
                if (val != Math.rint(val) || av >= 1e10) allInt = false;
                if (part == 0 && !longFmt && (av >= 1e5 || (av > 0 && av < 1e-4))) anySci = true;
            }
        }
        boolean forceFraction = !allInt && !anySci;
        String[][] cells = new String[v.rows][v.cols];
        int[] width = new int[v.cols];
        for (int r = 0; r < v.rows; r++) {
            for (int c = 0; c < v.cols; c++) {
                double a = v.reAt(r, c);
                double b = v.imAt(r, c);
                String s = anyImag ? fmtComplex(a, b, longFmt, forceFraction)
                        : fmtReal(a, longFmt, forceFraction);
                cells[r][c] = s;
                if (s.length() > width[c]) width[c] = s.length();
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < v.rows; r++) {
            if (r > 0) sb.append('\n');
            sb.append("  ");
            for (int c = 0; c < v.cols; c++) {
                if (c > 0) sb.append("  ");
                String s = cells[r][c];
                for (int k = s.length(); k < width[c]; k++) sb.append(' ');
                sb.append(s);
            }
        }
        return sb.toString();
    }

    /** Kompakte Darstellung fuer mat2str. */
    public static String mat2str(Value v, boolean longFmt) {
        if (v.isScalar()) {
            if (!v.isRealExact()) {
                double a = v.scalarRe(), b = v.scalarIm();
                if (a == 0) return fmtReal(b, longFmt, false) + "i";
                return "(" + fmtReal(a, longFmt, false) + (b < 0 ? "-" : "+") + fmtReal(Math.abs(b), longFmt, false) + "i)";
            }
            return fmtReal(v.scalarRe(), longFmt, false);
        }
        StringBuilder sb = new StringBuilder("[");
        for (int r = 0; r < v.rows; r++) {
            if (r > 0) sb.append("; ");
            for (int c = 0; c < v.cols; c++) {
                if (c > 0) sb.append(' ');
                double a = v.reAt(r, c), b = v.imAt(r, c);
                if (b == 0) sb.append(fmtReal(a, longFmt, false));
                else {
                    if (a == 0) sb.append(fmtReal(b, longFmt, false)).append('i');
                    else sb.append('(').append(fmtReal(a, longFmt, false)).append(b < 0 ? '-' : '+')
                            .append(fmtReal(Math.abs(b), longFmt, false)).append('i');
                    if (b != 0) sb.append(')');
                }
            }
        }
        sb.append(']');
        return sb.toString();
    }

    /** Ein Element als String mit erzwungener Nachkommazahl (fuer num2str von Matrizen). */
    public static String num2strScalar(double v, boolean longFmt) {
        String s = fmtReal(v, longFmt, false);
        return s;
    }
}
