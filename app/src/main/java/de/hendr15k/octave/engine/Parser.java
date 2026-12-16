package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Recursive-Descent-Parser fuer die unterstuetzte Octave-Teilmenge. */
public final class Parser {
    private static final Set<String> COMMANDS = new HashSet<>(Arrays.asList(
            "format", "hold", "grid", "clear", "close", "figure", "xlabel", "ylabel", "title",
            "legend", "axis", "more", "warning", "clc", "echo"));
    private static final Set<String> COMPARE_OPS = new HashSet<>(Arrays.asList(
            "==", "~=", "!=", "<", "<=", ">", ">="));

    private final List<Token> tokens;
    private int pos = 0;
    private int matrixDepth = 0;

    private Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public static List<Ast.Stmt> parse(String source) {
        List<Token> toks = Lexer.tokenize(source);
        return new Parser(toks).parseProgram();
    }

    // ---------- Token-Helfer ----------

    private Token peek() { return tokens.get(Math.min(pos, tokens.size() - 1)); }
    private Token peek(int k) { return tokens.get(Math.min(pos + k, tokens.size() - 1)); }
    private Token advance() { Token t = peek(); if (pos < tokens.size() - 1) pos++; return t; }

    private boolean isOp(Token t, String op) { return t.type == Token.Type.OP && t.text.equals(op); }
    private boolean checkOp(String op) { return isOp(peek(), op); }
    private boolean checkKw(String kw) { return peek().type == Token.Type.KW && peek().text.equals(kw); }
    private boolean checkType(Token.Type ty) { return peek().type == ty; }

    private boolean acceptOp(String op) {
        if (checkOp(op)) { advance(); return true; }
        return false;
    }

    private void expectOp(String op, String context) {
        if (!acceptOp(op)) throw err("erwartet '" + op + "' " + context + ", gefunden '" + tokenText(peek()) + "'");
    }

    private void expectKw(String kw) {
        if (!checkKw(kw)) throw err("erwartet '" + kw + "', gefunden '" + tokenText(peek()) + "'");
        advance();
    }

    private String expectIdent(String context) {
        if (peek().type != Token.Type.IDENT) throw err("erwartet Bezeichner " + context + ", gefunden '" + tokenText(peek()) + "'");
        return advance().text;
    }

    private OctaveError err(String msg) {
        return new OctaveError("Syntaxfehler: " + msg, peek().line);
    }

    private static String tokenText(Token t) {
        if (t.type == Token.Type.EOF) return "Dateiende";
        if (t.type == Token.Type.NL) return "Zeilenende";
        return t.text;
    }

    private void skipNl() {
        while (peek().type == Token.Type.NL) advance();
    }

    private void skipSeparators() {
        while (true) {
            Token t = peek();
            if (t.type == Token.Type.NL || isOp(t, ";") || isOp(t, ",")) advance();
            else break;
        }
    }

    // ---------- Programm / Statements ----------

    private List<Ast.Stmt> parseProgram() {
        List<Ast.Stmt> out = new ArrayList<>();
        while (true) {
            skipSeparators();
            if (peek().type == Token.Type.EOF) break;
            out.add(parseStatement());
        }
        return out;
    }

    private List<Ast.Stmt> parseBlockUntil(Set<String> stop) {
        List<Ast.Stmt> body = new ArrayList<>();
        while (true) {
            skipSeparators();
            Token t = peek();
            if (t.type == Token.Type.EOF) break;
            if (t.type == Token.Type.KW && stop.contains(t.text)) break;
            body.add(parseStatement());
        }
        return body;
    }

    private boolean finishStatement() {
        // gibt suppress (Semikolon) zurueck; Komma wird ebenfalls konsumiert
        if (checkOp(";")) { advance(); return true; }
        if (checkOp(",")) { advance(); }
        return false;
    }

    private boolean isCommandForm() {
        Token t = peek();
        if (t.type != Token.Type.IDENT || !COMMANDS.contains(t.text)) return false;
        Token n = peek(1);
        if (!n.spaceBefore) return false;
        return n.type == Token.Type.IDENT || n.type == Token.Type.STR || n.type == Token.Type.NUM;
    }

    private Ast.Stmt parseCommandStatement() {
        Token cmd = advance();
        List<Ast.Expr> args = new ArrayList<>();
        while (true) {
            Token t = peek();
            if (t.type == Token.Type.IDENT || t.type == Token.Type.NUM) {
                args.add(mk(new Ast.StrLit(t.text), t.line));
                advance();
            } else if (t.type == Token.Type.STR) {
                args.add(mk(new Ast.StrLit(t.text), t.line));
                advance();
            } else break;
        }
        boolean suppress = finishStatement();
        return mk(new Ast.ExprStmt(mk(new Ast.Apply(mk(new Ast.Id(cmd.text), cmd.line), args), cmd.line), suppress), cmd.line);
    }

    private Ast.Stmt parseStatement() {
        Token t = peek();
        if (t.type == Token.Type.KW) {
            switch (t.text) {
                case "if": return parseIf();
                case "for": return parseFor();
                case "while": return parseWhile();
                case "do": return parseDo();
                case "switch": return parseSwitch();
                case "function": return parseFunction();
                case "try": return parseTry();
                case "return": advance(); finishStatement(); return mk(new Ast.Return(), t.line);
                case "break": advance(); finishStatement(); return mk(new Ast.Break(), t.line);
                case "continue": advance(); finishStatement(); return mk(new Ast.Continue(), t.line);
                default:
                    throw err("unerwartetes Schluesselwort '" + t.text + "'");
            }
        }
        if (isOp(t, "[")) {
            Ast.Stmt multi = tryParseMultiAssign();
            if (multi != null) return multi;
        }
        if (isCommandForm()) return parseCommandStatement();

        int line = t.line;
        Ast.Expr e = parseExpr();
        Token n = peek();
        if (isOp(n, "=")) {
            advance();
            if (!(e instanceof Ast.Id) && !(e instanceof Ast.Apply)) {
                throw new OctaveError("Syntaxfehler: ungueltiges Ziel auf der linken Seite", n.line);
            }
            Ast.Expr rhs = parseExpr();
            boolean suppress = finishStatement();
            return mk(new Ast.Assign(e, rhs, suppress), line);
        }
        if (n.type == Token.Type.OP && (n.text.equals("+=") || n.text.equals("-=") || n.text.equals("*=") || n.text.equals("/="))) {
            String op = n.text.substring(0, 1);
            advance();
            if (!(e instanceof Ast.Id)) throw new OctaveError("Syntaxfehler: " + n.text + " braucht eine Variable", n.line);
            Ast.Expr rhs = parseExpr();
            boolean suppress = finishStatement();
            return mk(new Ast.Assign(e, mk(new Ast.Binary(op, e, rhs), n.line), suppress), line);
        }
        boolean suppress = finishStatement();
        return mk(new Ast.ExprStmt(e, suppress), line);
    }

    /** Erkennt "[a, b] =" (mehrfache Zuweisung). */
    private Ast.Stmt tryParseMultiAssign() {
        int p = pos;
        if (!isOp(tokens.get(p), "[")) return null;
        p++;
        List<Integer> targetIdx = new ArrayList<>();
        while (true) {
            Token t = tokens.get(Math.min(p, tokens.size() - 1));
            if (t.type == Token.Type.IDENT || isOp(t, "~")) {
                targetIdx.add(p);
                p++;
            } else {
                return null;
            }
            Token sep = tokens.get(Math.min(p, tokens.size() - 1));
            if (isOp(sep, ",")) { p++; continue; }
            if (isOp(sep, "]")) { p++; break; }
            return null;
        }
        Token eq = tokens.get(Math.min(p, tokens.size() - 1));
        if (!isOp(eq, "=")) return null;
        // Muster erkannt: konsumieren
        advance(); // [
        List<Ast.Expr> targets = new ArrayList<>();
        for (int i = 0; i < targetIdx.size(); i++) {
            Token t = advance();
            if (t.type == Token.Type.IDENT) targets.add(mk(new Ast.Id(t.text), t.line));
            else targets.add(mk(new Ast.StrLit("~"), t.line)); // Platzhalter fuer ~
            if (i + 1 < targetIdx.size()) expectOp(",", "in Mehrfachzuweisung");
        }
        expectOp("]", "in Mehrfachzuweisung");
        expectOp("=", "in Mehrfachzuweisung");
        Ast.Expr rhs = parseExpr();
        boolean suppress = finishStatement();
        return mk(new Ast.MultiAssign(targets, rhs, suppress), eq.line);
    }

    private Ast.Stmt parseIf() {
        Token start = advance(); // if
        Ast.If node = mk(new Ast.If(), start.line);
        Ast.Expr cond = parseExpr();
        node.conds.add(cond);
        node.bodies.add(parseBlockUntil(new HashSet<>(Arrays.asList("elseif", "else", "end"))));
        while (checkKw("elseif")) {
            advance();
            node.conds.add(parseExpr());
            node.bodies.add(parseBlockUntil(new HashSet<>(Arrays.asList("elseif", "else", "end"))));
        }
        if (checkKw("else")) {
            advance();
            node.elseBody = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        }
        expectKw("end");
        finishStatement();
        return node;
    }

    private Ast.Stmt parseFor() {
        Token start = advance(); // for
        Token paren = null;
        boolean wrapped = false;
        if (checkOp("(")) {
            // "for (i = 1:n)" ist erlaubt, aber "for i = 1:n" der Normalfall
            // Wir unterscheiden spaeter; einfach Klammern optional
        }
        String var = expectIdent("als Schleifenvariable");
        expectOp("=", "in for-Schleife");
        Ast.Expr iterable = parseExpr();
        if (checkOp(")")) advance();
        List<Ast.Stmt> body = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        expectKw("end");
        finishStatement();
        return mk(new Ast.For(var, iterable, body), start.line);
    }

    private Ast.Stmt parseWhile() {
        Token start = advance();
        Ast.Expr cond = parseExpr();
        List<Ast.Stmt> body = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        expectKw("end");
        finishStatement();
        return mk(new Ast.While(cond, body), start.line);
    }

    private Ast.Stmt parseDo() {
        Token start = advance();
        List<Ast.Stmt> body = parseBlockUntil(new HashSet<>(Arrays.asList("until")));
        expectKw("until");
        Ast.Expr cond = parseExpr();
        finishStatement();
        return mk(new Ast.DoUntil(body, cond), start.line);
    }

    private Ast.Stmt parseSwitch() {
        Token start = advance();
        Ast.Switch node = mk(new Ast.Switch(parseExpr()), start.line);
        skipSeparators();
        while (checkKw("case")) {
            advance();
            node.cases.add(parseExpr());
            node.bodies.add(parseBlockUntil(new HashSet<>(Arrays.asList("case", "otherwise", "end"))));
            skipSeparators();
        }
        if (checkKw("otherwise")) {
            advance();
            node.otherwise = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        }
        expectKw("end");
        finishStatement();
        return node;
    }

    private Ast.Stmt parseFunction() {
        Token start = advance(); // function
        List<String> rets = new ArrayList<>();
        String name;
        if (checkOp("[")) {
            advance();
            if (!checkOp("]")) {
                while (true) {
                    rets.add(expectIdent("als Rueckgabewert"));
                    if (acceptOp(",")) continue;
                    break;
                }
            }
            expectOp("]", "in Funktionskopf");
            expectOp("=", "in Funktionskopf");
            name = expectIdent("als Funktionsname");
        } else {
            String first = expectIdent("als Funktionsname");
            if (acceptOp("=")) {
                rets.add(first);
                name = expectIdent("als Funktionsname");
            } else {
                name = first;
            }
        }
        List<String> params = new ArrayList<>();
        if (acceptOp("(")) {
            if (!checkOp(")")) {
                while (true) {
                    params.add(expectIdent("als Parameter"));
                    if (acceptOp(",")) continue;
                    break;
                }
            }
            expectOp(")", "in Parameterliste");
        }
        List<Ast.Stmt> body = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        if (checkKw("end")) advance();
        finishStatement();
        return mk(new Ast.FunctionDef(name, rets, params, body), start.line);
    }

    private Ast.Stmt parseTry() {
        Token start = advance();
        List<Ast.Stmt> body = parseBlockUntil(new HashSet<>(Arrays.asList("catch")));
        expectKw("catch");
        String errVar = null;
        if (peek().type == Token.Type.IDENT) {
            errVar = advance().text;
        }
        List<Ast.Stmt> handler = parseBlockUntil(new HashSet<>(Arrays.asList("end")));
        expectKw("end");
        finishStatement();
        return mk(new Ast.TryCatch(body, errVar, handler), start.line);
    }

    // ---------- Ausdruecke ----------

    public Ast.Expr parseExpressionOnly() {
        return parseExpr();
    }

    private Ast.Expr parseExpr() {
        return parseOrOr();
    }

    private Ast.Expr parseOrOr() {
        Ast.Expr l = parseAndAnd();
        while (checkOp("||")) {
            Token op = advance();
            l = mk(new Ast.Binary("||", l, parseAndAnd()), op.line);
        }
        return l;
    }

    private Ast.Expr parseAndAnd() {
        Ast.Expr l = parseOr();
        while (checkOp("&&")) {
            Token op = advance();
            l = mk(new Ast.Binary("&&", l, parseOr()), op.line);
        }
        return l;
    }

    private Ast.Expr parseOr() {
        Ast.Expr l = parseAnd();
        while (checkOp("|")) {
            Token op = advance();
            l = mk(new Ast.Binary("|", l, parseAnd()), op.line);
        }
        return l;
    }

    private Ast.Expr parseAnd() {
        Ast.Expr l = parseComparison();
        while (checkOp("&")) {
            Token op = advance();
            l = mk(new Ast.Binary("&", l, parseComparison()), op.line);
        }
        return l;
    }

    private Ast.Expr parseComparison() {
        Ast.Expr l = parseRange();
        while (peek().type == Token.Type.OP && COMPARE_OPS.contains(peek().text)) {
            Token op = advance();
            String o = op.text.equals("!=") ? "~=" : op.text;
            l = mk(new Ast.Binary(o, l, parseRange()), op.line);
        }
        return l;
    }

    private Ast.Expr parseRange() {
        Ast.Expr first = parseAdditive();
        if (checkOp(":")) {
            Token colon = advance();
            Ast.Expr second = parseAdditive();
            if (checkOp(":")) {
                advance();
                Ast.Expr third = parseAdditive();
                return mk(new Ast.Range(first, second, third), colon.line);
            }
            return mk(new Ast.Range(first, null, second), colon.line);
        }
        return first;
    }

    private Ast.Expr parseAdditive() {
        Ast.Expr l = parseMultiplicative();
        while (peek().type == Token.Type.OP && (peek().text.equals("+") || peek().text.equals("-"))) {
            Token op = peek();
            if (matrixDepth > 0 && op.spaceBefore && !op.spaceAfter && op.text.equals("-")) {
                // "[1 -2]" → zwei Elemente
                break;
            }
            if (matrixDepth > 0 && op.spaceBefore && !op.spaceAfter && op.text.equals("+")) {
                break;
            }
            advance();
            l = mk(new Ast.Binary(op.text, l, parseMultiplicative()), op.line);
        }
        return l;
    }

    private Ast.Expr parseMultiplicative() {
        Ast.Expr l = parseUnary();
        while (peek().type == Token.Type.OP) {
            String o = peek().text;
            if (!(o.equals("*") || o.equals("/") || o.equals("\\") || o.equals(".*") || o.equals("./") || o.equals(".\\"))) break;
            Token op = advance();
            l = mk(new Ast.Binary(op.text, l, parseUnary()), op.line);
        }
        return l;
    }

    private Ast.Expr parseUnary() {
        Token t = peek();
        if (t.type == Token.Type.OP && (t.text.equals("+") || t.text.equals("-") || t.text.equals("~") || t.text.equals("!"))) {
            advance();
            Ast.Expr operand = parseUnary();
            return mk(new Ast.Unary(t.text, operand), t.line);
        }
        return parsePower();
    }

    private Ast.Expr parsePower() {
        Ast.Expr base = parsePostfix();
        if (checkOp("^") || checkOp(".^")) {
            Token op = advance();
            Ast.Expr exp = parseUnary();
            return mk(new Ast.Binary(op.text, base, exp), op.line);
        }
        return base;
    }

    private Ast.Expr parsePostfix() {
        Ast.Expr e = parsePrimary();
        while (true) {
            Token t = peek();
            if (isOp(t, "(")) {
                advance();
                List<Ast.Expr> args = new ArrayList<>();
                if (!checkOp(")")) {
                    while (true) {
                        args.add(parseExpr());
                        if (acceptOp(",")) continue;
                        break;
                    }
                }
                expectOp(")", "in Argumentliste");
                e = mk(new Ast.Apply(e, args), t.line);
            } else if (isOp(t, "'")) {
                advance();
                e = mk(new Ast.Unary("'", e), t.line);
            } else if (isOp(t, ".'")) {
                advance();
                e = mk(new Ast.Unary(".'", e), t.line);
            } else {
                break;
            }
        }
        return e;
    }

    private boolean startsElement(Token t) {
        if (t.type == Token.Type.NUM || t.type == Token.Type.IMAG || t.type == Token.Type.IDENT
                || t.type == Token.Type.STR) return true;
        if (t.type == Token.Type.KW && t.text.equals("end")) return true;
        if (t.type == Token.Type.OP) {
            return t.text.equals("(") || t.text.equals("[") || t.text.equals("~") || t.text.equals("!")
                    || t.text.equals("+") || t.text.equals("-") || t.text.equals(":") || t.text.equals("@");
        }
        return false;
    }

    private Ast.Expr parseMatrix() {
        Token open = advance(); // [
        List<List<Ast.Expr>> rows = new ArrayList<>();
        List<Ast.Expr> row = new ArrayList<>();
        matrixDepth++;
        try {
            while (true) {
                while (peek().type == Token.Type.NL) advance();
                Token t = peek();
                if (isOp(t, "]")) { advance(); break; }
                if (isOp(t, ";")) { advance(); rows.add(row); row = new ArrayList<>(); continue; }
                if (t.type == Token.Type.EOF) throw new OctaveError("Syntaxfehler: Matrix nicht geschlossen", open.line);
                Ast.Expr e = parseExpr();
                row.add(e);
                t = peek();
                if (isOp(t, "]")) { advance(); break; }
                if (isOp(t, ",")) { advance(); continue; }
                if (isOp(t, ";")) { advance(); rows.add(row); row = new ArrayList<>(); continue; }
                if (t.type == Token.Type.NL) { advance(); rows.add(row); row = new ArrayList<>(); continue; }
                if (t.spaceBefore && startsElement(t)) continue;
                throw new OctaveError("Syntaxfehler im Matrix-Literal bei '" + tokenText(t) + "'", t.line);
            }
        } finally {
            matrixDepth--;
        }
        if (!row.isEmpty()) rows.add(row);
        // leere Zeilen entfernen
        List<List<Ast.Expr>> cleaned = new ArrayList<>();
        for (List<Ast.Expr> r : rows) if (!r.isEmpty()) cleaned.add(r);
        return mk(new Ast.MatrixLit(cleaned), open.line);
    }

    private Ast.Expr parsePrimary() {
        Token t = peek();
        switch (t.type) {
            case NUM:
                advance();
                return mk(new Ast.NumLit(Value.scalar(t.num)), t.line);
            case IMAG:
                advance();
                return mk(new Ast.NumLit(Value.complex(0, t.num)), t.line);
            case STR:
                advance();
                return mk(new Ast.StrLit(t.text), t.line);
            case IDENT:
                advance();
                return mk(new Ast.Id(t.text), t.line);
            case KW:
                if (t.text.equals("end")) {
                    advance();
                    return mk(new Ast.EndExpr(), t.line);
                }
                throw new OctaveError("Syntaxfehler: unerwartetes Schluesselwort '" + t.text + "'", t.line);
            case OP:
                if (t.text.equals("(")) {
                    advance();
                    Ast.Expr e = parseExpr();
                    expectOp(")", "fehlt");
                    return e;
                }
                if (t.text.equals("[")) return parseMatrix();
                if (t.text.equals(":")) {
                    advance();
                    return mk(new Ast.AllExpr(), t.line);
                }
                if (t.text.equals("@")) {
                    advance();
                    if (peek().type == Token.Type.IDENT) {
                        Token n = advance();
                        return mk(new Ast.FuncHandle(n.text), t.line);
                    }
                    if (checkOp("(")) {
                        advance();
                        List<String> params = new ArrayList<>();
                        if (!checkOp(")")) {
                            while (true) {
                                params.add(expectIdent("als Parameter"));
                                if (acceptOp(",")) continue;
                                break;
                            }
                        }
                        expectOp(")", "in anonymem Funktionskopf");
                        Ast.Expr body = parseExpr();
                        return mk(new Ast.AnonFn(params, body), t.line);
                    }
                    throw err("nach '@' wird ein Funktionsname oder '(Parameter)' erwartet");
                }
                if (t.text.equals("{")) throw err("Cell-Arrays werden nicht unterstuetzt");
                throw err("unerwartetes Zeichen '" + t.text + "'");
            case EOF:
                throw err("unerwartetes Dateiende");
            default:
                throw err("unerwarteter Token '" + tokenText(t) + "'");
        }
    }

    private <T extends Ast.Expr> T mk(T e, int line) {
        e.line = line;
        return e;
    }

    private <T extends Ast.Stmt> T mk(T s, int line) {
        s.line = line;
        return s;
    }
}
