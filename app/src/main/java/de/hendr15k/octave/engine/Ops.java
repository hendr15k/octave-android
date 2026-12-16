package de.hendr15k.octave.engine;

/** Matrizenarithmetik mit komplexen Zahlen, Broadcasting und linearen Gleichungssystemen. */
public final class Ops {
    private Ops() {}

    public interface UnaryOp {
        double[] apply(double re, double im);
    }

    static OctaveError err(String msg, int line) {
        return new OctaveError(msg, line);
    }

    static String dims(Value v) {
        return v.rows + "x" + v.cols;
    }

    public static Value toNumeric(Value v, int line) {
        if (v.isNum()) return v;
        if (v.isChar()) {
            int n = v.text.length();
            double[] d = new double[n];
            for (int i = 0; i < n; i++) d[i] = v.text.charAt(i);
            return Value.reals(n == 0 ? 0 : 1, n, d);
        }
        throw err("numerischer Wert erwartet, gefunden " + v.kind, line);
    }

    // ---------- Komplexe Gleitkomma-Helfer ----------

    public static double[] cmul(double ar, double ai, double br, double bi) {
        return new double[]{ar * br - ai * bi, ar * bi + ai * br};
    }

    public static double[] cdiv(double ar, double ai, double br, double bi) {
        double d = br * br + bi * bi;
        if (d == 0) {
            return new double[]{Double.NaN, Double.NaN};
        }
        return new double[]{(ar * br + ai * bi) / d, (ai * br - ar * bi) / d};
    }

    public static double[] cadd(double ar, double ai, double br, double bi) {
        return new double[]{ar + br, ai + bi};
    }

    public static double[] cpow(double ar, double ai, double br, double bi) {
        if (ai == 0 && bi == 0) {
            if (ar == 0) {
                if (br > 0) return new double[]{0, 0};
                if (br == 0) return new double[]{1, 0};
                return new double[]{Double.POSITIVE_INFINITY, 0};
            }
            if (ar > 0) return new double[]{Math.pow(ar, br), 0};
            // negative Basis, reeller Exponent
            if (br == Math.rint(br) && Math.abs(br) < 1e9) {
                double r = Math.pow(-ar, br);
                double sign = (((long) br) & 1L) != 0 ? -1.0 : 1.0;
                return new double[]{sign * r, 0};
            }
            double ln = Math.log(-ar);
            double mag = Math.exp(br * ln);
            return new double[]{mag * Math.cos(br * Math.PI), mag * Math.sin(br * Math.PI)};
        }
        double r = Math.hypot(ar, ai);
        if (r == 0) {
            // 0^(br+i bi): bei Re>0 → 0, sonst NaN/Inf
            if (br > 0) return new double[]{0, 0};
            return new double[]{Double.NaN, Double.NaN};
        }
        double ln = Math.log(r);
        double th = Math.atan2(ai, ar);
        double er = br * ln - bi * th;
        double ei = bi * ln + br * th;
        double m = Math.exp(er);
        return new double[]{m * Math.cos(ei), m * Math.sin(ei)};
    }

    public static double[] cexp(double ar, double ai) {
        double m = Math.exp(ar);
        return new double[]{m * Math.cos(ai), m * Math.sin(ai)};
    }

    public static double[] clog(double ar, double ai) {
        return new double[]{Math.log(Math.hypot(ar, ai)), Math.atan2(ai, ar)};
    }

    public static double[] csqrt(double ar, double ai) {
        if (ai == 0) {
            if (ar >= 0) return new double[]{Math.sqrt(ar), 0};
            return new double[]{0, Math.sqrt(-ar)};
        }
        double r = Math.hypot(ar, ai);
        double re = Math.sqrt((r + ar) / 2);
        double im = Math.sqrt((r - ar) / 2);
        if (ai < 0) im = -im;
        return new double[]{re, im};
    }

    // ---------- Elementweise Operatoren mit Broadcasting ----------

    static int[] broadcastDims(Value a, Value b, int line) {
        boolean rowsOk = a.rows == b.rows || a.rows == 1 || b.rows == 1;
        boolean colsOk = a.cols == b.cols || a.cols == 1 || b.cols == 1;
        if (!rowsOk || !colsOk) throw err("Operator nicht anwendbar auf " + dims(a) + " und " + dims(b), line);
        return new int[]{Math.max(a.rows, b.rows), Math.max(a.cols, b.cols)};
    }

    public static Value elemBinary(Value a, Value b, String op, int line) {
        a = toNumeric(a, line);
        b = toNumeric(b, line);
        if (a.numel() == 0 || b.numel() == 0) return Value.reals(0, 0, new double[0]);
        int[] dm = broadcastDims(a, b, line);
        int rows = dm[0], cols = dm[1];
        int n = rows * cols;
        double[] re = new double[n], im = new double[n];
        for (int c = 0; c < cols; c++) {
            int ac = a.cols == 1 ? 0 : c;
            int bc = b.cols == 1 ? 0 : c;
            for (int r = 0; r < rows; r++) {
                int ar = a.rows == 1 ? 0 : r;
                int br = b.rows == 1 ? 0 : r;
                double xr = a.reAt(ar, ac), xi = a.imAt(ar, ac);
                double yr = b.reAt(br, bc), yi = b.imAt(br, bc);
                int idx = r + c * rows;
                switch (op) {
                    case "+":
                        re[idx] = xr + yr; im[idx] = xi + yi; break;
                    case "-":
                        re[idx] = xr - yr; im[idx] = xi - yi; break;
                    case ".*":
                        re[idx] = xr * yr - xi * yi; im[idx] = xr * yi + xi * yr; break;
                    case "./": {
                        double d = yr * yr + yi * yi;
                        re[idx] = (xr * yr + xi * yi) / d;
                        im[idx] = (xi * yr - xr * yi) / d;
                        break;
                    }
                    case ".\\": {
                        double d = xr * xr + xi * xi;
                        re[idx] = (yr * xr + yi * xi) / d;
                        im[idx] = (yi * xr - yr * xi) / d;
                        break;
                    }
                    case ".^": {
                        double[] p = cpow(xr, xi, yr, yi);
                        re[idx] = p[0]; im[idx] = p[1];
                        break;
                    }
                    case "==":
                        re[idx] = (xr == yr && xi == yi) ? 1 : 0; break;
                    case "~=":
                        re[idx] = (xr == yr && xi == yi) ? 0 : 1; break;
                    case "<":
                        re[idx] = xr < yr ? 1 : 0; break;
                    case "<=":
                        re[idx] = xr <= yr ? 1 : 0; break;
                    case ">":
                        re[idx] = xr > yr ? 1 : 0; break;
                    case ">=":
                        re[idx] = xr >= yr ? 1 : 0; break;
                    case "&":
                        re[idx] = ((xr != 0 || xi != 0) && (yr != 0 || yi != 0)) ? 1 : 0; break;
                    case "|":
                        re[idx] = ((xr != 0 || xi != 0) || (yr != 0 || yi != 0)) ? 1 : 0; break;
                    default:
                        throw err("unbekannter Operator " + op, line);
                }
            }
        }
        return Value.num(rows, cols, re, im);
    }

    public interface BinaryOp {
        double[] apply(double ar, double ai, double br, double bi);
    }

    public static Value mapBinary(Value a, Value b, BinaryOp op, int line) {
        a = toNumeric(a, line);
        b = toNumeric(b, line);
        if (a.numel() == 0 || b.numel() == 0) return Value.reals(0, 0, new double[0]);
        int[] dm = broadcastDims(a, b, line);
        int rows = dm[0], cols = dm[1];
        int n = rows * cols;
        double[] re = new double[n], im = new double[n];
        for (int c = 0; c < cols; c++) {
            int ac = a.cols == 1 ? 0 : c;
            int bc = b.cols == 1 ? 0 : c;
            for (int r = 0; r < rows; r++) {
                int ar = a.rows == 1 ? 0 : r;
                int br = b.rows == 1 ? 0 : r;
                double[] res = op.apply(a.reAt(ar, ac), a.imAt(ar, ac), b.reAt(br, bc), b.imAt(br, bc));
                int idx = r + c * rows;
                re[idx] = res[0];
                im[idx] = res[1];
            }
        }
        return Value.num(rows, cols, re, im);
    }

    public static Value mapUnary(Value v, UnaryOp op, int line) {
        v = toNumeric(v, line);
        int n = v.re.length;
        double[] re = new double[n], im = new double[n];
        for (int i = 0; i < n; i++) {
            double[] r = op.apply(v.re[i], v.im[i]);
            re[i] = r[0];
            im[i] = r[1];
        }
        return Value.num(v.rows, v.cols, re, im);
    }

    // ---------- Matrixoperationen ----------

    public static Value multiply(Value a, Value b, int line) {
        if (a.isChar() || b.isChar()) return elemBinary(a, b, ".*", line);
        if ((a.isScalar() && b.isScalar())) {
            return elemBinary(a, b, ".*", line);
        }
        if (a.isScalar() || b.isScalar()) return elemBinary(a, b, ".*", line);
        if (a.cols != b.rows) {
            throw err("Operator *: nicht konforme Argumente (" + dims(a) + " * " + dims(b) + ")", line);
        }
        int m = a.rows, k = a.cols, n = b.cols;
        double[] re = new double[m * n], im = new double[m * n];
        for (int i = 0; i < m; i++) {
            for (int p = 0; p < k; p++) {
                double ar = a.re[i + p * m], ai = a.im[i + p * m];
                if (ar == 0 && ai == 0) continue;
                for (int j = 0; j < n; j++) {
                    double br = b.re[p + j * k], bi = b.im[p + j * k];
                    int idx = i + j * m;
                    re[idx] += ar * br - ai * bi;
                    im[idx] += ar * bi + ai * br;
                }
            }
        }
        return Value.num(m, n, re, im);
    }

    public static Value transpose(Value v, boolean conjugate, int line) {
        if (v.isChar()) return v;
        if (!v.isNum()) throw err("Transposition erfordert eine numerische Matrix", line);
        int m = v.rows, n = v.cols;
        double[] re = new double[m * n], im = new double[m * n];
        for (int r = 0; r < m; r++) {
            for (int c = 0; c < n; c++) {
                re[c + r * n] = v.reAt(r, c);
                double iv = v.imAt(r, c);
                im[c + r * n] = conjugate ? -iv : iv;
            }
        }
        return Value.num(n, m, re, im);
    }

    public static Value negate(Value v, int line) {
        return mapUnary(v, (a, b) -> new double[]{-a, -b}, line);
    }

    public static Value identity(int n) {
        double[] d = new double[n * n];
        for (int i = 0; i < n; i++) d[i + i * n] = 1;
        return Value.reals(n, n, d);
    }

    /** Loest A*X = B fuer quadratisches A mittels Gauss-Jordan mit Spaltenpivot. */
    public static Value mldivide(Value A, Value B, int line) {
        if (A.isScalar()) {
            double[] s = cdiv(1, 0, A.scalarRe(), A.scalarIm());
            Value inv = Value.complex(s[0], s[1]);
            return elemBinary(B, inv, ".*", line);
        }
        if (!A.isNum() || !B.isNum() && !B.isChar()) {
            if (B.isChar()) B = toNumeric(B, line);
            else throw err("Operator \\: numerische Matrizen erwartet", line);
        }
        if (B.isChar()) B = toNumeric(B, line);
        if (A.rows != A.cols) {
            throw err("Operator \\: Matrix muss quadratisch sein (" + dims(A) + ")", line);
        }
        int n = A.rows;
        if (B.rows != n) {
            throw err("Operator \\: nicht konforme Argumente (" + dims(A) + " \\ " + dims(B) + ")", line);
        }
        int k = B.cols;
        int w = n + k;
        double[] re = new double[n * w], im = new double[n * w];
        double maxAbs = 0;
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                re[r + c * n] = A.reAt(r, c);
                im[r + c * n] = A.imAt(r, c);
                maxAbs = Math.max(maxAbs, Math.hypot(A.reAt(r, c), A.imAt(r, c)));
            }
            for (int c = 0; c < k; c++) {
                re[r + (n + c) * n] = B.reAt(r, c);
                im[r + (n + c) * n] = B.imAt(r, c);
            }
        }
        double tol = 1e-13 * Math.max(1.0, maxAbs) * n;
        for (int col = 0; col < n; col++) {
            int piv = col;
            double best = 0;
            for (int r = col; r < n; r++) {
                double mag = Math.hypot(re[r + col * n], im[r + col * n]);
                if (mag > best) { best = mag; piv = r; }
            }
            if (best <= tol) throw err("Matrix ist singulaer (Pivot " + (col + 1) + ")", line);
            if (piv != col) {
                for (int c = 0; c < w; c++) {
                    int i1 = col + c * n, i2 = piv + c * n;
                    double t = re[i1]; re[i1] = re[i2]; re[i2] = t;
                    t = im[i1]; im[i1] = im[i2]; im[i2] = t;
                }
            }
            double pr = re[col + col * n], pi = im[col + col * n];
            for (int c = col; c < w; c++) {
                int i = col + c * n;
                double[] q = cdiv(re[i], im[i], pr, pi);
                re[i] = q[0]; im[i] = q[1];
            }
            for (int r = 0; r < n; r++) {
                if (r == col) continue;
                double fr = re[r + col * n], fi = im[r + col * n];
                if (fr == 0 && fi == 0) continue;
                for (int c = col; c < w; c++) {
                    int ip = col + c * n, ir = r + c * n;
                    double pr2 = re[ip], pi2 = im[ip];
                    re[ir] -= fr * pr2 - fi * pi2;
                    im[ir] -= fr * pi2 + fi * pr2;
                }
            }
        }
        double[] rr = new double[n * k], ri = new double[n * k];
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < k; c++) {
                rr[r + c * n] = re[r + (n + c) * n];
                ri[r + c * n] = im[r + (n + c) * n];
            }
        }
        return Value.num(n, k, rr, ri);
    }

    public static Value mrdivide(Value A, Value B, int line) {
        if (B.isScalar()) {
            double[] inv = cdiv(1, 0, B.scalarRe(), B.scalarIm());
            return elemBinary(A, Value.complex(inv[0], inv[1]), ".*", line);
        }
        if (A.isScalar()) {
            Value invB = inverse(B, line);
            return elemBinary(A, invB, ".*", line);
        }
        Value Bt = transpose(B, true, line);
        Value At = transpose(A, true, line);
        Value Xt = mldivide(Bt, At, line);
        return transpose(Xt, true, line);
    }

    public static Value inverse(Value A, int line) {
        if (!A.isNum()) throw err("inv: numerische Matrix erwartet", line);
        if (A.rows != A.cols) throw err("inv: Matrix muss quadratisch sein (" + dims(A) + ")", line);
        return mldivide(A, identity(A.rows), line);
    }

    public static double[] det(Value A, int line) {
        if (!A.isNum() || A.rows != A.cols) throw err("det: quadratische Matrix erwartet", line);
        int n = A.rows;
        double[] re = new double[n * n], im = new double[n * n];
        for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) {
            re[r + c * n] = A.reAt(r, c);
            im[r + c * n] = A.imAt(r, c);
        }
        double maxAbs = 0;
        for (int i = 0; i < n * n; i++) maxAbs = Math.max(maxAbs, Math.hypot(re[i], im[i]));
        double tol = 1e-14 * Math.max(1.0, maxAbs) * Math.max(1, n);
        double dr = 1, di = 0;
        int sign = 1;
        for (int col = 0; col < n; col++) {
            int piv = col;
            double best = 0;
            for (int r = col; r < n; r++) {
                double mag = Math.hypot(re[r + col * n], im[r + col * n]);
                if (mag > best) { best = mag; piv = r; }
            }
            if (best <= tol) return new double[]{0, 0};
            if (piv != col) {
                sign = -sign;
                for (int c = 0; c < n; c++) {
                    int i1 = col + c * n, i2 = piv + c * n;
                    double t = re[i1]; re[i1] = re[i2]; re[i2] = t;
                    t = im[i1]; im[i1] = im[i2]; im[i2] = t;
                }
            }
            double pr = re[col + col * n], pi = im[col + col * n];
            double[] prod = cmul(dr, di, pr, pi);
            dr = prod[0]; di = prod[1];
            for (int r = col + 1; r < n; r++) {
                double[] f = cdiv(re[r + col * n], im[r + col * n], pr, pi);
                if (f[0] == 0 && f[1] == 0) continue;
                for (int c = col; c < n; c++) {
                    int ip = col + c * n, ir = r + c * n;
                    double pr2 = re[ip], pi2 = im[ip];
                    re[ir] -= f[0] * pr2 - f[1] * pi2;
                    im[ir] -= f[0] * pi2 + f[1] * pr2;
                }
            }
        }
        return new double[]{sign * dr, sign * di};
    }

    public static int rank(Value A, int line) {
        if (!A.isNum()) throw err("rank: numerische Matrix erwartet", line);
        int m = A.rows, n = A.cols;
        double[] re = A.re.clone(), im = A.im.clone();
        double maxAbs = 0;
        for (int i = 0; i < re.length; i++) maxAbs = Math.max(maxAbs, Math.hypot(re[i], im[i]));
        double tol = 1e-10 * Math.max(1.0, maxAbs) * Math.max(m, n);
        int rank = 0;
        int row = 0;
        for (int col = 0; col < n && row < m; col++) {
            int piv = -1;
            double best = 0;
            for (int r = row; r < m; r++) {
                double mag = Math.hypot(re[r + col * m], im[r + col * m]);
                if (mag > best) { best = mag; piv = r; }
            }
            if (piv < 0 || best <= tol) continue;
            if (piv != row) {
                for (int c = 0; c < n; c++) {
                    int i1 = row + c * m, i2 = piv + c * m;
                    double t = re[i1]; re[i1] = re[i2]; re[i2] = t;
                    t = im[i1]; im[i1] = im[i2]; im[i2] = t;
                }
            }
            double pr = re[row + col * m], pi = im[row + col * m];
            for (int r = row + 1; r < m; r++) {
                double[] f = cdiv(re[r + col * m], im[r + col * m], pr, pi);
                if (f[0] == 0 && f[1] == 0) continue;
                for (int c = col; c < n; c++) {
                    int ip = row + c * m, ir = r + c * m;
                    double pr2 = re[ip], pi2 = im[ip];
                    re[ir] -= f[0] * pr2 - f[1] * pi2;
                    im[ir] -= f[0] * pi2 + f[1] * pr2;
                }
            }
            row++;
            rank++;
        }
        return rank;
    }

    public static Value matrixPower(Value A, double exponent, int line) {
        if (!A.isNum() || A.rows != A.cols) throw err("Operator ^: quadratische Matrix erwartet", line);
        if (exponent != Math.rint(exponent) || Math.abs(exponent) > 1e6) {
            throw err("Operator ^: ganzzahliger Exponent erwartet", line);
        }
        long e = (long) exponent;
        if (e == 0) return identity(A.rows);
        Value base = A;
        if (e < 0) {
            base = inverse(A, line);
            e = -e;
        }
        Value result = identity(A.rows);
        while (e > 0) {
            if ((e & 1) == 1) result = multiply(result, base, line);
            e >>= 1;
            if (e > 0) base = multiply(base, base, line);
        }
        return result;
    }

    public static Value range(Value start, Value step, Value stop, int line) {
        start = toNumeric(start, line);
        stop = toNumeric(stop, line);
        if (!start.isScalar() || !stop.isScalar() || (step != null && !step.isScalar())) {
            throw err("Bereichsoperator ':': Skalare erwartet", line);
        }
        double a = start.scalarRe(), s = step == null ? 1 : step.scalarRe(), b = stop.scalarRe();
        if (s == 0) return Value.reals(1, 0, new double[0]);
        double countD = Math.floor((b - a) / s + 1e-10) + 1;
        if (countD <= 0) return Value.reals(1, 0, new double[0]);
        if (countD > 5_000_000) throw err("Bereichsoperator ':': Bereich zu gross", line);
        int count = (int) countD;
        double[] d = new double[count];
        for (int i = 0; i < count; i++) d[i] = a + i * s;
        return Value.reals(1, count, d);
    }
}
