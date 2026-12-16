package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Fuehrt geparste Octave-Programme aus. */
public final class Interpreter {
    public interface Output {
        void print(String s);
        void clear();
    }

    public static final class StringOutput implements Output {
        public final StringBuilder sb = new StringBuilder();
        @Override public void print(String s) { sb.append(s); }
        @Override public void clear() { sb.setLength(0); }
        @Override public String toString() { return sb.toString(); }
    }

    public static final class UserFunction {
        final String name;
        final List<String> rets;
        final List<String> params;
        final List<Ast.Stmt> body;
        final int line;
        UserFunction(String name, List<String> rets, List<String> params, List<Ast.Stmt> body, int line) {
            this.name = name; this.rets = rets; this.params = params; this.body = body; this.line = line;
        }
    }

    public static final class FunctionHandle {
        final boolean anon;
        final String name;
        final List<String> params;
        final Ast.Expr body;
        final Map<String, Value> capturedVars;
        final Map<String, UserFunction> capturedFuncs;
        FunctionHandle(boolean anon, String name, List<String> params, Ast.Expr body,
                       Map<String, Value> capturedVars, Map<String, UserFunction> capturedFuncs) {
            this.anon = anon; this.name = name; this.params = params; this.body = body;
            this.capturedVars = capturedVars; this.capturedFuncs = capturedFuncs;
        }
        @Override public String toString() {
            return anon ? "@(anonym)" : "@" + name;
        }
    }

    private static final class ReturnSignal extends RuntimeException { ReturnSignal() { super(null, null, false, false); } }
    private static final class BreakSignal extends RuntimeException { BreakSignal() { super(null, null, false, false); } }
    private static final class ContinueSignal extends RuntimeException { ContinueSignal() { super(null, null, false, false); } }

    public Map<String, Value> vars = new LinkedHashMap<>();
    public Map<String, UserFunction> functions = new LinkedHashMap<>();
    public final Output console;
    public final PlotSpec plot = new PlotSpec();
    public final Random random = new Random();
    public final Builtins builtins = new Builtins();
    public boolean longFormat = false;
    public long ticNanos = 0;
    public int indexEnd = -1;      // fuer 'end' im Index
    public int currentNargin = 0;
    public int currentNargout = 1;
    private int callDepth = 0;
    private volatile boolean cancelled = false;

    public Interpreter(Output out) {
        this.console = out;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isCancelled() { return cancelled; }

    private void checkCancel() {
        if (cancelled) throw new OctaveError("Abbruch durch Benutzer", 0);
        if (Thread.currentThread().isInterrupted()) throw new OctaveError("Abbruch durch Benutzer", 0);
    }

    /** Parst und fuehrt ein Skript aus. */
    public void run(String source) {
        List<Ast.Stmt> program = Parser.parse(source);
        // Funktionen vorab registrieren (Octave kennt alle Funktionen der Datei)
        for (Ast.Stmt s : program) {
            if (s instanceof Ast.FunctionDef) defineFunction((Ast.FunctionDef) s);
        }
        execBlock(program);
    }

    private void defineFunction(Ast.FunctionDef fd) {
        functions.put(fd.name, new UserFunction(fd.name, fd.rets, fd.params, fd.body, fd.line));
    }

    private void execBlock(List<Ast.Stmt> block) {
        for (Ast.Stmt s : block) {
            checkCancel();
            exec(s);
        }
    }

    private void exec(Ast.Stmt s) {
        if (s instanceof Ast.ExprStmt) {
            Ast.ExprStmt es = (Ast.ExprStmt) s;
            Value v = eval(es.expr);
            if (v.isVoid()) return;
            vars.put("ans", v);
            if (!es.suppress) printAssignment("ans", v);
            return;
        }
        if (s instanceof Ast.Assign) {
            Ast.Assign a = (Ast.Assign) s;
            Value rhs = eval(a.rhs);
            if (rhs.isVoid()) throw new OctaveError("Ausdruck liefert keinen Wert", a.line);
            if (a.target instanceof Ast.Id) {
                String name = ((Ast.Id) a.target).name;
                vars.put(name, rhs);
                if (!a.suppress) printAssignment(name, rhs);
            } else if (a.target instanceof Ast.Apply) {
                assignIndexed((Ast.Apply) a.target, rhs, a.line);
                if (!a.suppress) {
                    Ast.Apply ap = (Ast.Apply) a.target;
                    if (ap.base instanceof Ast.Id) printAssignment(((Ast.Id) ap.base).name, vars.get(((Ast.Id) ap.base).name));
                }
            } else {
                throw new OctaveError("ungueltiges Zuweisungsziel", a.line);
            }
            return;
        }
        if (s instanceof Ast.MultiAssign) {
            Ast.MultiAssign m = (Ast.MultiAssign) s;
            Value[] results = evalMulti(m.rhs, m.targets.size(), m.line);
            for (int i = 0; i < m.targets.size(); i++) {
                Ast.Expr t = m.targets.get(i);
                if (t instanceof Ast.StrLit) continue; // "~"
                if (!(t instanceof Ast.Id)) throw new OctaveError("ungueltiges Ziel in Mehrfachzuweisung", m.line);
                String name = ((Ast.Id) t).name;
                if (i >= results.length) throw new OctaveError("nicht genuegend Rueckgabewerte fuer '" + name + "'", m.line);
                Value v = results[i];
                vars.put(name, v);
                if (!m.suppress) printAssignment(name, v);
            }
            return;
        }
        if (s instanceof Ast.If) {
            Ast.If node = (Ast.If) s;
            for (int i = 0; i < node.conds.size(); i++) {
                if (eval(node.conds.get(i)).isTrue()) {
                    execBlock(node.bodies.get(i));
                    return;
                }
            }
            if (node.elseBody != null) execBlock(node.elseBody);
            return;
        }
        if (s instanceof Ast.For) {
            Ast.For f = (Ast.For) s;
            Value it = eval(f.iterable);
            if (!it.isNum() && !it.isChar()) throw new OctaveError("for: Matrix oder Zeichenkette erwartet", f.line);
            if (it.isChar()) {
                for (int i = 0; i < it.text.length(); i++) {
                    checkCancel();
                    vars.put(f.var, Value.complex(it.text.charAt(i), 0));
                    try { execBlock(f.body); }
                    catch (BreakSignal b) { break; }
                    catch (ContinueSignal c) { continue; }
                }
                return;
            }
            int cols = it.cols, rows = it.rows;
            for (int c = 0; c < cols; c++) {
                checkCancel();
                Value colVal;
                if (rows == 1) {
                    colVal = Value.complex(it.re[c], it.im[c]);
                } else {
                    double[] re = new double[rows], im = new double[rows];
                    for (int r = 0; r < rows; r++) {
                        re[r] = it.re[r + c * rows];
                        im[r] = it.im[r + c * rows];
                    }
                    colVal = Value.num(rows, 1, re, im);
                }
                vars.put(f.var, colVal);
                try { execBlock(f.body); }
                catch (BreakSignal b) { break; }
                catch (ContinueSignal c2) { continue; }
            }
            return;
        }
        if (s instanceof Ast.While) {
            Ast.While w = (Ast.While) s;
            while (true) {
                checkCancel();
                if (!eval(w.cond).isTrue()) break;
                try { execBlock(w.body); }
                catch (BreakSignal b) { break; }
                catch (ContinueSignal c) { continue; }
            }
            return;
        }
        if (s instanceof Ast.DoUntil) {
            Ast.DoUntil d = (Ast.DoUntil) s;
            while (true) {
                checkCancel();
                try { execBlock(d.body); }
                catch (BreakSignal b) { break; }
                catch (ContinueSignal c) { continue; }
                if (eval(d.cond).isTrue()) break;
            }
            return;
        }
        if (s instanceof Ast.Switch) {
            Ast.Switch sw = (Ast.Switch) s;
            Value subject = eval(sw.subject);
            for (int i = 0; i < sw.cases.size(); i++) {
                Value cv = eval(sw.cases.get(i));
                if (valuesEqual(subject, cv)) {
                    execBlock(sw.bodies.get(i));
                    return;
                }
            }
            if (sw.otherwise != null) execBlock(sw.otherwise);
            return;
        }
        if (s instanceof Ast.FunctionDef) {
            defineFunction((Ast.FunctionDef) s);
            return;
        }
        if (s instanceof Ast.Return) throw new ReturnSignal();
        if (s instanceof Ast.Break) throw new BreakSignal();
        if (s instanceof Ast.Continue) throw new ContinueSignal();
        if (s instanceof Ast.TryCatch) {
            Ast.TryCatch tc = (Ast.TryCatch) s;
            try {
                execBlock(tc.body);
            } catch (OctaveError e) {
                if (tc.errVar != null) vars.put(tc.errVar, Value.str(e.getMessage()));
                execBlock(tc.handler);
            }
            return;
        }
        throw new OctaveError("nicht unterstuetzte Anweisung", s.line);
    }

    private boolean valuesEqual(Value a, Value b) {
        if (a.isChar() && b.isChar()) return a.text.equals(b.text);
        if (a.isNum() && b.isNum()) {
            if (a.numel() == 1 && b.numel() == 1) {
                return a.scalarRe() == b.scalarRe() && a.scalarIm() == b.scalarIm();
            }
            if (a.rows != b.rows || a.cols != b.cols) return false;
            for (int i = 0; i < a.re.length; i++) {
                if (a.re[i] != b.re[i] || a.im[i] != b.im[i]) return false;
            }
            return true;
        }
        return false;
    }

    public void printAssignment(String name, Value v) {
        if (v.isVoid()) return;
        if (v.isChar()) {
            console.print(name + " = " + v.text + "\n");
            return;
        }
        if (v.isNum()) {
            if (v.rows == 0 || v.cols == 0) {
                console.print(name + " = []\n");
                return;
            }
            if (v.numel() == 1) {
                console.print(name + " = " + Format.display(v, longFormat) + "\n");
                return;
            }
            console.print(name + " =\n\n" + Format.display(v, longFormat) + "\n\n");
            return;
        }
        console.print(name + " = " + Format.display(v, longFormat) + "\n");
    }

    // ---------- Ausdruecke ----------

    public Value eval(Ast.Expr e) {
        if (e instanceof Ast.NumLit) return ((Ast.NumLit) e).value;
        if (e instanceof Ast.StrLit) return Value.str(((Ast.StrLit) e).text);
        if (e instanceof Ast.Id) return lookup(((Ast.Id) e).name, e.line);
        if (e instanceof Ast.AllExpr) throw new OctaveError("':' ist hier nur als Index erlaubt", e.line);
        if (e instanceof Ast.EndExpr) {
            if (indexEnd < 0) throw new OctaveError("'end' ist nur im Index erlaubt", e.line);
            return Value.scalar(indexEnd);
        }
        if (e instanceof Ast.Unary) {
            Ast.Unary u = (Ast.Unary) e;
            Value v = eval(u.e);
            switch (u.op) {
                case "+": return v;
                case "-": return Ops.negate(v, u.line);
                case "~":
                case "!": return Ops.mapUnary(v, (a, b) -> new double[]{(a == 0 && b == 0) ? 1 : 0, 0}, u.line);
                case "'": return Ops.transpose(v, true, u.line);
                case ".'": return Ops.transpose(v, false, u.line);
                default: throw new OctaveError("unbekannter Operator " + u.op, u.line);
            }
        }
        if (e instanceof Ast.Binary) {
            Ast.Binary b = (Ast.Binary) e;
            if (b.op.equals("&&")) {
                if (!eval(b.l).isTrue()) return Value.scalar(0);
                return Value.scalar(eval(b.r).isTrue() ? 1 : 0);
            }
            if (b.op.equals("||")) {
                if (eval(b.l).isTrue()) return Value.scalar(1);
                return Value.scalar(eval(b.r).isTrue() ? 1 : 0);
            }
            Value l = eval(b.l);
            Value r = eval(b.r);
            return applyBinary(b.op, l, r, b.line);
        }
        if (e instanceof Ast.Range) {
            Ast.Range r = (Ast.Range) e;
            Value start = numOrError(eval(r.start), r.line, "Bereich");
            Value stop = numOrError(eval(r.stop), r.line, "Bereich");
            Value step = r.step == null ? null : numOrError(eval(r.step), r.line, "Bereich");
            return Ops.range(start, step, stop, r.line);
        }
        if (e instanceof Ast.Apply) {
            Ast.Apply ap = (Ast.Apply) e;
            if (ap.base instanceof Ast.Id) {
                String name = ((Ast.Id) ap.base).name;
                if (!vars.containsKey(name)) {
                    List<Value> args = evalArgs(ap.args);
                    Value[] res = call(name, args, 1, ap.line);
                    return res.length > 0 ? res[0] : Value.VOID;
                }
            }
            Value base = eval(ap.base);
            if (base.isFunc()) {
                List<Value> args = evalArgs(ap.args);
                Value[] res = callHandle(base, args, 1, ap.line);
                return res.length > 0 ? res[0] : Value.VOID;
            }
            return indexRead(base, ap.args, ap.line);
        }
        if (e instanceof Ast.MatrixLit) {
            return evalMatrix((Ast.MatrixLit) e);
        }
        if (e instanceof Ast.AnonFn) {
            Ast.AnonFn a = (Ast.AnonFn) e;
            FunctionHandle h = new FunctionHandle(true, null, a.params, a.body,
                    new LinkedHashMap<>(vars), new LinkedHashMap<>(functions));
            return Value.func(h);
        }
        if (e instanceof Ast.FuncHandle) {
            FunctionHandle h = new FunctionHandle(false, ((Ast.FuncHandle) e).name, null, null, null, null);
            return Value.func(h);
        }
        throw new OctaveError("nicht unterstuetzter Ausdruck", e.line);
    }

    private Value numOrError(Value v, int line, String ctx) {
        if (!v.isNum() && !v.isChar()) throw new OctaveError(ctx + ": numerischer Wert erwartet", line);
        return Ops.toNumeric(v, line);
    }

    private List<Value> evalArgs(List<Ast.Expr> args) {
        List<Value> out = new ArrayList<>(args.size());
        for (Ast.Expr a : args) {
            if (a instanceof Ast.AllExpr) throw new OctaveError("':' ist hier nur als Index erlaubt", a.line);
            out.add(eval(a));
        }
        return out;
    }

    public Value applyBinary(String op, Value l, Value r, int line) {
        switch (op) {
            case "+":
            case "-":
            case ".*":
            case "./":
            case ".\\":
            case ".^":
            case "==":
            case "~=":
            case "<":
            case "<=":
            case ">":
            case ">=":
            case "&":
            case "|":
                return Ops.elemBinary(l, r, op, line);
            case "*":
                return Ops.multiply(l, r, line);
            case "/":
                return Ops.mrdivide(l, r, line);
            case "\\":
                return Ops.mldivide(l, r, line);
            case "^": {
                Value a = Ops.toNumeric(l, line);
                Value b = Ops.toNumeric(r, line);
                if (a.isScalar() && b.isScalar()) return Ops.elemBinary(a, b, ".^", line);
                if (!b.isScalar()) {
                    // elementweise Potenz nur mit .^
                    throw new OctaveError("Operator ^: skalare Exponenten erwartet (fuer elementweise: .^)", line);
                }
                double er = b.scalarRe(), ei = b.scalarIm();
                if (ei != 0) throw new OctaveError("Operator ^: komplexer Exponent bei Matrix nicht unterstuetzt", line);
                return Ops.matrixPower(a, er, line);
            }
            default:
                throw new OctaveError("unbekannter Operator " + op, line);
        }
    }

    private Value evalMatrix(Ast.MatrixLit m) {
        // Zeilenweise horizontale Verkettung, dann vertikale Verkettung
        List<Value> rowVals = new ArrayList<>();
        for (List<Ast.Expr> row : m.rows) {
            List<Value> elems = new ArrayList<>();
            for (Ast.Expr ex : row) elems.add(eval(ex));
            rowVals.add(concatRow(elems, m.line));
        }
        List<Value> nonEmpty = new ArrayList<>();
        for (Value v : rowVals) {
            if (isEmptyValue(v)) continue;
            nonEmpty.add(v);
        }
        if (nonEmpty.isEmpty()) return Value.reals(0, 0, new double[0]);
        // Zeichenketten
        boolean allChar = true;
        for (Value v : nonEmpty) if (!v.isChar()) { allChar = false; break; }
        if (allChar) {
            StringBuilder sb = new StringBuilder();
            for (Value v : nonEmpty) {
                if (v.rows > 1) throw new OctaveError("horizontale Verkettung von Zeichenketten ungleicher Hoehe", m.line);
                sb.append(v.text);
            }
            return Value.str(sb.toString());
        }
        // numerisch
        int cols = -1;
        int totalRows = 0;
        List<Value> nums = new ArrayList<>();
        for (Value v : nonEmpty) {
            if (v.isChar()) v = Ops.toNumeric(v, m.line);
            if (!v.isNum()) throw new OctaveError("Verkettung: numerische Matrix oder Zeichenkette erwartet", m.line);
            if (cols < 0) cols = v.cols;
            else if (v.cols != cols) throw new OctaveError("vertikale Verkettung: Spaltenzahlen passen nicht (" + cols + " vs. " + v.cols + ")", m.line);
            totalRows += v.rows;
            nums.add(v);
        }
        double[] re = new double[totalRows * cols], im = new double[totalRows * cols];
        int rOff = 0;
        for (Value v : nums) {
            for (int c = 0; c < cols; c++) {
                for (int r = 0; r < v.rows; r++) {
                    re[(rOff + r) + c * totalRows] = v.reAt(r, c);
                    im[(rOff + r) + c * totalRows] = v.imAt(r, c);
                }
            }
            rOff += v.rows;
        }
        return Value.num(totalRows, cols, re, im);
    }

    private boolean isEmptyValue(Value v) {
        return v.isNum() && v.numel() == 0;
    }

    private Value concatRow(List<Value> elems, int line) {
        List<Value> kept = new ArrayList<>();
        for (Value v : elems) {
            if (v.isVoid()) throw new OctaveError("Ausdruck liefert keinen Wert", line);
            if (v.isFunc()) throw new OctaveError("Funktionshandle kann nicht verkettet werden", line);
            if (!(v.isNum() && v.numel() == 0)) kept.add(v);
        }
        if (kept.isEmpty()) return Value.reals(0, 0, new double[0]);
        boolean allChar = true;
        for (Value v : kept) if (!v.isChar()) { allChar = false; break; }
        if (allChar) {
            StringBuilder sb = new StringBuilder();
            for (Value v : kept) {
                if (v.rows > 1) throw new OctaveError("horizontale Verkettung von Zeichenketten ungleicher Hoehe", line);
                sb.append(v.text);
            }
            return Value.str(sb.toString());
        }
        int rows = -1;
        int cols = 0;
        List<Value> nums = new ArrayList<>();
        for (Value v : kept) {
            if (v.isChar()) v = Ops.toNumeric(v, line);
            if (rows < 0) rows = v.rows;
            else if (v.rows != rows) throw new OctaveError("horizontale Verkettung: Zeilenzahlen passen nicht (" + rows + " vs. " + v.rows + ")", line);
            cols += v.cols;
            nums.add(v);
        }
        double[] re = new double[rows * cols], im = new double[rows * cols];
        int cOff = 0;
        for (Value v : nums) {
            for (int c = 0; c < v.cols; c++) {
                for (int r = 0; r < rows; r++) {
                    re[r + (cOff + c) * rows] = v.reAt(r, c);
                    im[r + (cOff + c) * rows] = v.imAt(r, c);
                }
            }
            cOff += v.cols;
        }
        return Value.num(rows, cols, re, im);
    }

    // ---------- Variablen / Funktionen ----------

    public Value lookup(String name, int line) {
        Value v = vars.get(name);
        if (v != null) return v;
        Value c = builtins.constant(name);
        if (c != null) return c;
        if (functions.containsKey(name) || builtins.has(name)) {
            Value[] res = call(name, new ArrayList<>(), 1, line);
            if (res.length > 0) return res[0];
        }
        throw new OctaveError("'" + name + "' ist nicht definiert", line);
    }

    public Value[] call(String name, List<Value> args, int nargout, int line) {
        checkCancel();
        UserFunction uf = functions.get(name);
        if (uf != null) {
            Value[] res = callUser(uf, args, nargout, line);
            checkNargout(name, res, nargout, line);
            return res;
        }
        if (builtins.has(name)) return builtins.call(name, this, args, nargout, line);
        throw new OctaveError("'" + name + "' ist nicht definiert", line);
    }

    private void checkNargout(String name, Value[] res, int nargout, int line) {
        if (nargout > res.length && !(res.length == 1 && res[0].isVoid())) {
            throw new OctaveError("zu viele Ausgabeargumente fuer '" + name + "' (verfuegbar: " + res.length + ")", line);
        }
    }

    private Value[] callUser(UserFunction f, List<Value> args, int nargout, int line) {
        if (args.size() > f.params.size()) {
            throw new OctaveError("zu viele Argumente fuer '" + f.name + "' (erwartet max. " + f.params.size() + ")", line);
        }
        callDepth++;
        if (callDepth > 400) {
            callDepth--;
            throw new OctaveError("maximale Rekursionstiefe erreicht", line);
        }
        Map<String, Value> savedVars = vars;
        Map<String, UserFunction> savedFuncs = functions;
        int savedNargin = currentNargin, savedNargout = currentNargout;
        vars = new LinkedHashMap<>();
        functions = new LinkedHashMap<>(functions);
        for (int i = 0; i < args.size(); i++) vars.put(f.params.get(i), args.get(i));
        currentNargin = args.size();
        currentNargout = nargout;
        vars.put("nargin", Value.scalar(args.size()));
        vars.put("nargout", Value.scalar(nargout));
        try {
            try {
                execBlock(f.body);
            } catch (ReturnSignal r) {
                // regulaeres Ende
            }
            if (f.rets.isEmpty()) return new Value[]{Value.VOID};
            List<Value> res = new ArrayList<>();
            for (String ret : f.rets) {
                Value v = vars.get(ret);
                if (v == null) {
                    throw new OctaveError("Rueckgabewert '" + ret + "' wurde in '" + f.name + "' nicht gesetzt", line);
                }
                res.add(v);
            }
            return res.toArray(new Value[0]);
        } finally {
            vars = savedVars;
            functions = savedFuncs;
            currentNargin = savedNargin;
            currentNargout = savedNargout;
            callDepth--;
        }
    }

    private Value[] callHandle(Value fv, List<Value> args, int nargout, int line) {
        FunctionHandle h = (FunctionHandle) fv.data;
        if (!h.anon) {
            return call(h.name, args, nargout, line);
        }
        if (args.size() > h.params.size()) {
            throw new OctaveError("zu viele Argumente fuer anonyme Funktion (erwartet max. " + h.params.size() + ")", line);
        }
        callDepth++;
        if (callDepth > 400) {
            callDepth--;
            throw new OctaveError("maximale Rekursionstiefe erreicht", line);
        }
        Map<String, Value> savedVars = vars;
        Map<String, UserFunction> savedFuncs = functions;
        int savedNargin = currentNargin, savedNargout = currentNargout;
        vars = new LinkedHashMap<>(h.capturedVars);
        functions = new LinkedHashMap<>(h.capturedFuncs);
        for (int i = 0; i < args.size(); i++) vars.put(h.params.get(i), args.get(i));
        currentNargin = args.size();
        currentNargout = nargout;
        try {
            Value v = eval(h.body);
            return new Value[]{v};
        } finally {
            vars = savedVars;
            functions = savedFuncs;
            currentNargin = savedNargin;
            currentNargout = savedNargout;
            callDepth--;
        }
    }

    private Value[] evalMulti(Ast.Expr rhs, int n, int line) {
        if (rhs instanceof Ast.Apply) {
            Ast.Apply ap = (Ast.Apply) rhs;
            if (ap.base instanceof Ast.Id) {
                String name = ((Ast.Id) ap.base).name;
                if (!vars.containsKey(name)) {
                    List<Value> args = evalArgs(ap.args);
                    Value[] res = call(name, args, n, line);
                    checkNargout(name, res, n, line);
                    return res;
                }
            }
            Value base = eval(ap.base);
            if (base.isFunc()) {
                Value[] res = callHandle(base, evalArgs(ap.args), n, line);
                checkNargout("Funktionshandle", res, n, line);
                return res;
            }
        }
        if (rhs instanceof Ast.Id) {
            String name = ((Ast.Id) rhs).name;
            if (!vars.containsKey(name)) {
                Value[] res = call(name, new ArrayList<>(), n, line);
                checkNargout(name, res, n, line);
                return res;
            }
        }
        Value v = eval(rhs);
        if (v.isFunc()) {
            Value[] res = callHandle(v, new ArrayList<>(), n, line);
            checkNargout("Funktionshandle", res, n, line);
            return res;
        }
        if (rhs instanceof Ast.FuncHandle) {
            String name = ((Ast.FuncHandle) rhs).name;
            Value[] res = call(name, new ArrayList<>(), n, line);
            checkNargout(name, res, n, line);
            return res;
        }
        throw new OctaveError("Mehrfachzuweisung braucht einen Funktionsaufruf", line);
    }

    // ---------- Indexing ----------

    private static final class Idx {
        int[] idx; // 1-basiert
        boolean all, mask;
        int nr, nc;
    }

    private Idx resolveIdx(Ast.Expr arg, int dimLen, int line) {
        return resolveIdx(arg, dimLen, line, false);
    }

    private Idx resolveIdx(Ast.Expr arg, int dimLen, int line, boolean allowBeyond) {
        Idx x = new Idx();
        if (arg instanceof Ast.AllExpr) {
            x.all = true;
            x.nr = 1;
            x.nc = dimLen;
            x.idx = new int[dimLen];
            for (int i = 0; i < dimLen; i++) x.idx[i] = i + 1;
            return x;
        }
        int saved = indexEnd;
        indexEnd = dimLen;
        Value v;
        try {
            v = eval(arg);
        } finally {
            indexEnd = saved;
        }
        if (v.isChar()) v = Ops.toNumeric(v, line);
        if (!v.isNum()) throw new OctaveError("Index muss numerisch sein", line);
        x.nr = v.rows;
        x.nc = v.cols;
        int n = v.numel();
        boolean zeroOne = n > 0;
        for (int i = 0; i < n && zeroOne; i++) {
            double a = v.re[i], b = v.im[i];
            if (b != 0 || (a != 0 && a != 1)) zeroOne = false;
        }
        if (zeroOne && n == dimLen && n > 1) {
            x.mask = true;
            int cnt = 0;
            for (int i = 0; i < n; i++) if (v.re[i] != 0) cnt++;
            x.idx = new int[cnt];
            int k = 0;
            for (int i = 0; i < n; i++) if (v.re[i] != 0) x.idx[k++] = i + 1;
            return x;
        }
        x.idx = new int[n];
        for (int i = 0; i < n; i++) {
            double a = v.re[i], b = v.im[i];
            if (b != 0 || a != Math.rint(a) || a < 1 || (!allowBeyond && a > dimLen)) {
                throw new OctaveError("Index " + Format.realScalar(a, false) + " ausserhalb des gueltigen Bereichs (1.." + dimLen + ")", line);
            }
            x.idx[i] = (int) a;
        }
        return x;
    }

    private Value indexRead(Value base, List<Ast.Expr> args, int line) {
        if (base.isChar()) return charIndexRead(base, args, line);
        if (!base.isNum()) throw new OctaveError("Indexing auf diesen Wert nicht unterstuetzt", line);
        if (args.size() == 1) {
            Idx ix = resolveIdx(args.get(0), base.numel(), line);
            int k = ix.idx.length;
            double[] re = new double[k], im = new double[k];
            for (int i = 0; i < k; i++) {
                int p = ix.idx[i] - 1;
                re[i] = base.re[p];
                im[i] = base.im[p];
            }
            if (args.get(0) instanceof Ast.AllExpr) {
                return Value.num(k, 1, re, im);
            }
            if (base.isVector() && !(ix.nr > 1 && ix.nc > 1)) {
                boolean row = base.rows == 1;
                return row ? Value.num(1, k, re, im) : Value.num(k, 1, re, im);
            }
            if (ix.mask) return Value.num(k, 1, re, im);
            return Value.num(ix.nr, ix.nc, re, im);
        }
        if (args.size() == 2) {
            Idx ri = resolveIdx(args.get(0), base.rows, line);
            Idx ci = resolveIdx(args.get(1), base.cols, line);
            int nr = ri.idx.length, nc = ci.idx.length;
            double[] re = new double[nr * nc], im = new double[nr * nc];
            for (int c = 0; c < nc; c++) {
                for (int r = 0; r < nr; r++) {
                    int p = (ri.idx[r] - 1) + (ci.idx[c] - 1) * base.rows;
                    re[r + c * nr] = base.re[p];
                    im[r + c * nr] = base.im[p];
                }
            }
            return Value.num(nr, nc, re, im);
        }
        throw new OctaveError("Indexing braucht 1 oder 2 Argumente", line);
    }

    private Value charIndexRead(Value base, List<Ast.Expr> args, int line) {
        String s = base.text;
        if (args.size() == 1) {
            Idx ix = resolveIdx(args.get(0), s.length(), line);
            StringBuilder sb = new StringBuilder();
            for (int p : ix.idx) sb.append(s.charAt(p - 1));
            return Value.str(sb.toString());
        }
        if (args.size() == 2) {
            Idx ri = resolveIdx(args.get(0), 1, line);
            Idx ci = resolveIdx(args.get(1), s.length(), line);
            StringBuilder sb = new StringBuilder();
            for (int rIdx : ri.idx) {
                if (rIdx != 1) throw new OctaveError("Zeichenketten-Index: Zeile 1 erwartet", line);
                for (int cIdx : ci.idx) sb.append(s.charAt(cIdx - 1));
            }
            return Value.str(sb.toString());
        }
        throw new OctaveError("Indexing braucht 1 oder 2 Argumente", line);
    }

    private void assignIndexed(Ast.Apply target, Value rhs, int line) {
        if (!(target.base instanceof Ast.Id)) {
            throw new OctaveError("verschachtelte Indexzuweisung wird nicht unterstuetzt", line);
        }
        String name = ((Ast.Id) target.base).name;
        Value base = vars.get(name);
        if (base == null) base = Value.reals(0, 0, new double[0]);
        if (!base.isNum()) throw new OctaveError("Indexzuweisung nur fuer numerische Matrizen", line);
        boolean deleting = rhs.isNum() && rhs.numel() == 0 && (rhs.rows == 0 || rhs.cols == 0);
        List<Ast.Expr> args = target.args;

        if (args.size() == 1) {
            boolean canGrow = deleting ? false : (base.numel() == 0 || base.isVector());
            Idx ix = resolveIdx(args.get(0), base.numel(), line, canGrow);
            boolean[] del = new boolean[base.numel()];
            if (deleting) {
                for (int p : ix.idx) del[p - 1] = true;
                int keep = 0;
                for (boolean d : del) if (!d) keep++;
                double[] re = new double[keep], im = new double[keep];
                int k = 0;
                for (int i = 0; i < base.numel(); i++) if (!del[i]) {
                    re[k] = base.re[i]; im[k] = base.im[i]; k++;
                }
                if (base.isVector()) {
                    boolean row = base.rows == 1;
                    vars.put(name, row ? Value.num(1, keep, re, im) : Value.num(keep, 1, re, im));
                } else {
                    vars.put(name, Value.num(keep, 1, re, im));
                }
                return;
            }
            int maxIdx = 0;
            for (int p : ix.idx) maxIdx = Math.max(maxIdx, p);
            int need = Math.max(base.numel(), maxIdx);
            int rows = base.rows, cols = base.cols;
            if (need > base.numel()) {
                if (base.rows == 0 && base.cols == 0) { rows = 1; cols = need; }
                else if (base.rows == 1) { cols = need; }
                else if (base.cols == 1) { rows = need; }
                else throw new OctaveError("Index " + maxIdx + " ueberschreitet die Matrixgrenzen", line);
            }
            double[] re = new double[rows * cols], im = new double[rows * cols];
            if (base.numel() > 0) {
                for (int c = 0; c < base.cols; c++) {
                    for (int r = 0; r < base.rows; r++) {
                        int to = r + c * rows;
                        re[to] = base.reAt(r, c);
                        im[to] = base.imAt(r, c);
                    }
                }
            }
            int cnt = ix.idx.length;
            if (rhs.numel() != 1 && rhs.numel() != cnt) {
                throw new OctaveError("Anzahl der zugewiesenen Werte passt nicht (" + rhs.numel() + " vs. " + cnt + ")", line);
            }
            // rhs kann CHAR sein → Codes
            Value rv = rhs.isChar() ? Ops.toNumeric(rhs, line) : rhs;
            for (int i = 0; i < cnt; i++) {
                int p = ix.idx[i] - 1;
                int src = rv.numel() == 1 ? 0 : i;
                re[p] = rv.re[src];
                im[p] = rv.im[src];
            }
            vars.put(name, Value.num(rows, cols, re, im));
            return;
        }

        if (args.size() == 2) {
            Idx ri = resolveIdx(args.get(0), base.rows, line, !deleting);
            Idx ci = resolveIdx(args.get(1), base.cols, line, !deleting);
            if (deleting) {
                boolean allRows = args.get(0) instanceof Ast.AllExpr;
                boolean allCols = args.get(1) instanceof Ast.AllExpr;
                boolean[] rowKeep = new boolean[base.rows];
                boolean[] colKeep = new boolean[base.cols];
                java.util.Arrays.fill(rowKeep, true);
                java.util.Arrays.fill(colKeep, true);
                if (allCols && !allRows) {
                    for (int p : ri.idx) rowKeep[p - 1] = false;
                    int nr = 0;
                    for (boolean k : rowKeep) if (k) nr++;
                    double[] re = new double[nr * base.cols], im = new double[nr * base.cols];
                    int rr = 0;
                    for (int r = 0; r < base.rows; r++) {
                        if (!rowKeep[r]) continue;
                        for (int c = 0; c < base.cols; c++) {
                            re[rr + c * nr] = base.reAt(r, c);
                            im[rr + c * nr] = base.imAt(r, c);
                        }
                        rr++;
                    }
                    vars.put(name, Value.num(nr, base.cols, re, im));
                    return;
                }
                if (allRows && !allCols) {
                    for (int p : ci.idx) colKeep[p - 1] = false;
                    int nc = 0;
                    for (boolean k : colKeep) if (k) nc++;
                    double[] re = new double[base.rows * nc], im = new double[base.rows * nc];
                    int cc = 0;
                    for (int c = 0; c < base.cols; c++) {
                        if (!colKeep[c]) continue;
                        for (int r = 0; r < base.rows; r++) {
                            re[r + cc * base.rows] = base.reAt(r, c);
                            im[r + cc * base.rows] = base.imAt(r, c);
                        }
                        cc++;
                    }
                    vars.put(name, Value.num(base.rows, nc, re, im));
                    return;
                }
                throw new OctaveError("Deletion nur ganzer Zeilen oder Spalten (z. B. A(2,:) = [])", line);
            }
            boolean allRows = args.get(0) instanceof Ast.AllExpr;
            boolean allCols = args.get(1) instanceof Ast.AllExpr;
            int nr = ri.idx.length, nc = ci.idx.length;
            int maxR = 0, maxC = 0;
            for (int p : ri.idx) maxR = Math.max(maxR, p);
            for (int p : ci.idx) maxC = Math.max(maxC, p);
            int rows = Math.max(base.rows, maxR), cols = Math.max(base.cols, maxC);
            double[] re = new double[rows * cols], im = new double[rows * cols];
            if (base.numel() > 0) {
                for (int c = 0; c < base.cols; c++) {
                    for (int r = 0; r < base.rows; r++) {
                        int to = r + c * rows;
                        re[to] = base.reAt(r, c);
                        im[to] = base.imAt(r, c);
                    }
                }
            }
            Value rv = rhs.isChar() ? Ops.toNumeric(rhs, line) : rhs;
            if (!rv.isNum()) throw new OctaveError("Zuweisung: numerischer Wert erwartet", line);
            boolean scalar = rv.numel() == 1;
            if (!scalar && (rv.rows != nr || rv.cols != nc)) {
                throw new OctaveError("Zuweisung: Groesse " + rv.rows + "x" + rv.cols + " passt nicht zu " + nr + "x" + nc, line);
            }
            for (int c = 0; c < nc; c++) {
                for (int r = 0; r < nr; r++) {
                    int dst = (ri.idx[r] - 1) + (ci.idx[c] - 1) * rows;
                    if (scalar) {
                        re[dst] = rv.re[0]; im[dst] = rv.im[0];
                    } else {
                        re[dst] = rv.reAt(r, c); im[dst] = rv.imAt(r, c);
                    }
                }
            }
            vars.put(name, Value.num(rows, cols, re, im));
            return;
        }
        throw new OctaveError("Indexzuweisung braucht 1 oder 2 Indizes", line);
    }
}
