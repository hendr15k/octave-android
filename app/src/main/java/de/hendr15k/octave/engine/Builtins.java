package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Eingebaute Octave-Funktionen. */
public final class Builtins {
    public interface Fn {
        Value[] call(Interpreter it, List<Value> args, int nargout, int line);
    }

    private final Map<String, Fn> map = new HashMap<>();

    public Builtins() {
        registerAll();
    }

    public boolean has(String name) { return map.containsKey(name); }

    public Value[] call(String name, Interpreter it, List<Value> args, int nargout, int line) {
        Fn f = map.get(name);
        if (f == null) throw new OctaveError("'" + name + "' ist nicht definiert", line);
        Value[] r = f.call(it, args, nargout, line);
        return r == null ? new Value[]{Value.VOID} : r;
    }

    public Value constant(String name) {
        switch (name) {
            case "pi": return Value.scalar(Math.PI);
            case "e": return Value.scalar(Math.E);
            case "Inf": case "inf": return Value.scalar(Double.POSITIVE_INFINITY);
            case "NaN": case "nan": return Value.scalar(Double.NaN);
            case "eps": return Value.scalar(Math.ulp(1.0));
            case "true": return Value.scalar(1);
            case "false": return Value.scalar(0);
            case "i": case "j": case "I": case "J": return Value.complex(0, 1);
            default: return null;
        }
    }

    // ---------- Helfer ----------

    private static Value[] one(Value v) { return new Value[]{v}; }
    private static Value[] none() { return new Value[]{Value.VOID}; }

    private static void need(boolean ok, String msg, int line) {
        if (!ok) throw new OctaveError(msg, line);
    }

    private static Value numval(Value v, int line, String fn) {
        need(v.isNum() || v.isChar(), fn + ": numerischer Wert erwartet", line);
        return Ops.toNumeric(v, line);
    }

    private static double dscal(Value v, int line, String fn) {
        Value n = numval(v, line, fn);
        need(n.isScalar(), fn + ": Skalar erwartet", line);
        return n.scalarRe();
    }

    private static int iscal(Value v, int line, String fn) {
        double d = dscal(v, line, fn);
        need(d == Math.rint(d) && Math.abs(d) < 1e9, fn + ": ganzzahliger Skalar erwartet", line);
        return (int) d;
    }

    private static String sval(Value v, int line, String fn) {
        need(v.isChar(), fn + ": Zeichenkette erwartet", line);
        return v.text;
    }

    private void unary(String name, Ops.UnaryOp op) {
        map.put(name, (it, a, no, line) -> {
            need(a.size() == 1, name + ": 1 Argument erwartet", line);
            return one(Ops.mapUnary(a.get(0), op, line));
        });
    }

    private void binaryFn(String name, Ops.BinaryOp op) {
        map.put(name, (it, a, no, line) -> {
            need(a.size() == 2, name + ": 2 Argumente erwartet", line);
            return one(Ops.mapBinary(a.get(0), a.get(1), op, line));
        });
    }

    private void reg(String name, Fn f) { map.put(name, f); }

    // ---------- Komplexe Funktionen ----------

    static double[] csin(double a, double b) {
        return new double[]{Math.sin(a) * Math.cosh(b), Math.cos(a) * Math.sinh(b)};
    }

    static double[] ccos(double a, double b) {
        return new double[]{Math.cos(a) * Math.cosh(b), -Math.sin(a) * Math.sinh(b)};
    }

    static double[] ctan(double a, double b) {
        double[] s = csin(a, b), c = ccos(a, b);
        return Ops.cdiv(s[0], s[1], c[0], c[1]);
    }

    static double[] csinh(double a, double b) {
        return new double[]{Math.sinh(a) * Math.cos(b), Math.cosh(a) * Math.sin(b)};
    }

    static double[] ccosh(double a, double b) {
        return new double[]{Math.cosh(a) * Math.cos(b), Math.sinh(a) * Math.sin(b)};
    }

    static double[] ctanh(double a, double b) {
        double[] s = csinh(a, b), c = ccosh(a, b);
        return Ops.cdiv(s[0], s[1], c[0], c[1]);
    }

    static double[] casin(double zr, double zi) {
        double[] z2 = Ops.cmul(zr, zi, zr, zi);
        double[] s = Ops.csqrt(1 - z2[0], -z2[1]);
        double[] l = Ops.clog(-zi + s[0], zr + s[1]);
        return new double[]{l[1], -l[0]};
    }

    static double[] cacos(double zr, double zi) {
        double[] a = casin(zr, zi);
        return new double[]{Math.PI / 2 - a[0], -a[1]};
    }

    static double[] catan(double zr, double zi) {
        double[] l1 = Ops.clog(1 + zi, -zr);
        double[] l2 = Ops.clog(1 - zi, zr);
        double dr = l1[0] - l2[0], di = l1[1] - l2[1];
        return new double[]{-di / 2, dr / 2};
    }

    static double[] casinh(double zr, double zi) {
        double[] z2 = Ops.cmul(zr, zi, zr, zi);
        double[] s = Ops.csqrt(1 + z2[0], z2[1]);
        return Ops.clog(zr + s[0], zi + s[1]);
    }

    static double[] cacosh(double zr, double zi) {
        double[] z2 = Ops.cmul(zr, zi, zr, zi);
        double[] s = Ops.csqrt(z2[0] - 1, z2[1]);
        return Ops.clog(zr + s[0], zi + s[1]);
    }

    static double[] catanh(double zr, double zi) {
        double[] n = Ops.clog(1 + zr, zi);
        double[] d = Ops.clog(1 - zr, -zi);
        return new double[]{(n[0] - d[0]) / 2, (n[1] - d[1]) / 2};
    }

    // ---------- Registrierung ----------

    private void registerAll() {
        // Wurzelfunktionen und Exponentialfunktionen
        unary("sin", Builtins::csin);
        unary("cos", Builtins::ccos);
        unary("tan", Builtins::ctan);
        unary("sind", (a, b) -> csin(a * Math.PI / 180, b * Math.PI / 180));
        unary("cosd", (a, b) -> ccos(a * Math.PI / 180, b * Math.PI / 180));
        unary("tand", (a, b) -> ctan(a * Math.PI / 180, b * Math.PI / 180));
        unary("asin", Builtins::casin);
        unary("acos", Builtins::cacos);
        unary("atan", Builtins::catan);
        unary("sinh", Builtins::csinh);
        unary("cosh", Builtins::ccosh);
        unary("tanh", Builtins::ctanh);
        unary("asinh", Builtins::casinh);
        unary("acosh", Builtins::cacosh);
        unary("atanh", Builtins::catanh);
        unary("exp", Ops::cexp);
        unary("log", Ops::clog);
        unary("log2", (a, b) -> {
            double[] l = Ops.clog(a, b);
            double f = 1.0 / Math.log(2);
            return new double[]{l[0] * f, l[1] * f};
        });
        unary("log10", (a, b) -> {
            double[] l = Ops.clog(a, b);
            double f = 1.0 / Math.log(10);
            return new double[]{l[0] * f, l[1] * f};
        });
        unary("sqrt", Ops::csqrt);
        unary("cbrt", (a, b) -> Ops.cpow(a, b, 1.0 / 3.0, 0));
        unary("abs", (a, b) -> new double[]{Math.hypot(a, b), 0});
        unary("angle", (a, b) -> new double[]{Math.atan2(b, a), 0});
        unary("arg", (a, b) -> new double[]{Math.atan2(b, a), 0});
        unary("real", (a, b) -> new double[]{a, 0});
        unary("imag", (a, b) -> new double[]{b, 0});
        unary("conj", (a, b) -> new double[]{a, -b});
        unary("round", (a, b) -> new double[]{Math.rint(a), Math.rint(b)});
        unary("floor", (a, b) -> new double[]{Math.floor(a), Math.floor(b)});
        unary("ceil", (a, b) -> new double[]{Math.ceil(a), Math.ceil(b)});
        unary("fix", (a, b) -> new double[]{a < 0 ? Math.ceil(a) : Math.floor(a), b < 0 ? Math.ceil(b) : Math.floor(b)});
        unary("sign", (a, b) -> {
            double m = Math.hypot(a, b);
            return m == 0 ? new double[]{0, 0} : new double[]{a / m, b / m};
        });
        unary("isnan", (a, b) -> new double[]{(Double.isNaN(a) || Double.isNaN(b)) ? 1 : 0, 0});
        unary("isinf", (a, b) -> new double[]{(Double.isInfinite(a) || Double.isInfinite(b)) ? 1 : 0, 0});
        unary("isfinite", (a, b) -> new double[]{
                !Double.isNaN(a) && !Double.isInfinite(a) && !Double.isNaN(b) && !Double.isInfinite(b) ? 1 : 0, 0});
        unary("deg2rad", (a, b) -> new double[]{a * Math.PI / 180, b * Math.PI / 180});
        unary("rad2deg", (a, b) -> new double[]{a * 180 / Math.PI, b * 180 / Math.PI});
        unary("erf", (a, b) -> new double[]{erfApprox(a), 0});

        binaryFn("mod", (ar, ai, br, bi) -> {
            if (br == 0) return new double[]{ar, 0};
            return new double[]{ar - br * Math.floor(ar / br), 0};
        });
        binaryFn("rem", (ar, ai, br, bi) -> {
            if (br == 0) return new double[]{Double.NaN, 0};
            double q = ar / br;
            double t = q < 0 ? Math.ceil(q) : Math.floor(q);
            return new double[]{ar - br * t, 0};
        });
        binaryFn("atan2", (yr, yi, xr, xi) -> new double[]{Math.atan2(yr, xr), 0});
        binaryFn("hypot", (ar, ai, br, bi) -> new double[]{Math.hypot(ar, br), 0});
        binaryFn("power", (ar, ai, br, bi) -> Ops.cpow(ar, ai, br, bi));

        // Reduktionen
        reg("sum", (it, a, no, line) -> reduce(a, no, R_SUM, line, "sum"));
        reg("prod", (it, a, no, line) -> reduce(a, no, R_PROD, line, "prod"));
        reg("mean", (it, a, no, line) -> reduce(a, no, R_MEAN, line, "mean"));
        reg("median", (it, a, no, line) -> reduce(a, no, R_MEDIAN, line, "median"));
        reg("any", (it, a, no, line) -> reduce(a, no, R_ANY, line, "any"));
        reg("all", (it, a, no, line) -> reduce(a, no, R_ALL, line, "all"));
        reg("std", (it, a, no, line) -> reduce(a, no, R_STD, line, "std"));
        reg("var", (it, a, no, line) -> reduce(a, no, R_VAR, line, "var"));
        reg("min", (it, a, no, line) -> minmax(a, no, false, line));
        reg("max", (it, a, no, line) -> minmax(a, no, true, line));

        reg("cumsum", (it, a, no, line) -> one(cumulative(a, line, true)));
        reg("cumprod", (it, a, no, line) -> one(cumulative(a, line, false)));
        reg("diff", (it, a, no, line) -> one(diffFn(a, line)));
        reg("sort", (it, a, no, line) -> sortFn(a, no, line));
        reg("find", (it, a, no, line) -> findFn(a, no, line));

        // Matrixerzeugung
        reg("zeros", (it, a, no, line) -> one(fillMatrix(a, 0, line, "zeros")));
        reg("ones", (it, a, no, line) -> one(fillMatrix(a, 1, line, "ones")));
        reg("eye", (it, a, no, line) -> one(eyeFn(a, line)));
        reg("rand", (it, a, no, line) -> one(randFn(it, a, false, line)));
        reg("randn", (it, a, no, line) -> one(randFn(it, a, true, line)));
        reg("linspace", (it, a, no, line) -> one(linspaceFn(a, false, line)));
        reg("logspace", (it, a, no, line) -> one(linspaceFn(a, true, line)));
        reg("diag", (it, a, no, line) -> one(diagFn(a, line)));
        reg("reshape", (it, a, no, line) -> one(reshapeFn(a, line)));
        reg("repmat", (it, a, no, line) -> one(repmatFn(a, line)));
        reg("cat", (it, a, no, line) -> one(catFn(a, line)));
        reg("horzcat", (it, a, no, line) -> one(catFnPrepend(2, a, line)));
        reg("vertcat", (it, a, no, line) -> one(catFnPrepend(1, a, line)));
        reg("fliplr", (it, a, no, line) -> flipFn(a, true, line));
        reg("flipud", (it, a, no, line) -> flipFn(a, false, line));
        reg("rot90", (it, a, no, line) -> one(rot90Fn(a, line)));
        reg("triu", (it, a, no, line) -> one(triFn(a, true, line)));
        reg("tril", (it, a, no, line) -> one(triFn(a, false, line)));
        reg("transpose", (it, a, no, line) -> {
            need(a.size() == 1, "transpose: 1 Argument erwartet", line);
            return one(Ops.transpose(a.get(0), false, line));
        });
        reg("ctranspose", (it, a, no, line) -> {
            need(a.size() == 1, "ctranspose: 1 Argument erwartet", line);
            return one(Ops.transpose(a.get(0), true, line));
        });

        // Groesse / Eigenschaften
        reg("size", (it, a, no, line) -> sizeFn(a, no, line));
        reg("length", (it, a, no, line) -> {
            need(a.size() == 1, "length: 1 Argument erwartet", line);
            Value v = a.get(0);
            int len = (v.isChar()) ? v.text.length() : (v.isNum() ? (v.numel() == 0 ? 0 : Math.max(v.rows, v.cols)) : 1);
            return one(Value.scalar(len));
        });
        reg("numel", (it, a, no, line) -> {
            need(a.size() == 1, "numel: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isChar() ? v.text.length() : v.numel()));
        });
        reg("ndims", (it, a, no, line) -> {
            need(a.size() == 1, "ndims: 1 Argument erwartet", line);
            return one(Value.scalar(2));
        });
        reg("rows", (it, a, no, line) -> {
            need(a.size() == 1, "rows: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isChar() ? (v.text.isEmpty() ? 0 : 1) : v.rows));
        });
        reg("columns", (it, a, no, line) -> {
            need(a.size() == 1, "columns: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isChar() ? v.text.length() : v.cols));
        });
        reg("isempty", (it, a, no, line) -> {
            need(a.size() == 1, "isempty: 1 Argument erwartet", line);
            Value v = a.get(0);
            int n = v.isChar() ? v.text.length() : v.numel();
            return one(Value.scalar(n == 0 ? 1 : 0));
        });
        reg("isscalar", (it, a, no, line) -> {
            need(a.size() == 1, "isscalar: 1 Argument erwartet", line);
            return one(Value.scalar(a.get(0).isScalar() ? 1 : 0));
        });
        reg("isvector", (it, a, no, line) -> {
            need(a.size() == 1, "isvector: 1 Argument erwartet", line);
            return one(Value.scalar(a.get(0).isVector() || (a.get(0).isScalar()) ? 1 : 0));
        });
        reg("ismatrix", (it, a, no, line) -> {
            need(a.size() == 1, "ismatrix: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar((v.isNum() || v.isChar()) ? 1 : 0));
        });
        reg("isrow", (it, a, no, line) -> {
            need(a.size() == 1, "isrow: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isNum() && v.rows == 1 ? 1 : 0));
        });
        reg("iscolumn", (it, a, no, line) -> {
            need(a.size() == 1, "iscolumn: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isNum() && v.cols == 1 && v.rows > 1 ? 1 : 0));
        });
        reg("ischar", (it, a, no, line) -> {
            need(a.size() == 1, "ischar: 1 Argument erwartet", line);
            return one(Value.scalar(a.get(0).isChar() ? 1 : 0));
        });
        reg("isnumeric", (it, a, no, line) -> {
            need(a.size() == 1, "isnumeric: 1 Argument erwartet", line);
            return one(Value.scalar(a.get(0).isNum() ? 1 : 0));
        });
        reg("isreal", (it, a, no, line) -> {
            need(a.size() == 1, "isreal: 1 Argument erwartet", line);
            Value v = a.get(0);
            return one(Value.scalar(v.isNum() && v.isRealExact() ? 1 : 0));
        });
        reg("isequal", (it, a, no, line) -> {
            need(a.size() >= 2, "isequal: mindestens 2 Argumente erwartet", line);
            boolean eq = true;
            for (int i = 1; i < a.size() && eq; i++) eq = valuesIdentical(a.get(0), a.get(i));
            return one(Value.scalar(eq ? 1 : 0));
        });
        reg("norm", (it, a, no, line) -> one(normFn(a, line)));
        reg("dot", (it, a, no, line) -> one(dotFn(a, line)));
        reg("cross", (it, a, no, line) -> one(crossFn(a, line)));
        reg("trace", (it, a, no, line) -> {
            need(a.size() == 1, "trace: 1 Argument erwartet", line);
            Value A = numval(a.get(0), line, "trace");
            need(A.rows == A.cols, "trace: quadratische Matrix erwartet", line);
            double sr = 0, si = 0;
            for (int i = 0; i < A.rows; i++) { sr += A.reAt(i, i); si += A.imAt(i, i); }
            return one(Value.complex(sr, si));
        });
        reg("det", (it, a, no, line) -> {
            need(a.size() == 1, "det: 1 Argument erwartet", line);
            double[] d = Ops.det(numval(a.get(0), line, "det"), line);
            return one(Value.complex(d[0], d[1]));
        });
        reg("inv", (it, a, no, line) -> {
            need(a.size() == 1, "inv: 1 Argument erwartet", line);
            return one(Ops.inverse(numval(a.get(0), line, "inv"), line));
        });
        reg("rank", (it, a, no, line) -> {
            need(a.size() == 1, "rank: 1 Argument erwartet", line);
            return one(Value.scalar(Ops.rank(numval(a.get(0), line, "rank"), line)));
        });
        reg("eig", (it, a, no, line) -> eigFn(a, no, line));
        reg("polyval", (it, a, no, line) -> one(polyvalFn(a, line)));
        reg("roots", (it, a, no, line) -> one(rootsFn(a, line)));
        reg("conv", (it, a, no, line) -> one(convFn(a, line)));
        reg("fft", (it, a, no, line) -> one(fftFn(a, false, line)));
        reg("ifft", (it, a, no, line) -> one(fftFn(a, true, line)));

        // Ausgabe / Steuerung
        reg("disp", (it, a, no, line) -> {
            need(a.size() == 1, "disp: 1 Argument erwartet", line);
            Value v = a.get(0);
            it.console.print(Format.display(v, it.longFormat) + "\n");
            return none();
        });
        reg("printf", (it, a, no, line) -> {
            need(a.size() >= 1, "printf: Format erwartet", line);
            String fmt = sval(a.get(0), line, "printf");
            it.console.print(formatString(fmt, a.subList(1, a.size()), line));
            return none();
        });
        reg("fprintf", (it, a, no, line) -> {
            need(a.size() >= 1, "fprintf: Format erwartet", line);
            int start = 0;
            if (a.get(0).isNum() && a.size() >= 2) start = 1; // fid ignorieren (Konsole)
            String fmt = sval(a.get(start), line, "fprintf");
            it.console.print(formatString(fmt, a.subList(start + 1, a.size()), line));
            return none();
        });
        reg("sprintf", (it, a, no, line) -> {
            need(a.size() >= 1, "sprintf: Format erwartet", line);
            String fmt = sval(a.get(0), line, "sprintf");
            return one(Value.str(formatString(fmt, a.subList(1, a.size()), line)));
        });
        reg("error", (it, a, no, line) -> {
            need(a.size() >= 1, "error: Meldung erwartet", line);
            String msg;
            if (a.get(0).isChar()) msg = formatString(a.get(0).text, a.subList(1, a.size()), line);
            else msg = Format.display(a.get(0), it.longFormat);
            throw new OctaveError(msg, line);
        });
        reg("warning", (it, a, no, line) -> {
            need(a.size() >= 1, "warning: Meldung erwartet", line);
            String msg = a.get(0).isChar() ? formatString(a.get(0).text, a.subList(1, a.size()), line)
                    : Format.display(a.get(0), it.longFormat);
            it.console.print("warning: " + msg + "\n");
            return none();
        });
        reg("format", (it, a, no, line) -> {
            if (a.isEmpty()) { it.longFormat = false; return none(); }
            String s = sval(a.get(0), line, "format");
            if (s.equals("long") || s.equals("longG") || s.equals("longE")) it.longFormat = true;
            else if (s.equals("short") || s.equals("shortG") || s.equals("shortE")) it.longFormat = false;
            return none();
        });
        reg("clear", (it, a, no, line) -> {
            if (a.isEmpty()) { it.vars.clear(); return none(); }
            for (Value v : a) {
                if (v.isChar()) {
                    String s = v.text;
                    if (s.equals("all") || s.equals("variables") || s.equals("all variables")) it.vars.clear();
                    else if (s.equals("functions")) it.functions.clear();
                    else it.vars.remove(s);
                }
            }
            return none();
        });
        reg("clc", (it, a, no, line) -> { it.console.clear(); return none(); });
        reg("who", (it, a, no, line) -> {
            StringBuilder sb = new StringBuilder();
            for (String k : it.vars.keySet()) {
                if (sb.length() > 0) sb.append("  ");
                sb.append(k);
            }
            if (sb.length() > 0) it.console.print(sb + "\n");
            return none();
        });
        reg("whos", (it, a, no, line) -> {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Value> e : it.vars.entrySet()) {
                Value v = e.getValue();
                String dims = v.isChar() ? "1x" + v.text.length() : v.rows + "x" + v.cols;
                sb.append(String.format(Locale.US, "%-12s %-10s %s%n", e.getKey(), dims, v.isChar() ? "char" : "double"));
            }
            it.console.print(sb.toString());
            return none();
        });
        reg("exist", (it, a, no, line) -> {
            need(a.size() >= 1, "exist: Name erwartet", line);
            String name = sval(a.get(0), line, "exist");
            double r = 0;
            if (it.vars.containsKey(name)) r = 1;
            else if (it.functions.containsKey(name)) r = 2;
            else if (map.containsKey(name)) r = 5;
            else if (constant(name) != null) r = 5;
            return one(Value.scalar(r));
        });
        reg("tic", (it, a, no, line) -> { it.ticNanos = System.nanoTime(); return none(); });
        reg("toc", (it, a, no, line) -> {
            double sec = it.ticNanos == 0 ? 0 : (System.nanoTime() - it.ticNanos) / 1e9;
            it.console.print(String.format(Locale.US, "Elapsed time: %.4f s%n", sec));
            return one(Value.scalar(sec));
        });
        reg("pause", (it, a, no, line) -> none());

        // Plot-Steuerung
        reg("plot", (it, a, no, line) -> { doPlot(it, a, 0, line); return none(); });
        reg("semilogx", (it, a, no, line) -> { doPlot(it, a, 1, line); return none(); });
        reg("semilogy", (it, a, no, line) -> { doPlot(it, a, 2, line); return none(); });
        reg("loglog", (it, a, no, line) -> { doPlot(it, a, 3, line); return none(); });
        reg("figure", (it, a, no, line) -> { it.plot.clearAll(); return none(); });
        reg("close", (it, a, no, line) -> { it.plot.clearAll(); return none(); });
        reg("hold", (it, a, no, line) -> {
            if (!a.isEmpty() && a.get(0).isChar()) it.plot.hold = a.get(0).text.equals("on");
            return none();
        });
        reg("grid", (it, a, no, line) -> {
            if (!a.isEmpty() && a.get(0).isChar()) it.plot.grid = a.get(0).text.equals("on");
            return none();
        });
        reg("xlabel", (it, a, no, line) -> {
            need(a.size() >= 1, "xlabel: Text erwartet", line);
            it.plot.xlabel = labelText(a.get(0), line);
            return none();
        });
        reg("ylabel", (it, a, no, line) -> {
            need(a.size() >= 1, "ylabel: Text erwartet", line);
            it.plot.ylabel = labelText(a.get(0), line);
            return none();
        });
        reg("title", (it, a, no, line) -> {
            need(a.size() >= 1, "title: Text erwartet", line);
            it.plot.title = labelText(a.get(0), line);
            return none();
        });
        reg("legend", (it, a, no, line) -> {
            it.plot.legend.clear();
            for (Value v : a) if (v.isChar()) it.plot.legend.add(v.text);
            return none();
        });
        reg("axis", (it, a, no, line) -> none());
        reg("more", (it, a, no, line) -> none());
        reg("echo", (it, a, no, line) -> none());

        // Zahlen <-> Zeichenketten
        reg("num2str", (it, a, no, line) -> one(num2strFn(it, a, line)));
        reg("int2str", (it, a, no, line) -> one(int2strFn(a, line)));
        reg("mat2str", (it, a, no, line) -> {
            need(a.size() >= 1, "mat2str: Argument erwartet", line);
            Value v = numval(a.get(0), line, "mat2str");
            return one(Value.str(Format.mat2str(v, it.longFormat)));
        });
        reg("str2num", (it, a, no, line) -> {
            need(a.size() == 1, "str2num: 1 Argument erwartet", line);
            String s = sval(a.get(0), line, "str2num");
            try {
                List<Ast.Stmt> st = Parser.parse(s.trim());
                need(st.size() == 1 && st.get(0) instanceof Ast.ExprStmt, "str2num: Ausdruck erwartet", line);
                return one(it.eval(((Ast.ExprStmt) st.get(0)).expr));
            } catch (OctaveError e) {
                return one(Value.reals(0, 0, new double[0]));
            }
        });
        reg("str2double", (it, a, no, line) -> {
            need(a.size() == 1, "str2double: 1 Argument erwartet", line);
            String s = sval(a.get(0), line, "str2double").trim();
            try {
                if (s.equalsIgnoreCase("inf")) return one(Value.scalar(Double.POSITIVE_INFINITY));
                if (s.equalsIgnoreCase("-inf")) return one(Value.scalar(Double.NEGATIVE_INFINITY));
                if (s.equalsIgnoreCase("nan")) return one(Value.scalar(Double.NaN));
                return one(Value.scalar(Double.parseDouble(s)));
            } catch (NumberFormatException e) {
                return one(Value.scalar(Double.NaN));
            }
        });
        reg("strcmp", (it, a, no, line) -> {
            need(a.size() == 2, "strcmp: 2 Argumente erwartet", line);
            return one(Value.scalar(a.get(0).isChar() && a.get(1).isChar() && a.get(0).text.equals(a.get(1).text) ? 1 : 0));
        });
        reg("strcmpi", (it, a, no, line) -> {
            need(a.size() == 2, "strcmpi: 2 Argumente erwartet", line);
            return one(Value.scalar(a.get(0).isChar() && a.get(1).isChar()
                    && a.get(0).text.equalsIgnoreCase(a.get(1).text) ? 1 : 0));
        });
        reg("strncmp", (it, a, no, line) -> {
            need(a.size() == 3, "strncmp: 3 Argumente erwartet", line);
            if (!a.get(0).isChar() || !a.get(1).isChar()) return one(Value.scalar(0));
            String x = a.get(0).text, y = a.get(1).text;
            int n = iscal(a.get(2), line, "strncmp");
            return one(Value.scalar(x.length() >= n && y.length() >= n && x.regionMatches(0, y, 0, n) ? 1 : 0));
        });
        reg("strcat", (it, a, no, line) -> {
            StringBuilder sb = new StringBuilder();
            for (Value v : a) if (v.isChar()) sb.append(v.text);
            return one(Value.str(sb.toString()));
        });
        reg("strrep", (it, a, no, line) -> {
            need(a.size() == 3, "strrep: 3 Argumente erwartet", line);
            String s = sval(a.get(0), line, "strrep"), o = sval(a.get(1), line, "strrep"), n = sval(a.get(2), line, "strrep");
            return one(Value.str(s.replace(o, n)));
        });
        reg("strfind", (it, a, no, line) -> {
            need(a.size() == 2, "strfind: 2 Argumente erwartet", line);
            String s = sval(a.get(0), line, "strfind"), pat = sval(a.get(1), line, "strfind");
            List<Integer> pos = new ArrayList<>();
            if (!pat.isEmpty()) {
                for (int i = 0; i + pat.length() <= s.length(); i++) {
                    if (s.startsWith(pat, i)) pos.add(i + 1);
                }
            }
            double[] d = new double[pos.size()];
            for (int i = 0; i < d.length; i++) d[i] = pos.get(i);
            return one(Value.reals(1, d.length, d));
        });
        reg("upper", (it, a, no, line) -> {
            need(a.size() == 1, "upper: 1 Argument erwartet", line);
            return one(Value.str(sval(a.get(0), line, "upper").toUpperCase(Locale.ROOT)));
        });
        reg("lower", (it, a, no, line) -> {
            need(a.size() == 1, "lower: 1 Argument erwartet", line);
            return one(Value.str(sval(a.get(0), line, "lower").toLowerCase(Locale.ROOT)));
        });
        reg("strtrim", (it, a, no, line) -> {
            need(a.size() == 1, "strtrim: 1 Argument erwartet", line);
            return one(Value.str(sval(a.get(0), line, "strtrim").trim()));
        });
        reg("blanks", (it, a, no, line) -> {
            need(a.size() == 1, "blanks: 1 Argument erwartet", line);
            int n = Math.max(0, iscal(a.get(0), line, "blanks"));
            char[] cs = new char[n];
            Arrays.fill(cs, ' ');
            return one(Value.str(new String(cs)));
        });
        reg("char", (it, a, no, line) -> {
            need(a.size() == 1, "char: 1 Argument erwartet", line);
            Value v = a.get(0);
            if (v.isChar()) return one(v);
            v = numval(v, line, "char");
            if (v.rows == 1 || v.cols == 1) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < v.numel(); i++) sb.append((char) Math.round(v.re[i]));
                return one(Value.str(sb.toString()));
            }
            StringBuilder sb = new StringBuilder();
            for (int r = 0; r < v.rows; r++) {
                if (r > 0) sb.append('\n');
                for (int c = 0; c < v.cols; c++) sb.append((char) Math.round(v.reAt(r, c)));
            }
            return one(Value.str(sb.toString()));
        });
        reg("double", (it, a, no, line) -> {
            need(a.size() == 1, "double: 1 Argument erwartet", line);
            Value v = a.get(0);
            if (v.isChar()) {
                double[] d = new double[v.text.length()];
                for (int i = 0; i < d.length; i++) d[i] = v.text.charAt(i);
                return one(d.length == 0 ? Value.reals(0, 0, new double[0]) : Value.reals(1, d.length, d));
            }
            need(v.isNum(), "double: numerischer Wert oder Zeichenkette erwartet", line);
            return one(v);
        });
        reg("int2str", (it, a, no, line) -> one(int2strFn(a, line)));
    }

    private static boolean valuesIdentical(Value a, Value b) {
        if (a.isChar() && b.isChar()) return a.text.equals(b.text);
        if (a.isNum() && b.isNum()) {
            if (a.rows != b.rows || a.cols != b.cols) return false;
            for (int i = 0; i < a.re.length; i++) if (a.re[i] != b.re[i] || a.im[i] != b.im[i]) return false;
            return true;
        }
        return false;
    }

    private static double erfApprox(double x) {
        // Abramowitz & Stegun 7.1.26
        double sign = x < 0 ? -1 : 1;
        x = Math.abs(x);
        double t = 1 / (1 + 0.3275911 * x);
        double y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x);
        return sign * y;
    }

    private static String labelText(Value v, int line) {
        if (v.isChar()) return v.text;
        return Format.display(v, false);
    }

    // ---------- Reduktionen ----------

    private static final int R_SUM = 0, R_PROD = 1, R_MEAN = 2, R_MEDIAN = 3, R_ANY = 4, R_ALL = 5, R_STD = 6, R_VAR = 7;

    private Value[] reduce(List<Value> a, int nargout, int mode, int line, String fn) {
        need(a.size() >= 1 && a.size() <= 2, fn + ": 1 oder 2 Argumente erwartet", line);
        Value X = numval(a.get(0), line, fn);
        boolean all = false;
        int dim = -1;
        if (a.size() == 2) {
            Value d = a.get(1);
            if (d.isChar()) {
                need(d.text.equals("all"), fn + ": 'all' oder Dimension erwartet", line);
                all = true;
            } else {
                need(d.isEmptyMatrix() || d.isScalar(), fn + ": Dimensionsangabe erwartet", line);
                if (!d.isEmptyMatrix()) dim = iscal(d, line, fn);
            }
        }
        if (X.isChar()) X = numval(X, line, fn);
        if (all) {
            double[] s = {X.rows, X.cols};
            X = Value.num(1, X.numel(), X.re.clone(), X.im.clone());
            dim = 2;
        }
        if (dim == -1) dim = (X.rows == 1 && X.cols > 1) ? 2 : 1;
        need(dim == 1 || dim == 2, fn + ": Dimension muss 1 oder 2 sein", line);
        int nLanes = dim == 1 ? X.cols : X.rows;
        int laneLen = dim == 1 ? X.rows : X.cols;
        double[] re = new double[nLanes], im = new double[nLanes];
        for (int lane = 0; lane < nLanes; lane++) {
            double ar = 0, ai = 0;
            if (mode == R_PROD) { ar = 1; ai = 0; }
            if (mode == R_ANY || mode == R_ALL) ar = mode == R_ALL ? 1 : 0;
            double[] laneRe = new double[laneLen], laneIm = new double[laneLen];
            for (int k = 0; k < laneLen; k++) {
                double vr, vi;
                if (dim == 1) { vr = X.reAt(k, lane); vi = X.imAt(k, lane); }
                else { vr = X.reAt(lane, k); vi = X.imAt(lane, k); }
                laneRe[k] = vr; laneIm[k] = vi;
                switch (mode) {
                    case R_SUM: case R_MEAN: ar += vr; ai += vi; break;
                    case R_PROD: { double[] p = Ops.cmul(ar, ai, vr, vi); ar = p[0]; ai = p[1]; break; }
                    case R_ANY: if (vr != 0 || vi != 0) ar = 1; break;
                    case R_ALL: if (vr == 0 && vi == 0) ar = 0; break;
                    default: break;
                }
            }
            switch (mode) {
                case R_SUM: re[lane] = ar; im[lane] = ai; break;
                case R_PROD: re[lane] = ar; im[lane] = ai; break;
                case R_MEAN: re[lane] = laneLen == 0 ? Double.NaN : ar / laneLen; im[lane] = laneLen == 0 ? 0 : ai / laneLen; break;
                case R_ANY: re[lane] = ar; im[lane] = 0; break;
                case R_ALL: re[lane] = ar; im[lane] = 0; break;
                case R_MEDIAN: {
                    for (int k = 0; k < laneLen; k++) need(laneIm[k] == 0, fn + ": komplexe Werte nicht unterstuetzt", line);
                    double[] tmp = Arrays.copyOf(laneRe, laneLen);
                    Arrays.sort(tmp);
                    double med;
                    if (laneLen == 0) med = Double.NaN;
                    else if (laneLen % 2 == 1) med = tmp[laneLen / 2];
                    else med = (tmp[laneLen / 2 - 1] + tmp[laneLen / 2]) / 2;
                    re[lane] = med; im[lane] = 0;
                    break;
                }
                case R_VAR: case R_STD: {
                    double meanR = laneLen == 0 ? 0 : sumRe(laneRe) / laneLen;
                    double meanI = laneLen == 0 ? 0 : sumRe(laneIm) / laneLen;
                    double ss = 0;
                    for (int k = 0; k < laneLen; k++) {
                        double dr = laneRe[k] - meanR, di = laneIm[k] - meanI;
                        ss += dr * dr + di * di;
                    }
                    double v = laneLen < 2 ? 0 : ss / (laneLen - 1);
                    re[lane] = mode == R_VAR ? v : Math.sqrt(v);
                    im[lane] = 0;
                    break;
                }
                default: break;
            }
        }
        Value res;
        if (dim == 1) res = Value.num(1, nLanes, re, im);
        else res = Value.num(nLanes, 1, re, im);
        return one(res);
    }

    private static double sumRe(double[] a) {
        double s = 0;
        for (double v : a) s += v;
        return s;
    }

    private Value[] minmax(List<Value> a, int nargout, boolean isMax, int line) {
        String fn = isMax ? "max" : "min";
        need(a.size() >= 1 && a.size() <= 3, fn + ": 1 bis 3 Argumente erwartet", line);
        // Elementweise Form: max(A, B)
        boolean elementwise = false;
        if (a.size() == 2 && !(a.get(1).isEmptyMatrix()) && !(a.get(1).isChar())) {
            if (!(a.get(0).isChar())) elementwise = true;
        }
        if (a.size() == 2 && a.get(1).isChar()) {
            // max(A, [], dim) untypisch; elementweise mit String nicht sinnvoll
            elementwise = false;
        }
        if (elementwise) {
            return one(Ops.mapBinary(a.get(0), a.get(1), (ar, ai, br, bi) -> {
                boolean takeA = isMax ? (ar >= br) : (ar <= br);
                return takeA ? new double[]{ar, ai} : new double[]{br, bi};
            }, line));
        }
        int dim = -1;
        if (a.size() == 3) {
            need(a.get(1).isEmptyMatrix(), fn + ": zweites Argument muss [] sein", line);
            dim = iscal(a.get(2), line, fn);
        } else if (a.size() == 2) {
            dim = iscal(a.get(1), line, fn);
        }
        Value X = numval(a.get(0), line, fn);
        if (dim == -1) dim = (X.rows == 1 && X.cols > 1) ? 2 : 1;
        need(dim == 1 || dim == 2, fn + ": Dimension muss 1 oder 2 sein", line);
        int nLanes = dim == 1 ? X.cols : X.rows;
        int laneLen = dim == 1 ? X.rows : X.cols;
        double[] re = new double[nLanes], im = new double[nLanes], idx = new double[nLanes];
        boolean anyImag = !X.isRealExact();
        for (int lane = 0; lane < nLanes; lane++) {
            double bestR = 0, bestI = 0;
            double bestKey = isMax ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
            int bestK = 0;
            for (int k = 0; k < laneLen; k++) {
                double vr, vi;
                if (dim == 1) { vr = X.reAt(k, lane); vi = X.imAt(k, lane); }
                else { vr = X.reAt(lane, k); vi = X.imAt(lane, k); }
                double key = (vi != 0) ? Math.hypot(vr, vi) : vr;
                boolean better = k == 0 || (isMax ? key > bestKey : key < bestKey);
                if (better) {
                    bestKey = key; bestR = vr; bestI = vi; bestK = k;
                }
            }
            re[lane] = bestR; im[lane] = bestI; idx[lane] = bestK + 1;
        }
        Value vals = dim == 1 ? Value.num(1, nLanes, re, im) : Value.num(nLanes, 1, re, im);
        if (nargout >= 2) {
            Value ids = dim == 1 ? Value.reals(1, nLanes, idx) : Value.reals(nLanes, 1, idx);
            return new Value[]{vals, ids};
        }
        return one(vals);
    }

    private Value cumulative(List<Value> a, int line, boolean isSum) {
        need(a.size() >= 1, "cumsum/cumprod: Argument erwartet", line);
        Value X = numval(a.get(0), line, isSum ? "cumsum" : "cumprod");
        int dim = -1;
        if (a.size() >= 2) dim = iscal(a.get(1), line, "cumsum");
        boolean vector = X.isVector() || X.numel() <= 1;
        if (vector) {
            int n = X.numel();
            double[] re = new double[n], im = new double[n];
            double ar = isSum ? 0 : 1, ai = 0;
            for (int i = 0; i < n; i++) {
                if (isSum) { ar += X.re[i]; ai += X.im[i]; }
                else { double[] p = Ops.cmul(ar, ai, X.re[i], X.im[i]); ar = p[0]; ai = p[1]; }
                re[i] = ar; im[i] = ai;
            }
            return Value.num(X.rows, X.cols, re, im);
        }
        if (dim == -1) dim = 1;
        int rows = X.rows, cols = X.cols;
        double[] re = new double[rows * cols], im = new double[rows * cols];
        if (dim == 1) {
            for (int c = 0; c < cols; c++) {
                double ar = isSum ? 0 : 1, ai = 0;
                for (int r = 0; r < rows; r++) {
                    double vr = X.reAt(r, c), vi = X.imAt(r, c);
                    if (isSum) { ar += vr; ai += vi; }
                    else { double[] p = Ops.cmul(ar, ai, vr, vi); ar = p[0]; ai = p[1]; }
                    re[r + c * rows] = ar; im[r + c * rows] = ai;
                }
            }
        } else {
            for (int r = 0; r < rows; r++) {
                double ar = isSum ? 0 : 1, ai = 0;
                for (int c = 0; c < cols; c++) {
                    double vr = X.reAt(r, c), vi = X.imAt(r, c);
                    if (isSum) { ar += vr; ai += vi; }
                    else { double[] p = Ops.cmul(ar, ai, vr, vi); ar = p[0]; ai = p[1]; }
                    re[r + c * rows] = ar; im[r + c * rows] = ai;
                }
            }
        }
        return Value.num(rows, cols, re, im);
    }

    private Value diffFn(List<Value> a, int line) {
        need(a.size() >= 1, "diff: Argument erwartet", line);
        Value X = numval(a.get(0), line, "diff");
        if (X.isVector() || X.numel() <= 1) {
            int n = X.numel();
            if (n <= 1) return Value.reals(X.rows == 1 ? 1 : 0, 0, new double[0]);
            double[] re = new double[n - 1], im = new double[n - 1];
            for (int i = 0; i < n - 1; i++) {
                re[i] = X.re[i + 1] - X.re[i];
                im[i] = X.im[i + 1] - X.im[i];
            }
            return X.rows == 1 ? Value.num(1, n - 1, re, im) : Value.num(n - 1, 1, re, im);
        }
        int rows = X.rows, cols = X.cols;
        double[] re = new double[(rows - 1) * cols], im = new double[(rows - 1) * cols];
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows - 1; r++) {
                re[r + c * (rows - 1)] = X.reAt(r + 1, c) - X.reAt(r, c);
                im[r + c * (rows - 1)] = X.imAt(r + 1, c) - X.imAt(r, c);
            }
        }
        return Value.num(rows - 1, cols, re, im);
    }

    private Value[] sortFn(List<Value> a, int nargout, int line) {
        need(a.size() >= 1 && a.size() <= 2, "sort: 1 oder 2 Argumente erwartet", line);
        Value X = numval(a.get(0), line, "sort");
        boolean descend = false;
        int dim = -1;
        for (int i = 1; i < a.size(); i++) {
            Value v = a.get(i);
            if (v.isChar()) {
                descend = v.text.equals("descend");
            } else if (!v.isEmptyMatrix()) {
                dim = iscal(v, line, "sort");
            }
        }
        if (dim == -1) dim = (X.rows == 1 && X.cols > 1) ? 2 : 1;
        int nLanes = dim == 1 ? X.cols : X.rows;
        int laneLen = dim == 1 ? X.rows : X.cols;
        double[] re = new double[X.rows * X.cols], im = new double[X.rows * X.cols], idx = new double[X.rows * X.cols];
        for (int lane = 0; lane < nLanes; lane++) {
            Integer[] order = new Integer[laneLen];
            final double[] keys = new double[laneLen];
            for (int k = 0; k < laneLen; k++) {
                order[k] = k;
                double vr, vi;
                if (dim == 1) { vr = X.reAt(k, lane); vi = X.imAt(k, lane); }
                else { vr = X.reAt(lane, k); vi = X.imAt(lane, k); }
                keys[k] = vi != 0 ? Math.hypot(vr, vi) : vr;
            }
            final boolean desc = descend;
            Arrays.sort(order, (p, q) -> {
                double kp = keys[p], kq = keys[q];
                if (Double.isNaN(kp) && Double.isNaN(kq)) return 0;
                if (Double.isNaN(kp)) return desc ? -1 : 1;
                if (Double.isNaN(kq)) return desc ? 1 : -1;
                int cmp = Double.compare(kp, kq);
                if (desc) cmp = -cmp;
                if (cmp != 0) return cmp;
                return Integer.compare(p, q);
            });
            for (int k = 0; k < laneLen; k++) {
                int src = order[k];
                double vr, vi;
                if (dim == 1) { vr = X.reAt(src, lane); vi = X.imAt(src, lane); }
                else { vr = X.reAt(lane, src); vi = X.imAt(lane, src); }
                int dst = dim == 1 ? k + lane * X.rows : lane + k * X.rows;
                re[dst] = vr; im[dst] = vi; idx[dst] = src + 1;
            }
        }
        Value sorted = Value.num(X.rows, X.cols, re, im);
        if (nargout >= 2) return new Value[]{sorted, Value.num(X.rows, X.cols, idx, null)};
        return one(sorted);
    }

    private Value[] findFn(List<Value> a, int nargout, int line) {
        need(a.size() >= 1 && a.size() <= 2, "find: 1 oder 2 Argumente erwartet", line);
        int maxCount = Integer.MAX_VALUE;
        if (a.size() == 2) maxCount = iscal(a.get(1), line, "find");
        Value X = numval(a.get(0), line, "find");
        int n = X.numel();
        int count = 0;
        for (int i = 0; i < n && count < maxCount; i++) if (X.re[i] != 0 || X.im[i] != 0) count++;
        if (nargout >= 2) {
            double[] rr = new double[count], cc = new double[count], vv = new double[count], vi = new double[count];
            int k = 0;
            for (int c = 0; c < X.cols && k < count; c++) {
                for (int r = 0; r < X.rows && k < count; r++) {
                    int p = r + c * X.rows;
                    if (X.re[p] != 0 || X.im[p] != 0) {
                        rr[k] = r + 1; cc[k] = c + 1; vv[k] = X.re[p]; vi[k] = X.im[p]; k++;
                    }
                }
            }
            Value rowsV = Value.reals(count, 1, rr);
            Value colsV = Value.reals(count, 1, cc);
            if (nargout >= 3) return new Value[]{rowsV, colsV, Value.num(count, 1, vv, vi)};
            return new Value[]{rowsV, colsV};
        }
        double[] d = new double[count];
        int k = 0;
        for (int i = 0; i < n && k < count; i++) if (X.re[i] != 0 || X.im[i] != 0) d[k++] = i + 1;
        if (X.isVector()) {
            return one(X.rows == 1 ? Value.reals(1, count, d) : Value.reals(count, 1, d));
        }
        return one(Value.reals(count, 1, d));
    }

    // ---------- Matrixerzeugung ----------

    private static int[] parseDims(List<Value> a, int start, int line, String fn) {
        int count = a.size() - start;
        need(count >= 1, fn + ": Dimension erwartet", line);
        if (count == 1) {
            Value v = a.get(start);
            if (v.isScalar()) {
                int n = iscal(v, line, fn);
                need(n >= 0, fn + ": Dimension darf nicht negativ sein", line);
                return new int[]{n, n};
            }
            need(v.isNum() && v.numel() == 2, fn + ": Dimensionsvektor [r c] erwartet", line);
            int r = (int) v.re[0], c = (int) v.re[1];
            need(r >= 0 && c >= 0, fn + ": Dimensionen duerfen nicht negativ sein", line);
            return new int[]{r, c};
        }
        int r = iscal(a.get(start), line, fn);
        int c = iscal(a.get(start + 1), line, fn);
        need(r >= 0 && c >= 0, fn + ": Dimensionen duerfen nicht negativ sein", line);
        return new int[]{r, c};
    }

    private Value fillMatrix(List<Value> a, double val, int line, String fn) {
        int[] d = parseDims(a, 0, line, fn);
        double[] re = new double[d[0] * d[1]];
        if (val != 0) Arrays.fill(re, val);
        return Value.reals(d[0], d[1], re);
    }

    private Value eyeFn(List<Value> a, int line) {
        need(a.size() >= 1, "eye: Dimension erwartet", line);
        int r, c;
        if (a.size() == 1) {
            Value v = a.get(0);
            if (v.isScalar()) { r = c = iscal(v, line, "eye"); }
            else { r = (int) v.re[0]; c = (int) v.re[1]; }
        } else {
            r = iscal(a.get(0), line, "eye");
            c = iscal(a.get(1), line, "eye");
        }
        need(r >= 0 && c >= 0, "eye: Dimensionen duerfen nicht negativ sein", line);
        double[] d = new double[r * c];
        for (int i = 0; i < Math.min(r, c); i++) d[i + i * r] = 1;
        return Value.reals(r, c, d);
    }

    private Value randFn(Interpreter it, List<Value> a, boolean normal, int line) {
        String fn = normal ? "randn" : "rand";
        if (a.isEmpty()) return Value.scalar(normal ? it.random.nextGaussian() : it.random.nextDouble());
        // rand('seed', 42) o. ae. ignorieren
        if (a.get(0).isChar()) return Value.scalar(it.random.nextDouble());
        int[] d = parseDims(a, 0, line, fn);
        double[] re = new double[d[0] * d[1]];
        for (int i = 0; i < re.length; i++) re[i] = normal ? it.random.nextGaussian() : it.random.nextDouble();
        return Value.reals(d[0], d[1], re);
    }

    private Value linspaceFn(List<Value> a, boolean log, int line) {
        String fn = log ? "logspace" : "linspace";
        need(a.size() >= 2, fn + ": mindestens 2 Argumente erwartet", line);
        double lo = dscal(a.get(0), line, fn);
        double hi = dscal(a.get(1), line, fn);
        int n = a.size() >= 3 ? iscal(a.get(2), line, fn) : 100;
        need(n >= 1, fn + ": Anzahl muss positiv sein", line);
        double[] d = new double[n];
        if (n == 1) d[0] = log ? Math.pow(10, hi) : hi;
        else {
            for (int i = 0; i < n; i++) {
                double t = lo + (hi - lo) * i / (n - 1);
                d[i] = log ? Math.pow(10, t) : t;
            }
        }
        return Value.reals(1, n, d);
    }

    private Value diagFn(List<Value> a, int line) {
        need(a.size() >= 1, "diag: Argument erwartet", line);
        Value A = numval(a.get(0), line, "diag");
        int k = a.size() >= 2 ? iscal(a.get(1), line, "diag") : 0;
        if (A.isVector()) {
            int n = A.numel();
            int size = n + Math.abs(k);
            double[] re = new double[size * size], im = new double[size * size];
            for (int i = 0; i < n; i++) {
                int r = k >= 0 ? i : i - k;
                int c = k >= 0 ? i + k : i;
                re[r + c * size] = A.re[i];
                im[r + c * size] = A.im[i];
            }
            return Value.num(size, size, re, im);
        }
        int rows = A.rows, cols = A.cols;
        int r0 = k >= 0 ? 0 : -k;
        int c0 = k >= 0 ? k : 0;
        int len = Math.min(rows - r0, cols - c0);
        if (len <= 0) return Value.reals(0, 1, new double[0]);
        double[] re = new double[len], im = new double[len];
        for (int i = 0; i < len; i++) {
            re[i] = A.reAt(r0 + i, c0 + i);
            im[i] = A.imAt(r0 + i, c0 + i);
        }
        return Value.num(len, 1, re, im);
    }

    private Value reshapeFn(List<Value> a, int line) {
        need(a.size() >= 2, "reshape: Argumente erwartet", line);
        Value A = numval(a.get(0), line, "reshape");
        int n = A.numel();
        int r = -1, c = -1;
        if (a.size() == 3) {
            Value d1 = a.get(1), d2 = a.get(2);
            boolean e1 = d1.isNum() && d1.isEmptyMatrix();
            boolean e2 = d2.isNum() && d2.isEmptyMatrix();
            if (e1 && e2) throw new OctaveError("reshape: nur eine Dimension darf leer sein", line);
            if (e1) {
                c = iscal(d2, line, "reshape");
                need(c > 0, "reshape: Dimension muss positiv sein", line);
                r = n / c;
            } else if (e2) {
                r = iscal(d1, line, "reshape");
                need(r > 0, "reshape: Dimension muss positiv sein", line);
                c = n / r;
            } else {
                r = iscal(d1, line, "reshape");
                c = iscal(d2, line, "reshape");
            }
        } else if (a.size() == 2) {
            Value d = a.get(1);
            if (d.isNum() && d.isVector() && d.numel() == 2) {
                r = (int) Math.round(d.re[0]);
                c = (int) Math.round(d.re[1]);
                if (r == 0) r = n / Math.max(1, c);
                if (c == 0) c = n / Math.max(1, r);
            } else if (d.isScalar()) {
                r = iscal(d, line, "reshape");
                c = n / Math.max(1, r);
            } else if (d.isNum() && d.isEmptyMatrix()) {
                r = n;
                c = 1;
            } else {
                throw new OctaveError("reshape: Dimensionen erwartet", line);
            }
        } else {
            throw new OctaveError("reshape: 2 oder 3 Argumente erwartet", line);
        }
        need(r >= 0 && c >= 0 && r * c == n,
                "reshape: Anzahl der Elemente aendert sich nicht (" + n + " != " + r + "*" + c + ")", line);
        return Value.num(r, c, A.re.clone(), A.im.clone());
    }

    private Value repmatFn(List<Value> a, int line) {
        need(a.size() >= 2, "repmat: Argumente erwartet", line);
        Value A = numval(a.get(0), line, "repmat");
        int rr, cc;
        if (a.size() == 2) {
            Value v = a.get(1);
            if (v.isScalar()) { rr = cc = iscal(v, line, "repmat"); }
            else { rr = (int) v.re[0]; cc = (int) v.re[1]; }
        } else {
            rr = iscal(a.get(1), line, "repmat");
            cc = iscal(a.get(2), line, "repmat");
        }
        int rows = A.rows * rr, cols = A.cols * cc;
        double[] re = new double[rows * cols], im = new double[rows * cols];
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < rows; r++) {
                int srcR = A.rows == 0 ? 0 : r % A.rows;
                int srcC = A.cols == 0 ? 0 : c % A.cols;
                if (A.numel() > 0) {
                    re[r + c * rows] = A.reAt(srcR, srcC);
                    im[r + c * rows] = A.imAt(srcR, srcC);
                }
            }
        }
        return Value.num(rows, cols, re, im);
    }

    private Value catFn(List<Value> a, int line) {
        need(a.size() >= 2, "cat: Dimension und Matrizen erwartet", line);
        int dim = iscal(a.get(0), line, "cat");
        List<Value> parts = new ArrayList<>();
        for (int i = 1; i < a.size(); i++) parts.add(numval(a.get(i), line, "cat"));
        return concatNumeric(parts, dim, line);
    }

    private Value catFnPrepend(int dim, List<Value> a, int line) {
        List<Value> parts = new ArrayList<>();
        for (Value v : a) parts.add(numval(v, line, "cat"));
        return concatNumeric(parts, dim, line);
    }

    private Value concatNumeric(List<Value> parts, int dim, int line) {
        if (parts.isEmpty()) return Value.reals(0, 0, new double[0]);
        if (dim == 2) {
            int rows = -1, cols = 0;
            for (Value v : parts) {
                if (v.numel() == 0) continue;
                if (rows < 0) rows = v.rows;
                need(v.rows == rows, "horizontale Verkettung: Zeilenzahlen passen nicht", line);
                cols += v.cols;
            }
            if (rows < 0) return Value.reals(0, 0, new double[0]);
            double[] re = new double[rows * cols], im = new double[rows * cols];
            int off = 0;
            for (Value v : parts) {
                if (v.numel() == 0) continue;
                for (int c = 0; c < v.cols; c++) {
                    for (int r = 0; r < rows; r++) {
                        re[r + (off + c) * rows] = v.reAt(r, c);
                        im[r + (off + c) * rows] = v.imAt(r, c);
                    }
                }
                off += v.cols;
            }
            return Value.num(rows, cols, re, im);
        }
        // vertikal
        int cols = -1, rows = 0;
        for (Value v : parts) {
            if (v.numel() == 0) continue;
            if (cols < 0) cols = v.cols;
            need(v.cols == cols, "vertikale Verkettung: Spaltenzahlen passen nicht", line);
            rows += v.rows;
        }
        if (cols < 0) return Value.reals(0, 0, new double[0]);
        double[] re = new double[rows * cols], im = new double[rows * cols];
        int off = 0;
        for (Value v : parts) {
            if (v.numel() == 0) continue;
            for (int c = 0; c < cols; c++) {
                for (int r = 0; r < v.rows; r++) {
                    re[(off + r) + c * rows] = v.reAt(r, c);
                    im[(off + r) + c * rows] = v.imAt(r, c);
                }
            }
            off += v.rows;
        }
        return Value.num(rows, cols, re, im);
    }

    private Value[] flipFn(List<Value> a, boolean leftRight, int line) {
        need(a.size() == 1, "fliplr/flipud: 1 Argument erwartet", line);
        Value A = a.get(0);
        if (A.isChar()) {
            if (!leftRight) return one(Value.str(A.text));
            return one(Value.str(new StringBuilder(A.text).reverse().toString()));
        }
        A = numval(A, line, "fliplr");
        double[] re = new double[A.rows * A.cols], im = new double[A.rows * A.cols];
        for (int r = 0; r < A.rows; r++) {
            for (int c = 0; c < A.cols; c++) {
                int sr = leftRight ? r : A.rows - 1 - r;
                int sc = leftRight ? A.cols - 1 - c : c;
                re[r + c * A.rows] = A.reAt(sr, sc);
                im[r + c * A.rows] = A.imAt(sr, sc);
            }
        }
        return one(Value.num(A.rows, A.cols, re, im));
    }

    private Value rot90Fn(List<Value> a, int line) {
        need(a.size() >= 1, "rot90: Argument erwartet", line);
        Value A = numval(a.get(0), line, "rot90");
        int k = a.size() >= 2 ? iscal(a.get(1), line, "rot90") : 1;
        k = ((k % 4) + 4) % 4;
        Value cur = A;
        for (int i = 0; i < k; i++) {
            int m = cur.rows, n = cur.cols;
            // B(i,j) = A(j, n-1-i)  →  aus A(r,c) wird B(n-1-c, r)
            double[] re = new double[m * n], im = new double[m * n];
            for (int r = 0; r < m; r++) {
                for (int c = 0; c < n; c++) {
                    int idx = (n - 1 - c) + r * n;
                    re[idx] = cur.reAt(r, c);
                    im[idx] = cur.imAt(r, c);
                }
            }
            cur = Value.num(n, m, re, im);
        }
        return cur;
    }

    private Value triFn(List<Value> a, boolean upper, int line) {
        need(a.size() >= 1, "triu/tril: Argument erwartet", line);
        Value A = numval(a.get(0), line, "triu");
        int k = a.size() >= 2 ? iscal(a.get(1), line, "triu") : 0;
        double[] re = new double[A.rows * A.cols], im = new double[A.rows * A.cols];
        for (int r = 0; r < A.rows; r++) {
            for (int c = 0; c < A.cols; c++) {
                boolean keep = upper ? (c - r >= k) : (c - r <= k);
                int p = r + c * A.rows;
                if (keep) { re[p] = A.re[p]; im[p] = A.im[p]; }
            }
        }
        return Value.num(A.rows, A.cols, re, im);
    }

    // ---------- Groesse ----------

    private Value[] sizeFn(List<Value> a, int nargout, int line) {
        need(a.size() >= 1 && a.size() <= 2, "size: 1 oder 2 Argumente erwartet", line);
        Value v = a.get(0);
        int r = v.isChar() ? (v.text.isEmpty() ? 0 : 1) : v.rows;
        int c = v.isChar() ? v.text.length() : v.cols;
        if (a.size() == 2) {
            int dim = iscal(a.get(1), line, "size");
            if (dim == 1) return one(Value.scalar(r));
            if (dim == 2) return one(Value.scalar(c));
            return one(Value.scalar(1));
        }
        if (nargout >= 2) return new Value[]{Value.scalar(r), Value.scalar(c)};
        return one(Value.rowVector(r, c));
    }

    private Value normFn(List<Value> a, int line) {
        need(a.size() >= 1 && a.size() <= 2, "norm: 1 oder 2 Argumente erwartet", line);
        Value A = numval(a.get(0), line, "norm");
        String kind = a.size() >= 2 ? sval(a.get(1), line, "norm") : "";
        if (A.isVector()) {
            double sum = 0;
            for (int i = 0; i < A.re.length; i++) sum += A.re[i] * A.re[i] + A.im[i] * A.im[i];
            return Value.scalar(Math.sqrt(sum));
        }
        if (kind.equals("inf")) {
            double best = 0;
            for (int r = 0; r < A.rows; r++) {
                double s = 0;
                for (int c = 0; c < A.cols; c++) s += Math.hypot(A.reAt(r, c), A.imAt(r, c));
                best = Math.max(best, s);
            }
            return Value.scalar(best);
        }
        if (kind.equals("1")) {
            double best = 0;
            for (int c = 0; c < A.cols; c++) {
                double s = 0;
                for (int r = 0; r < A.rows; r++) s += Math.hypot(A.reAt(r, c), A.imAt(r, c));
                best = Math.max(best, s);
            }
            return Value.scalar(best);
        }
        double sum = 0;
        for (int i = 0; i < A.re.length; i++) sum += A.re[i] * A.re[i] + A.im[i] * A.im[i];
        return Value.scalar(Math.sqrt(sum));
    }

    private Value dotFn(List<Value> a, int line) {
        need(a.size() == 2, "dot: 2 Argumente erwartet", line);
        Value x = numval(a.get(0), line, "dot"), y = numval(a.get(1), line, "dot");
        need(x.numel() == y.numel(), "dot: gleiche Laenge erwartet", line);
        double sr = 0, si = 0;
        for (int i = 0; i < x.re.length; i++) {
            // conj(x) * y
            double xr = x.re[i], xi = -x.im[i], yr = y.re[i], yi = y.im[i];
            sr += xr * yr - xi * yi;
            si += xr * yi + xi * yr;
        }
        return Value.complex(sr, si);
    }

    private Value crossFn(List<Value> a, int line) {
        need(a.size() == 2, "cross: 2 Argumente erwartet", line);
        Value x = numval(a.get(0), line, "cross"), y = numval(a.get(1), line, "cross");
        need(x.numel() == 3 && y.numel() == 3, "cross: Vektoren mit 3 Elementen erwartet", line);
        boolean row = x.rows == 1;
        double[] xr = x.re.clone(), xi = x.im.clone(), yr = y.re.clone(), yi = y.im.clone();
        double[] rr = new double[3], ri = new double[3];
        int[][] idx = {{1, 2}, {2, 0}, {0, 1}};
        for (int k = 0; k < 3; k++) {
            int i = idx[k][0], j = idx[k][1];
            // x[i]*y[j] - x[j]*y[i]
            double ar = xr[i] * yr[j] - xi[i] * yi[j], ai = xr[i] * yi[j] + xi[i] * yr[j];
            double br = xr[j] * yr[i] - xi[j] * yi[i], bi = xr[j] * yi[i] + xi[j] * yr[i];
            rr[k] = ar - br; ri[k] = ai - bi;
        }
        return row ? Value.num(1, 3, rr, ri) : Value.num(3, 1, rr, ri);
    }

    // ---------- Eigenwerte (symmetrisch) ----------

    private Value[] eigFn(List<Value> a, int nargout, int line) {
        need(a.size() == 1, "eig: 1 Argument erwartet", line);
        Value A = numval(a.get(0), line, "eig");
        need(A.rows == A.cols, "eig: quadratische Matrix erwartet", line);
        int n = A.rows;
        double maxAbs = 0;
        for (int i = 0; i < A.re.length; i++) maxAbs = Math.max(maxAbs, Math.hypot(A.re[i], A.im[i]));
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                need(Math.abs(A.reAt(r, c) - A.reAt(c, r)) <= 1e-9 * Math.max(1.0, maxAbs)
                        && Math.abs(A.imAt(r, c) + A.imAt(c, r)) <= 1e-9 * Math.max(1.0, maxAbs),
                        "eig: nur reelle symmetrische Matrizen werden unterstuetzt", line);
            }
        }
        double[][] m = new double[n][n];
        double[][] v = new double[n][n];
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                m[r][c] = A.reAt(r, c);
                v[r][c] = r == c ? 1 : 0;
            }
        }
        for (int sweep = 0; sweep < 80; sweep++) {
            double off = 0;
            for (int p = 0; p < n; p++) for (int q = p + 1; q < n; q++) off += m[p][q] * m[p][q];
            if (off < 1e-30 * Math.max(1.0, maxAbs * maxAbs)) break;
            for (int p = 0; p < n - 1; p++) {
                for (int q = p + 1; q < n; q++) {
                    double apq = m[p][q];
                    if (Math.abs(apq) < 1e-300) continue;
                    double theta = (m[q][q] - m[p][p]) / (2 * apq);
                    double t = (theta == 0 ? 1.0 : Math.signum(theta) / (Math.abs(theta) + Math.sqrt(theta * theta + 1)));
                    double c = 1 / Math.sqrt(t * t + 1);
                    double s = t * c;
                    for (int k = 0; k < n; k++) {
                        double akp = m[k][p], akq = m[k][q];
                        m[k][p] = c * akp - s * akq;
                        m[k][q] = s * akp + c * akq;
                    }
                    for (int k = 0; k < n; k++) {
                        double apk = m[p][k], aqk = m[q][k];
                        m[p][k] = c * apk - s * aqk;
                        m[q][k] = s * apk + c * aqk;
                    }
                    for (int k = 0; k < n; k++) {
                        double vkp = v[k][p], vkq = v[k][q];
                        v[k][p] = c * vkp - s * vkq;
                        v[k][q] = s * vkp + c * vkq;
                    }
                }
            }
        }
        // aufsteigend sortieren
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (x, y) -> Double.compare(m[x][x], m[y][y]));
        double[] vals = new double[n];
        for (int i = 0; i < n; i++) vals[i] = m[order[i]][order[i]];
        if (nargout >= 2) {
            double[] vre = new double[n * n];
            double[] dre = new double[n * n];
            for (int c = 0; c < n; c++) {
                dre[c + c * n] = vals[c];
                for (int r = 0; r < n; r++) vre[r + c * n] = v[r][order[c]];
            }
            return new Value[]{Value.reals(n, n, vre), Value.reals(n, n, dre)};
        }
        return one(Value.reals(n, 1, vals));
    }

    // ---------- Polynome ----------

    private Value polyvalFn(List<Value> a, int line) {
        need(a.size() == 2, "polyval: 2 Argumente erwartet", line);
        Value p = numval(a.get(0), line, "polyval");
        Value x = numval(a.get(1), line, "polyval");
        need(p.isVector(), "polyval: Koeffizientenvektor erwartet", line);
        int m = p.numel();
        double[] re = new double[x.re.length], im = new double[x.im.length];
        for (int i = 0; i < x.re.length; i++) {
            double vr = 0, vi = 0;
            for (int k = 0; k < m; k++) {
                double pr = p.re[k], pi = p.im[k];
                double[] m1 = Ops.cmul(vr, vi, x.re[i], x.im[i]);
                vr = m1[0] + pr; vi = m1[1] + pi;
            }
            re[i] = vr; im[i] = vi;
        }
        return Value.num(x.rows, x.cols, re, im);
    }

    private Value rootsFn(List<Value> a, int line) {
        need(a.size() == 1, "roots: 1 Argument erwartet", line);
        Value p = numval(a.get(0), line, "roots");
        need(p.isVector(), "roots: Koeffizientenvektor erwartet", line);
        int len = p.numel();
        int start = 0;
        while (start < len - 1 && p.re[start] == 0 && p.im[start] == 0) start++;
        int deg = len - start - 1;
        if (deg <= 0) return Value.reals(0, 1, new double[0]);
        double[] cr = new double[deg + 1], ci = new double[deg + 1];
        for (int i = 0; i <= deg; i++) { cr[i] = p.re[start + i]; ci[i] = p.im[start + i]; }
        // durch fuehrenden Koeffizienten normieren
        double[] invLead = Ops.cdiv(1, 0, cr[0], ci[0]);
        for (int i = 0; i <= deg; i++) {
            double[] q = Ops.cmul(cr[i], ci[i], invLead[0], invLead[1]);
            cr[i] = q[0]; ci[i] = q[1];
        }
        int n = deg;
        double[] rr = new double[n], ri = new double[n];
        double zr = 1, zi = 0;
        for (int k = 0; k < n; k++) {
            double[] q = Ops.cmul(zr, zi, 0.4, 0.9);
            zr = q[0]; zi = q[1];
            rr[k] = zr; ri[k] = zi;
        }
        for (int iter = 0; iter < 500; iter++) {
            double maxDelta = 0;
            for (int k = 0; k < n; k++) {
                double pr = cr[0], pi = ci[0];
                for (int i = 1; i <= n; i++) {
                    double[] q = Ops.cmul(pr, pi, rr[k], ri[k]);
                    pr = q[0] + cr[i]; pi = q[1] + ci[i];
                }
                double dr = 1, di = 0;
                for (int j = 0; j < n; j++) {
                    if (j == k) continue;
                    double[] q = Ops.cmul(dr, di, rr[k] - rr[j], ri[k] - ri[j]);
                    dr = q[0]; di = q[1];
                }
                if (Math.hypot(dr, di) < 1e-300) { dr = 1e-12; di = 1e-12; }
                double[] delta = Ops.cdiv(pr, pi, dr, di);
                rr[k] -= delta[0]; ri[k] -= delta[1];
                maxDelta = Math.max(maxDelta, Math.hypot(delta[0], delta[1]));
            }
            if (maxDelta < 1e-13) break;
        }
        // winzige Imaginaeranteile bereinigen
        double scale = 1;
        for (int k = 0; k < n; k++) scale = Math.max(scale, Math.abs(rr[k]));
        for (int k = 0; k < n; k++) {
            if (Math.abs(ri[k]) < 1e-12 * scale) ri[k] = 0;
            if (Math.abs(rr[k]) < 1e-13 * scale) rr[k] = 0;
        }
        return Value.num(n, 1, rr, ri);
    }

    private Value convFn(List<Value> a, int line) {
        need(a.size() == 2, "conv: 2 Argumente erwartet", line);
        Value x = numval(a.get(0), line, "conv"), y = numval(a.get(1), line, "conv");
        need(x.isVector() && y.isVector(), "conv: Vektoren erwartet", line);
        int n = x.numel(), m = y.numel();
        int len = n + m - 1;
        double[] re = new double[len], im = new double[len];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < m; j++) {
                double[] q = Ops.cmul(x.re[i], x.im[i], y.re[j], y.im[j]);
                re[i + j] += q[0]; im[i + j] += q[1];
            }
        }
        return Value.num(1, len, re, im);
    }

    // ---------- FFT ----------

    private Value fftFn(List<Value> a, boolean inverse, int line) {
        String fn = inverse ? "ifft" : "fft";
        need(a.size() >= 1 && a.size() <= 2, fn + ": 1 oder 2 Argumente erwartet", line);
        Value X = numval(a.get(0), line, fn);
        boolean vector = X.isVector() || X.numel() <= 1;
        int n;
        if (a.size() == 2) {
            n = iscal(a.get(1), line, fn);
        } else {
            n = vector ? X.numel() : X.rows;
        }
        need(n >= 1, fn + ": Laenge muss positiv sein", line);
        if (vector) {
            double[] re = new double[n], im = new double[n];
            dft(X.re, X.im, X.numel(), re, im, n, inverse);
            // Form erhalten (Vektor) bzw. Laenge n
            if (X.rows == 1 && X.cols > 1) return Value.num(1, n, re, im);
            return Value.num(n, 1, re, im);
        }
        int cols = X.cols;
        double[] re = new double[n * cols], im = new double[n * cols];
        double[] colRe = new double[X.rows], colIm = new double[X.rows];
        for (int c = 0; c < cols; c++) {
            for (int r = 0; r < X.rows; r++) { colRe[r] = X.reAt(r, c); colIm[r] = X.imAt(r, c); }
            double[] oRe = new double[n], oIm = new double[n];
            dft(colRe, colIm, X.rows, oRe, oIm, n, inverse);
            for (int r = 0; r < n; r++) {
                re[r + c * n] = oRe[r];
                im[r + c * n] = oIm[r];
            }
        }
        return Value.num(n, cols, re, im);
    }

    private static void dft(double[] xr, double[] xi, int inLen, double[] outR, double[] outI, int n, boolean inverse) {
        double sign = inverse ? 1 : -1;
        double twoPi = 2 * Math.PI;
        for (int k = 0; k < n; k++) {
            double sr = 0, si = 0;
            for (int m = 0; m < inLen; m++) {
                if (m >= n) break;
                double ang = sign * twoPi * ((long) k * m % n) / n;
                double c = Math.cos(ang), s = Math.sin(ang);
                double x = xr[m], y = xi[m];
                sr += x * c - y * s;
                si += x * s + y * c;
            }
            if (inverse) { sr /= n; si /= n; }
            outR[k] = sr;
            outI[k] = si;
        }
        double scale = 0;
        for (int k = 0; k < n; k++) scale = Math.max(scale, Math.max(Math.abs(outR[k]), Math.abs(outI[k])));
        double tol = 1e-12 * Math.max(1.0, scale);
        for (int k = 0; k < n; k++) {
            if (Math.abs(outI[k]) < tol) outI[k] = 0;
            if (Math.abs(outR[k]) < tol) outR[k] = 0;
        }
    }

    // ---------- Zahlen <-> Strings ----------

    private static final class Item {
        boolean isStr;
        String s;
        double re, im;
    }

    private static String decodeEscapes(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                switch (n) {
                    case 'n': sb.append('\n'); i++; continue;
                    case 't': sb.append('\t'); i++; continue;
                    case 'r': sb.append('\r'); i++; continue;
                    case '\\': sb.append('\\'); i++; continue;
                    case 'a': sb.append('\u0007'); i++; continue;
                    case 'b': sb.append('\b'); i++; continue;
                    case 'f': sb.append('\f'); i++; continue;
                    case 'v': sb.append('\u000B'); i++; continue;
                    default: break;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String formatString(String rawFmt, List<Value> args, int line) {
        String fmt = decodeEscapes(rawFmt);
        List<Item> items = new ArrayList<>();
        for (Value v : args) {
            if (v.isChar()) {
                Item it = new Item();
                it.isStr = true; it.s = v.text;
                items.add(it);
            } else if (v.isNum()) {
                for (int i = 0; i < v.numel(); i++) {
                    Item it = new Item();
                    it.re = v.re[i];
                    it.im = v.im[i];
                    items.add(it);
                }
            } else {
                Item it = new Item();
                it.isStr = true; it.s = Format.display(v, false);
                items.add(it);
            }
        }
        StringBuilder out = new StringBuilder();
        int idx = 0;
        boolean anyConv = false;
        do {
            int startIdx = idx;
            anyConv = false;
            int i = 0;
            while (i < fmt.length()) {
                char ch = fmt.charAt(i);
                if (ch != '%') {
                    out.append(ch);
                    i++;
                    continue;
                }
                if (i + 1 < fmt.length() && fmt.charAt(i + 1) == '%') {
                    out.append('%');
                    i += 2;
                    continue;
                }
                // Formatangabe parsen
                int j = i + 1;
                StringBuilder flags = new StringBuilder();
                while (j < fmt.length() && "-+ 0#".indexOf(fmt.charAt(j)) >= 0) {
                    if (fmt.charAt(j) != '#') flags.append(fmt.charAt(j));
                    j++;
                }
                StringBuilder width = new StringBuilder();
                while (j < fmt.length() && Character.isDigit(fmt.charAt(j))) width.append(fmt.charAt(j++));
                StringBuilder prec = new StringBuilder();
                if (j < fmt.length() && fmt.charAt(j) == '.') {
                    j++;
                    while (j < fmt.length() && Character.isDigit(fmt.charAt(j))) prec.append(fmt.charAt(j++));
                    if (prec.length() == 0) prec.append('0');
                }
                while (j < fmt.length() && (fmt.charAt(j) == 'l' || fmt.charAt(j) == 'h')) j++;
                if (j >= fmt.length()) {
                    out.append(fmt.substring(i));
                    break;
                }
                char spec = fmt.charAt(j);
                j++;
                anyConv = true;
                Item item = idx < items.size() ? items.get(idx++) : null;
                if (spec == 'i' || spec == 'u') { }
                String f = "%" + flags + width + (prec.length() > 0 ? "." + prec : "");
                try {
                    switch (spec) {
                        case 'd': case 'i': case 'u': case 'x': case 'X': case 'o': {
                            long lv = item == null ? 0 : Math.round(item.re);
                            if (spec == 'x' || spec == 'X' || spec == 'o') {
                                out.append(String.format(Locale.US, f + spec, lv));
                            } else {
                                out.append(String.format(Locale.US, f + "d", lv));
                            }
                            break;
                        }
                        case 'g': case 'G': {
                            double dv = item == null ? 0 : item.re;
                            int pr = prec.length() > 0 ? Integer.parseInt(prec.toString()) : 6;
                            out.append(cFormatG(dv, pr, spec == 'G', flags.toString(), width.toString()));
                            break;
                        }
                        case 'f': case 'F': case 'e': case 'E': {
                            double dv = item == null ? 0 : item.re;
                            out.append(String.format(Locale.US, f + (spec == 'F' ? "f" : spec), dv));
                            break;
                        }
                        case 's': {
                            String sv = item == null ? "" : (item.isStr ? item.s : Format.realScalar(item.re, false));
                            out.append(String.format(Locale.US, f + "s", sv));
                            break;
                        }
                        case 'c': {
                            char cv = item == null ? ' ' : (item.isStr ? (item.s.isEmpty() ? ' ' : item.s.charAt(0)) : (char) Math.round(item.re));
                            out.append(String.format(Locale.US, f + "c", cv));
                            break;
                        }
                        default:
                            out.append('%').append(spec);
                    }
                } catch (RuntimeException e) {
                    out.append(item == null ? "" : (item.isStr ? item.s : Format.realScalar(item.re, false)));
                }
                i = j;
            }
            if (!anyConv) break;
        } while (idx < items.size() && idx > 0);
        return out.toString();
    }

    private Value num2strFn(Interpreter it, List<Value> a, int line) {
        need(a.size() >= 1 && a.size() <= 2, "num2str: 1 oder 2 Argumente erwartet", line);
        Value v = a.get(0);
        if (v.isChar()) return v;
        v = numval(v, line, "num2str");
        if (a.size() == 2) {
            Value f = a.get(1);
            if (f.isChar()) {
                if (f.text.contains("%")) return Value.str(formatString(f.text, java.util.Collections.singletonList(v), line));
                int p = 0;
                try { p = Integer.parseInt(f.text.trim()); } catch (NumberFormatException e) { p = 4; }
                return Value.str(num2strWithPrecision(v, p));
            } else {
                int p = iscal(f, line, "num2str");
                return Value.str(num2strWithPrecision(v, p));
            }
        }
        if (v.isScalar()) {
            if (!v.isRealExact()) {
                return Value.str(Format.realScalar(v.scalarRe(), it.longFormat) + (v.scalarIm() < 0 ? " - " : " + ")
                        + Format.realScalar(Math.abs(v.scalarIm()), it.longFormat) + "i");
            }
            return Value.str(Format.realScalar(v.scalarRe(), it.longFormat));
        }
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < v.rows; r++) {
            if (r > 0) sb.append('\n');
            for (int c = 0; c < v.cols; c++) {
                if (c > 0) sb.append("  ");
                sb.append(Format.realScalar(v.reAt(r, c), it.longFormat));
            }
        }
        return Value.str(sb.toString());
    }

    /** C-printf-kompatibles %g (Java %g laesst nachfolgende Nullen stehen). */
    private static String cFormatG(double v, int precision, boolean upper, String flags, String width) {
        if (precision <= 0) precision = 6;
        if (Double.isNaN(v)) return "NaN";
        if (Double.isInfinite(v)) return v > 0 ? "Inf" : "-Inf";
        double av = Math.abs(v);
        int exp = 0;
        if (av != 0) exp = (int) Math.floor(Math.log10(av));
        String body;
        if (av != 0 && (exp < -4 || exp >= precision)) {
            int p = Math.max(0, precision - 1);
            body = String.format(Locale.US, "%." + p + "e", v);
            int e = body.indexOf('e');
            String mant = body.substring(0, e);
            String ex = body.substring(e);
            if (mant.contains(".")) {
                int end = mant.length();
                while (end > 0 && mant.charAt(end - 1) == '0') end--;
                if (end > 0 && mant.charAt(end - 1) == '.') end--;
                mant = mant.substring(0, end);
            }
            body = mant + (upper ? ex.toUpperCase(Locale.ROOT) : ex);
        } else {
            int dec = Math.max(0, precision - 1 - exp);
            body = String.format(Locale.US, "%." + dec + "f", v);
            if (body.contains(".")) {
                int end = body.length();
                while (end > 0 && body.charAt(end - 1) == '0') end--;
                if (end > 0 && body.charAt(end - 1) == '.') end--;
                body = body.substring(0, end);
            }
            if (body.equals("-0")) body = "0";
        }
        if (v >= 0 && (flags.contains("+") || flags.contains(" "))) {
            body = (flags.contains("+") ? "+" : " ") + body;
        }
        if (width != null && !width.isEmpty()) {
            int w = 0;
            try { w = Integer.parseInt(width); } catch (NumberFormatException ignored) { }
            if (body.length() < w) {
                if (flags.contains("-")) {
                    StringBuilder sb = new StringBuilder(body);
                    while (sb.length() < w) sb.append(' ');
                    body = sb.toString();
                } else if (flags.contains("0")) {
                    String sign = "";
                    if (body.startsWith("-") || body.startsWith("+") || body.startsWith(" ")) {
                        sign = body.substring(0, 1);
                        body = body.substring(1);
                    }
                    StringBuilder sb = new StringBuilder(body);
                    while (sb.length() + sign.length() < w) sb.insert(0, '0');
                    body = sign + sb;
                } else {
                    StringBuilder sb = new StringBuilder(body);
                    while (sb.length() < w) sb.insert(0, ' ');
                    body = sb.toString();
                }
            }
        }
        return body;
    }

    private static String num2strWithPrecision(Value v, int p) {
        String fmt = "%." + Math.max(0, p) + "g";
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < v.rows; r++) {
            if (r > 0) sb.append('\n');
            for (int c = 0; c < v.cols; c++) {
                if (c > 0) sb.append("  ");
                sb.append(String.format(Locale.US, fmt, v.reAt(r, c)));
            }
        }
        return sb.toString();
    }

    private Value int2strFn(List<Value> a, int line) {
        need(a.size() == 1, "int2str: 1 Argument erwartet", line);
        Value v = numval(a.get(0), line, "int2str");
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < v.rows; r++) {
            if (r > 0) sb.append('\n');
            for (int c = 0; c < v.cols; c++) {
                if (c > 0) sb.append("  ");
                sb.append(Math.round(v.reAt(r, c)));
            }
        }
        return Value.str(sb.toString());
    }

    // ---------- Plot ----------

    private static boolean isStyleString(String s) {
        if (s.isEmpty()) return false;
        String allowed = "rgbcmykwIo-:.*+xsd^v<>";
        for (int i = 0; i < s.length(); i++) if (allowed.indexOf(s.charAt(i)) < 0) return false;
        return true;
    }

    private static void applyStyle(PlotSpec.Series ser, String s) {
        int start = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ("rgbcmykw".indexOf(ch) >= 0) {
                ser.color = "rgbcmykw".indexOf(ch);
                s = s.substring(0, i) + " " + s.substring(i + 1);
            }
        }
        String t = s.replace(" ", "");
        ser.style = "";
        if (t.contains("--")) ser.style = "--";
        else if (t.contains("-.")) ser.style = "-.";
        else if (t.contains(":")) ser.style = ":";
        else if (t.contains("-")) ser.style = "-";
        for (char ch : t.toCharArray()) {
            if ("o*+x.sd^v<>".indexOf(ch) >= 0) { ser.marker = String.valueOf(ch); break; }
            if (ch == 'I') { ser.marker = "o"; break; }
        }
    }

    private void addSeries(Interpreter it, PlotSpec ps, Value xVal, Value yVal, String style, int line) {
        Value y = numval(yVal, line, "plot");
        Value x = xVal == null ? null : numval(xVal, line, "plot");
        // komplexer Vektor → Realteil gegen Imaginaerteil
        if (x == null && y.isVector() && !y.isRealExact()) {
            int n = y.numel();
            double[] xd = new double[n];
            for (int i = 0; i < n; i++) xd[i] = y.re[i];
            Value xx = Value.reals(1, n, xd);
            Value yy = Value.reals(1, n, y.im.clone());
            xVal = xx;
            x = xx;
            y = yy;
        } else if (!y.isRealExact()) {
            y = Value.reals(y.rows, y.cols, y.re.clone());
        }
        if (xVal != null && !x.isRealExact()) x = Value.reals(x.rows, x.cols, x.re.clone());

        if (y.rows == 1 || y.cols == 1) {
            int n = y.numel();
            double[] yd = new double[n];
            for (int i = 0; i < n; i++) yd[i] = y.re[i];
            double[] xd;
            if (x == null) {
                xd = new double[n];
                for (int i = 0; i < n; i++) xd[i] = i + 1;
            } else {
                need(x.isVector() || x.isScalar(), "plot: x muss ein Vektor sein", line);
                need(x.numel() == n, "plot: x und y muessen gleich lang sein (" + x.numel() + " vs. " + n + ")", line);
                xd = new double[n];
                for (int i = 0; i < n; i++) xd[i] = x.re[i];
            }
            PlotSpec.Series ser = new PlotSpec.Series();
            ser.x = xd; ser.y = yd; ser.color = -1;
            if (style != null) applyStyle(ser, style);
            ps.series.add(ser);
            return;
        }
        // Matrix: jede Spalte eine Serie
        int rows = y.rows, cols = y.cols;
        int xlen = x == null ? rows : x.numel();
        need(xlen == rows, "plot: Zeilenzahl von y muss zur x-Laenge passen (" + rows + " vs. " + xlen + ")", line);
        for (int c = 0; c < cols; c++) {
            double[] xd = new double[rows], yd = new double[rows];
            for (int r = 0; r < rows; r++) {
                xd[r] = x == null ? r + 1 : x.re[r];
                yd[r] = y.reAt(r, c);
            }
            PlotSpec.Series ser = new PlotSpec.Series();
            ser.x = xd; ser.y = yd; ser.color = -1;
            if (style != null) applyStyle(ser, style);
            ps.series.add(ser);
        }
    }

    private void doPlot(Interpreter it, List<Value> args, int mode, int line) {
        need(!args.isEmpty(), "plot: mindestens 1 Argument erwartet", line);
        PlotSpec ps = it.plot;
        if (mode == 1) ps.xlog = true;
        else if (mode == 2) ps.ylog = true;
        else if (mode == 3) { ps.xlog = true; ps.ylog = true; }
        boolean replaced = false;
        // plot(y) oder plot(y, 'fmt')
        if (args.size() == 1 || (args.size() == 2 && args.get(1).isChar())) {
            Value y = numval(args.get(0), line, "plot");
            if (y.isVector() || y.isScalar() || (y.rows > 1 && y.cols > 1)) {
                String style = args.size() == 2 ? sval(args.get(1), line, "plot") : null;
                if (!ps.hold) { ps.series.clear(); ps.legend.clear(); replaced = true; }
                addSeries(it, ps, null, y, style, line);
                return;
            }
        }
        int i = 0;
        while (i < args.size()) {
            Value a = args.get(i);
            if (a.isChar()) {
                String s = a.text;
                if (isStyleString(s) && !ps.series.isEmpty()) {
                    applyStyle(ps.series.get(ps.series.size() - 1), s);
                    i++;
                    continue;
                }
                // Eigenschaftsname + Wert ueberspringen
                i += 2;
                continue;
            }
            if (i + 1 < args.size() && !args.get(i + 1).isChar()) {
                Value x = numval(a, line, "plot");
                Value y = numval(args.get(i + 1), line, "plot");
                i += 2;
                String style = null;
                if (i < args.size() && args.get(i).isChar() && isStyleString(args.get(i).text)) {
                    style = args.get(i).text;
                    i++;
                }
                if (!ps.hold && !replaced) { ps.series.clear(); ps.legend.clear(); replaced = true; }
                addSeries(it, ps, x, y, style, line);
            } else {
                // einzelnes y ohne Partner
                if (!ps.hold && !replaced) { ps.series.clear(); ps.legend.clear(); replaced = true; }
                addSeries(it, ps, null, numval(a, line, "plot"), null, line);
                i++;
            }
        }
    }
}
