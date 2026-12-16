package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.List;

/** Abstrakter Syntaxbaum. */
public final class Ast {
    private Ast() {}

    public static abstract class Expr {
        public int line;
    }

    public static final class NumLit extends Expr {
        public final Value value;
        public NumLit(Value v) { this.value = v; }
    }

    public static final class StrLit extends Expr {
        public final String text;
        public StrLit(String t) { this.text = t; }
    }

    public static final class Id extends Expr {
        public final String name;
        public Id(String n) { this.name = n; }
    }

    public static final class AllExpr extends Expr { }

    public static final class EndExpr extends Expr { }

    public static final class Unary extends Expr {
        public final String op;
        public final Expr e;
        public Unary(String op, Expr e) { this.op = op; this.e = e; }
    }

    public static final class Binary extends Expr {
        public final String op;
        public final Expr l, r;
        public Binary(String op, Expr l, Expr r) { this.op = op; this.l = l; this.r = r; }
    }

    public static final class Range extends Expr {
        public final Expr start, step, stop; // step darf null sein
        public Range(Expr start, Expr step, Expr stop) { this.start = start; this.step = step; this.stop = stop; }
    }

    /** Nachgestellter Aufruf/Index: base(args). */
    public static final class Apply extends Expr {
        public final Expr base;
        public final List<Expr> args;
        public Apply(Expr base, List<Expr> args) { this.base = base; this.args = args; }
    }

    public static final class MatrixLit extends Expr {
        public final List<List<Expr>> rows;
        public MatrixLit(List<List<Expr>> rows) { this.rows = rows; }
    }

    public static final class AnonFn extends Expr {
        public final List<String> params;
        public final Expr body;
        public AnonFn(List<String> params, Expr body) { this.params = params; this.body = body; }
    }

    public static final class FuncHandle extends Expr {
        public final String name;
        public FuncHandle(String name) { this.name = name; }
    }

    // ---------------- Statements ----------------

    public static abstract class Stmt {
        public int line;
    }

    public static final class ExprStmt extends Stmt {
        public final Expr expr;
        public final boolean suppress;
        public ExprStmt(Expr e, boolean suppress) { this.expr = e; this.suppress = suppress; }
    }

    public static final class Assign extends Stmt {
        public final Expr target; // Id oder Apply
        public final Expr rhs;
        public final boolean suppress;
        public Assign(Expr target, Expr rhs, boolean suppress) {
            this.target = target; this.rhs = rhs; this.suppress = suppress;
        }
    }

    public static final class MultiAssign extends Stmt {
        public final List<Expr> targets;
        public final Expr rhs;
        public final boolean suppress;
        public MultiAssign(List<Expr> targets, Expr rhs, boolean suppress) {
            this.targets = targets; this.rhs = rhs; this.suppress = suppress;
        }
    }

    public static final class If extends Stmt {
        public final List<Expr> conds = new ArrayList<>();
        public final List<List<Stmt>> bodies = new ArrayList<>();
        public List<Stmt> elseBody = null;
    }

    public static final class For extends Stmt {
        public final String var;
        public final Expr iterable;
        public final List<Stmt> body;
        public For(String var, Expr iterable, List<Stmt> body) {
            this.var = var; this.iterable = iterable; this.body = body;
        }
    }

    public static final class While extends Stmt {
        public final Expr cond;
        public final List<Stmt> body;
        public While(Expr cond, List<Stmt> body) { this.cond = cond; this.body = body; }
    }

    public static final class DoUntil extends Stmt {
        public final List<Stmt> body;
        public final Expr cond;
        public DoUntil(List<Stmt> body, Expr cond) { this.body = body; this.cond = cond; }
    }

    public static final class Switch extends Stmt {
        public final Expr subject;
        public final List<Expr> cases = new ArrayList<>();
        public final List<List<Stmt>> bodies = new ArrayList<>();
        public List<Stmt> otherwise = null;
        public Switch(Expr subject) { this.subject = subject; }
    }

    public static final class FunctionDef extends Stmt {
        public final String name;
        public final List<String> rets;
        public final List<String> params;
        public final List<Stmt> body;
        public FunctionDef(String name, List<String> rets, List<String> params, List<Stmt> body) {
            this.name = name; this.rets = rets; this.params = params; this.body = body;
        }
    }

    public static final class Return extends Stmt { }
    public static final class Break extends Stmt { }
    public static final class Continue extends Stmt { }

    public static final class TryCatch extends Stmt {
        public final List<Stmt> body;
        public final String errVar;
        public final List<Stmt> handler;
        public TryCatch(List<Stmt> body, String errVar, List<Stmt> handler) {
            this.body = body; this.errVar = errVar; this.handler = handler;
        }
    }
}
