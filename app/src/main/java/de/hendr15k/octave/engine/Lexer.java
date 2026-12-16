package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Zerlegt Octave-Quelltext in Tokens. */
public final class Lexer {
    private static final Set<String> KEYWORDS = new HashSet<>(Arrays.asList(
            "if", "elseif", "else", "end", "endif", "for", "endfor", "endparfor", "parfor",
            "while", "endwhile", "do", "until", "switch", "case", "otherwise", "endswitch",
            "function", "endfunction", "return", "break", "continue", "try", "catch",
            "end_try_catch", "unwind_protect", "end_unwind_protect", "global", "persistent"));

    private final String src;
    private int pos = 0;
    private int line = 1;
    private int lastEnd = 0;
    private Token prev = null;
    private final List<Token> out = new ArrayList<>();

    private Lexer(String src) {
        this.src = src;
    }

    public static List<Token> tokenize(String src) {
        Lexer lx = new Lexer(src);
        lx.run();
        return lx.out;
    }

    private boolean startsValue(Token t) {
        if (t == null) return false;
        switch (t.type) {
            case NUM:
            case IMAG:
            case IDENT:
            case STR:
                return true;
            case OP:
                return t.text.equals("'") || t.text.equals(".'");
            case KW:
                return t.text.equals("end");
            default:
                return false;
        }
    }

    private void emit(Token.Type type, String text, double num, int tokLine, int tokenStart) {
        boolean spaceBefore = tokenStart > lastEnd;
        // spaceAfter: unmittelbar nach dem Token folgt Whitespace oder Zeilenende
        boolean spaceAfter = pos < src.length() && Character.isWhitespace(src.charAt(pos));
        Token t = new Token(type, text, num, tokLine, spaceBefore, spaceAfter);
        out.add(t);
        lastEnd = pos;
        prev = t;
    }

    private void run() {
        int n = src.length();
        while (pos < n) {
            char c = src.charAt(pos);
            if (c == '\r') { pos++; continue; }
            if (c == ' ' || c == '\t') { pos++; continue; }
            if (c == '\n') {
                int start = pos;
                pos++;
                emit(Token.Type.NL, "\n", 0, line, start);
                line++;
                continue;
            }
            // Fortsetzungszeichen ...
            if (c == '.' && src.startsWith("...", pos)) {
                pos += 3;
                while (pos < n && src.charAt(pos) != '\n') pos++;
                if (pos < n) { pos++; line++; }
                // weitere Leerzeilen ueberspringen
                while (pos < n && (src.charAt(pos) == ' ' || src.charAt(pos) == '\t' || src.charAt(pos) == '\n')) {
                    if (src.charAt(pos) == '\n') line++;
                    pos++;
                }
                continue;
            }
            // Kommentare
            if (c == '%' || c == '#') {
                // Blockkommentar %{ ... %}
                if (c == '%' && src.startsWith("%{", pos) && restOfLineBlank(pos + 2)) {
                    pos += 2;
                    while (pos < n) {
                        int eol = src.indexOf('\n', pos);
                        if (eol < 0) eol = n;
                        String trimmed = src.substring(pos, eol).trim();
                        if (trimmed.startsWith("%}") || trimmed.startsWith("#}")) {
                            pos = Math.min(eol + 1, n);
                            if (eol < n) line++;
                            break;
                        }
                        pos = eol + 1;
                        if (eol < n) line++;
                    }
                    lastEnd = pos;
                    continue;
                }
                while (pos < n && src.charAt(pos) != '\n') pos++;
                lastEnd = pos; // Kommentar zaehlt nicht als Whitespace-Trenner im Sinne von spaceBefore
                // Aber naechstes Token soll trotzdem spaceBefore haben (Kommentar trennt)
                lastEnd = pos - 1;
                continue;
            }
            int tokLine = line;
            int start = pos;
            // Zahlen
            if (Character.isDigit(c) || (c == '.' && pos + 1 < n && Character.isDigit(src.charAt(pos + 1))
                    && !(prev != null && prev.type == Token.Type.OP && prev.text.equals(".")))) {
                if (prev != null && prev.type == Token.Type.OP && prev.text.equals(".") && c == '.') {
                    throw new OctaveError("Syntaxfehler bei '.'", line);
                }
                int begin = pos;
                while (pos < n && Character.isDigit(src.charAt(pos))) pos++;
                if (pos < n && src.charAt(pos) == '.') {
                    char nx = pos + 1 < n ? src.charAt(pos + 1) : '\0';
                    if (Character.isDigit(nx)) {
                        pos++;
                        while (pos < n && Character.isDigit(src.charAt(pos))) pos++;
                    } else if (nx != '.' && nx != '*' && nx != '/' && nx != '\\' && nx != '^' && nx != '\'') {
                        pos++;
                    }
                }
                if (pos < n && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                    int save = pos;
                    pos++;
                    if (pos < n && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) pos++;
                    int d0 = pos;
                    while (pos < n && Character.isDigit(src.charAt(pos))) pos++;
                    if (d0 == pos) pos = save;
                }
                String numText = src.substring(begin, pos);
                double val;
                try {
                    val = Double.parseDouble(numText);
                } catch (NumberFormatException e) {
                    throw new OctaveError("ungueltige Zahl '" + numText + "'", tokLine);
                }
                // Imaginaere Zahl wie 2i, 3.5j
                if (pos < n && (src.charAt(pos) == 'i' || src.charAt(pos) == 'j')
                        && (pos + 1 >= n || !isIdentChar(src.charAt(pos + 1)))) {
                    pos++;
                    emit(Token.Type.IMAG, numText, val, tokLine, start);
                } else {
                    emit(Token.Type.NUM, numText, val, tokLine, start);
                }
                continue;
            }
            // Bezeichner / Schluesselwoerter
            if (Character.isLetter(c) || c == '_') {
                int begin = pos;
                while (pos < n && isIdentChar(src.charAt(pos))) pos++;
                String word = src.substring(begin, pos);
                if (word.equals("end_try_catch") || word.equals("end_unwind_protect")
                        || word.equals("endif") || word.equals("endfor") || word.equals("endparfor")
                        || word.equals("endwhile") || word.equals("endswitch") || word.equals("endfunction")) {
                    emit(Token.Type.KW, "end", 0, tokLine, start);
                } else if (word.equals("parfor")) {
                    emit(Token.Type.KW, "for", 0, tokLine, start);
                } else if (KEYWORDS.contains(word)) {
                    emit(Token.Type.KW, word, 0, tokLine, start);
                } else {
                    emit(Token.Type.IDENT, word, 0, tokLine, start);
                }
                continue;
            }
            // Zeichenketten
            if (c == '\'' ) {
                boolean transpose = !spaceBeforeFor(start) && startsValue(prev) && prev.type != Token.Type.STR;
                if (transpose) {
                    pos++;
                    emit(Token.Type.OP, "'", 0, tokLine, start);
                    continue;
                }
                pos++;
                StringBuilder sb = new StringBuilder();
                boolean closed = false;
                while (pos < n) {
                    char ch = src.charAt(pos);
                    if (ch == '\n') throw new OctaveError("nicht abgeschlossene Zeichenkette", tokLine);
                    if (ch == '\'') {
                        if (pos + 1 < n && src.charAt(pos + 1) == '\'') {
                            sb.append('\'');
                            pos += 2;
                            continue;
                        }
                        pos++;
                        closed = true;
                        break;
                    }
                    sb.append(ch);
                    pos++;
                }
                if (!closed) throw new OctaveError("nicht abgeschlossene Zeichenkette", tokLine);
                emit(Token.Type.STR, sb.toString(), 0, tokLine, start);
                continue;
            }
            if (c == '"') {
                pos++;
                StringBuilder sb = new StringBuilder();
                boolean closed = false;
                while (pos < n) {
                    char ch = src.charAt(pos);
                    if (ch == '\n') throw new OctaveError("nicht abgeschlossene Zeichenkette", tokLine);
                    if (ch == '\\' && pos + 1 < n) {
                        char e = src.charAt(pos + 1);
                        switch (e) {
                            case 'n': sb.append('\n'); break;
                            case 't': sb.append('\t'); break;
                            case 'r': sb.append('\r'); break;
                            case '\\': sb.append('\\'); break;
                            case '"': sb.append('"'); break;
                            case '\'': sb.append('\''); break;
                            default: sb.append('\\').append(e); break;
                        }
                        pos += 2;
                        continue;
                    }
                    if (ch == '"') {
                        if (pos + 1 < n && src.charAt(pos + 1) == '"') {
                            sb.append('"');
                            pos += 2;
                            continue;
                        }
                        pos++;
                        closed = true;
                        break;
                    }
                    sb.append(ch);
                    pos++;
                }
                if (!closed) throw new OctaveError("nicht abgeschlossene Zeichenkette", tokLine);
                emit(Token.Type.STR, sb.toString(), 0, tokLine, start);
                continue;
            }
            // Operatoren
            String op = matchOperator();
            if (op != null) {
                pos += op.length();
                emit(Token.Type.OP, op, 0, tokLine, start);
                continue;
            }
            throw new OctaveError("unerwartetes Zeichen '" + c + "'", tokLine);
        }
        Token eof = new Token(Token.Type.EOF, "", 0, line, false, false);
        out.add(eof);
    }

    private boolean spaceBeforeFor(int tokenStart) {
        return tokenStart > lastEnd;
    }

    private boolean restOfLineBlank(int from) {
        for (int i = from; i < src.length(); i++) {
            char ch = src.charAt(i);
            if (ch == '\n') return true;
            if (ch != ' ' && ch != '\t' && ch != '\r') return false;
        }
        return true;
    }

    private static boolean isIdentChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private String matchOperator() {
        String[] multi = {".'", ".*", "./", ".\\", ".^", "==", "~=", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/="};
        for (String m : multi) {
            if (src.startsWith(m, pos)) return m;
        }
        char c = src.charAt(pos);
        if ("+-*/\\^.,;:()[]{}[=<>|&~!@'".indexOf(c) >= 0) return String.valueOf(c);
        return null;
    }
}
