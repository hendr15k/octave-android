package de.hendr15k.octave.engine;

/** Ein Wert der Octave-Laufzeit: numerische Matrix (komplex), Zeichenkette, Funktionshandle oder VOID. */
public final class Value {
    public enum Kind { NUM, CHAR, FUNC, VOID }

    public static final Value VOID = new Value(Kind.VOID, 0, 0, null, null, null, null);

    public final Kind kind;
    public final int rows, cols;
    public final double[] re, im; // Spalten-major, Laenge rows*cols, nur bei NUM gesetzt
    public final String text;     // nur bei CHAR gesetzt
    public final Object data;     // nur bei FUNC gesetzt (Interpreter.FunctionHandle)

    private Value(Kind kind, int rows, int cols, double[] re, double[] im, String text, Object data) {
        this.kind = kind;
        this.rows = rows;
        this.cols = cols;
        this.re = re;
        this.im = im;
        this.text = text;
        this.data = data;
    }

    public static Value num(int rows, int cols, double[] re, double[] im) {
        if (im == null) im = new double[re.length];
        for (int i = 0; i < re.length; i++) {
            if (re[i] == 0) re[i] = 0.0;
            if (im[i] == 0) im[i] = 0.0;
        }
        return new Value(Kind.NUM, rows, cols, re, im, null, null);
    }

    public static Value reals(int rows, int cols, double[] re) {
        return num(rows, cols, re, null);
    }

    public static Value scalar(double v) {
        return reals(1, 1, new double[]{v});
    }

    public static Value complex(double a, double b) {
        return num(1, 1, new double[]{a}, new double[]{b});
    }

    /** Aus zeilenweiser double[row][col]-Matrix. */
    public static Value fromRows(double[][] m) {
        int rows = m.length;
        int cols = rows == 0 ? 0 : (m[0] == null ? 0 : m[0].length);
        double[] d = new double[rows * cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) d[r + c * rows] = m[r][c];
        }
        return reals(rows, cols, d);
    }

    public static Value rowVector(double... vals) {
        return reals(1, vals.length, vals.clone());
    }

    public static Value colVector(double... vals) {
        return reals(vals.length, 1, vals.clone());
    }

    public static Value str(String s) {
        return new Value(Kind.CHAR, s.isEmpty() ? 0 : 1, s.length(), null, null, s, null);
    }

    public static Value func(Object handle) {
        return new Value(Kind.FUNC, 1, 1, null, null, null, handle);
    }

    public boolean isNum() { return kind == Kind.NUM; }
    public boolean isChar() { return kind == Kind.CHAR; }
    public boolean isFunc() { return kind == Kind.FUNC; }
    public boolean isVoid() { return kind == Kind.VOID; }

    public boolean isScalar() { return kind == Kind.NUM && rows == 1 && cols == 1; }
    public boolean isVector() { return kind == Kind.NUM && (rows == 1 || cols == 1) && rows * cols > 0; }
    public boolean isEmptyMatrix() { return kind == Kind.NUM && rows * cols == 0; }

    public int numel() { return rows * cols; }

    public double reAt(int r, int c) { return re[r + c * rows]; }
    public double imAt(int r, int c) { return im[r + c * rows]; }
    public double reLin(int i) { return re[i]; }
    public double imLin(int i) { return im[i]; }
    public double scalarRe() { return re[0]; }
    public double scalarIm() { return im[0]; }

    public boolean isRealExact() {
        for (double v : im) if (v != 0) return false;
        return true;
    }

    public boolean isRealMatrix() { return kind == Kind.NUM && isRealExact(); }

    /** Octave-Wahrheitswert: nicht leer und ALLE Elemente != 0. */
    public boolean isTrue() {
        if (kind == Kind.CHAR) {
            if (text.isEmpty()) return false;
            for (int i = 0; i < text.length(); i++) if (text.charAt(i) == 0) return false;
            return true;
        }
        if (kind != Kind.NUM || re == null || re.length == 0) return false;
        for (int i = 0; i < re.length; i++) if (re[i] == 0 && im[i] == 0) return false;
        return true;
    }

    /** Element ist logisch wahr (fuer logische Index-Argumente). */
    public boolean elemTrue(int i) {
        return re[i] != 0 || im[i] != 0;
    }
}
