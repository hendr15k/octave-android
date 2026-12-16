package de.hendr15k.octave.engine;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.List;

public class EngineTest {
    private Interpreter it;
    private Interpreter.StringOutput out;

    private String run(String src) {
        out = new Interpreter.StringOutput();
        it = new Interpreter(out);
        it.run(src);
        return out.toString();
    }

    private Value v(String name) { return it.vars.get(name); }
    private double d(String name) { return v(name).scalarRe(); }
    private double d(String name, int i) { return v(name).re[i]; }

    private void assertClose(double exp, double act, double tol) {
        assertEquals(exp, act, tol);
    }

    @Test public void arithmeticAndPrecedence() {
        run("x = 3 + 4*5;\ny = 2^3^2;\nz = -2^2;\nw = 10 / 4;\n");
        assertEquals(23, d("x"), 0);
        assertEquals(512, d("y"), 0);
        assertEquals(-4, d("z"), 0);
        assertEquals(2.5, d("w"), 0);
    }

    @Test public void scalarOutputFormatting() {
        String s = run("x = 5\ny = 0.5\n");
        assertEquals("x = 5\ny = 0.5000\n", s);
    }

    @Test public void matricesAndConcatenation() {
        run("A = [1 2; 3 4];\nB = [A, [5; 6]];\nC = [[1 2] [3 4]];\nD = [1 -2 3];\n");
        Value B = v("B");
        assertEquals(2, B.rows);
        assertEquals(3, B.cols);
        assertEquals(5, B.reAt(0, 2), 0);
        assertEquals(6, B.reAt(1, 2), 0);
        assertEquals(4, v("C").cols);
        assertEquals(-2, v("D").re[1], 0);
        assertEquals(3, v("D").cols);
    }

    @Test public void matrixMultiplicationAndTranspose() {
        run("A = [1 2; 3 4];\nB = A * A';\nC = A';\n");
        // B = [5 11; 11 25]
        Value B = v("B");
        assertEquals(5, B.reAt(0, 0), 1e-12);
        assertEquals(11, B.reAt(0, 1), 1e-12);
        assertEquals(25, B.reAt(1, 1), 1e-12);
        assertEquals(2, v("C").rows);
        assertEquals(3, v("C").reAt(0, 1), 0);
        assertEquals(2, v("C").reAt(1, 0), 0);
    }

    @Test public void transposeConjugates() {
        run("z = [1+2i 3-1i];\na = z';\nb = z.';\n");
        assertEquals(-2, v("a").im[0], 0);
        assertEquals(2, v("b").im[0], 0);
    }

    @Test public void solvingLinearSystem() {
        run("A = [4 -2 1; -2 4 -2; 1 -2 4];\nb = [11; -16; 17];\nx = A \\ b;\n");
        assertEquals(1, d("x", 0), 1e-10);
        assertEquals(-2, d("x", 1), 1e-10);
        assertEquals(3, d("x", 2), 1e-10);
        run("A = [1 2; 3 4];\ny = [5; 11];\nx = A \\ y;\ninvA = inv(A);\nid = invA * A;\n");
        assertEquals(1, d("x", 0), 1e-10);
        assertEquals(2, d("x", 1), 1e-10);
        assertEquals(1, d("id", 0), 1e-10);
        assertEquals(0, d("id", 1), 1e-10);
    }

    @Test public void determinantAndRank() {
        run("A = [4 -2 1; -2 4 -2; 1 -2 4];\nd = det(A);\nr = rank(A);\nB = [1 2; 2 4];\nd2 = det(B);\nr2 = rank(B);\n");
        assertEquals(36, d("d"), 1e-9);
        assertEquals(3, d("r"), 0);
        assertEquals(0, d("d2"), 1e-9);
        assertEquals(1, d("r2"), 0);
    }

    @Test public void singularMatrixErrors() {
        try {
            run("A = [1 2; 2 4];\nx = A \\ [1; 2];\n");
            fail("singulaere Matrix muss einen Fehler werfen");
        } catch (OctaveError e) {
            assertTrue(e.getMessage().contains("singulaer"));
        }
    }

    @Test public void complexArithmetic() {
        run("z = 3 + 4i;\na = abs(z);\nw = z^2;\nc = conj(z);\ns = sqrt(-4);\ne = exp(1i * pi);\n");
        assertEquals(5, d("a"), 1e-12);
        assertEquals(-7, d("w"), 1e-12);
        assertEquals(24, v("w").scalarIm(), 1e-12);
        assertEquals(-4, v("c").scalarIm(), 0);
        assertEquals(2, v("s").scalarIm(), 1e-12);
        assertEquals(-1, d("e"), 1e-12);
        assertEquals(0, v("e").scalarIm(), 1e-10);
    }

    @Test public void complexTrigAndLog() {
        run("a = asin(0.5);\nb = atan(1);\nc = log(-1);\nd = sin(1i);\n");
        assertEquals(Math.PI / 6, d("a"), 1e-10);
        assertEquals(Math.PI / 4, d("b"), 1e-10);
        assertEquals(0, d("c"), 1e-12);
        assertEquals(Math.PI, v("c").scalarIm(), 1e-12);
        assertEquals(0, d("d"), 1e-12);
        assertEquals(Math.sinh(1), v("d").scalarIm(), 1e-12);
    }

    @Test public void complexMatrixOperations() {
        run("A = [1+2i 3; 4 5-1i];\nB = inv(A);\nC = A * B;\nD = det(A);\n");
        assertEquals(1, d("C", 0), 1e-10);
        assertEquals(0, d("C", 1), 1e-10);
        assertEquals(0, d("C", 2), 1e-10);
        assertEquals(1, d("C", 3), 1e-10);
        assertEquals(-5, d("D"), 1e-10);
        assertEquals(9, v("D").scalarIm(), 1e-10);
    }

    @Test public void functionsRecursion() {
        String s = run("function r = fak(n)\n  if n <= 1\n    r = 1;\n  else\n    r = n * fak(n - 1);\n  end\nend\nr = fak(5);\n");
        assertEquals(120, d("r"), 0);
    }

    @Test public void multipleReturns() {
        run("function [s, p] = sp(a, b)\n  s = a + b;\n  p = a * b;\nend\n[s, p] = sp(3, 4);\n");
        assertEquals(7, d("s"), 0);
        assertEquals(12, d("p"), 0);
    }

    @Test public void narginInsideFunction() {
        run("function y = cnt(a, b)\n  y = nargin;\nend\ny = cnt(1, 2);\n");
        assertEquals(2, d("y"), 0);
    }

    @Test public void forLoopsAndBreakContinue() {
        run("s = 0;\nfor k = 1:10\n  if k == 8\n    break;\n  end\n  if mod(k, 2) == 0\n    continue;\n  end\n  s = s + k;\nend\n");
        assertEquals(1 + 3 + 5 + 7, d("s"), 0);
    }

    @Test public void forOverMatrixColumns() {
        run("A = [1 2; 3 4];\ncols = 0;\nsums = 0;\nfor c = A\n  cols = cols + 1;\n  sums = sums + c(1);\nend\n");
        assertEquals(2, d("cols"), 0);
        assertEquals(3, d("sums"), 0);
    }

    @Test public void whileAndDoUntil() {
        run("k = 0;\nwhile k < 5\n  k = k + 1;\nend\nm = 0;\ndo\n  m = m + 2;\nuntil m >= 6\n");
        assertEquals(5, d("k"), 0);
        assertEquals(6, d("m"), 0);
    }

    @Test public void ifAllElementsSemantics() {
        run("a = 0;\nif [1 0]\n  a = 1;\nend\nb = 0;\nif [1 2]\n  b = 1;\nend\nc = 0;\nif []\n  c = 1;\nend\n");
        assertEquals(0, d("a"), 0);
        assertEquals(1, d("b"), 0);
        assertEquals(0, d("c"), 0);
    }

    @Test public void logicOperators() {
        run("a = true && false;\nb = true || error('darf nicht laufen');\nc = ~[1 0 2];\nd = [1 2 3] == [1 5 3];\ne = 3 > 2 & 1 < 2;\n");
        assertEquals(0, d("a"), 0);
        assertEquals(1, d("b"), 0);
        assertEquals(0, d("c", 0), 0);
        assertEquals(1, d("c", 1), 0);
        assertEquals(0, d("d", 1), 0);
        assertEquals(1, d("e"), 0);
    }

    @Test public void switchStatement() {
        run("x = 2;\nr = '';\nswitch x\n  case 1\n    r = 'eins';\n  case 2\n    r = 'zwei';\n  otherwise\n    r = 'sonst';\nend\n");
        assertEquals("zwei", v("r").text);
    }

    @Test public void tryCatch() {
        run("msg = '';\ntry\n  error('kaputt %d', 7);\ncatch err\n  msg = err;\nend\n");
        assertEquals("kaputt 7", v("msg").text);
    }

    @Test public void indexingRead() {
        run("v = [10 20 30 40];\na = v(2);\nb = v(end);\nc = v(1:2:end);\nd = v(v > 15);\nM = [1 2 3; 4 5 6];\ne = M(2, 3);\nf = M(:, 2);\ng = M(:);\nh = M(end);\n");
        assertEquals(20, d("a"), 0);
        assertEquals(40, d("b"), 0);
        assertEquals(2, v("c").cols);
        assertEquals(30, d("c", 1), 0);
        assertEquals(3, v("d").numel());
        assertEquals(20, d("d", 0), 0);
        assertEquals(6, d("e"), 0);
        assertEquals(2, v("f").rows);
        assertEquals(5, d("f", 1), 0);
        assertEquals(6, v("g").numel());
        assertEquals(6, v("g").rows);
        assertEquals(3, v("g").re[4], 0);
        assertEquals(6, d("h"), 0);
    }

    @Test public void indexingAssignmentAndGrowth() {
        run("v = [10 20 30 40];\nv(2) = 99;\nv(6) = 7;\nA = zeros(2, 2);\nA(3, 3) = 5;\nM = [1 2; 3 4];\nM(:, 2) = [7; 8];\n");
        assertEquals(99, d("v", 1), 0);
        assertEquals(6, v("v").cols);
        assertEquals(7, d("v", 5), 0);
        assertEquals(0, d("v", 4), 0);
        Value A = v("A");
        assertEquals(3, A.rows);
        assertEquals(3, A.cols);
        assertEquals(5, A.reAt(2, 2), 0);
        assertEquals(0, A.reAt(0, 1), 0);
        assertEquals(3, d("M", 1), 0);
        assertEquals(7, d("M", 2), 0);
        assertEquals(8, d("M", 3), 0);
    }

    @Test public void deletion() {
        run("v = 1:5;\nv([2 4]) = [];\nA = [1 2; 3 4; 5 6];\nA(2, :) = [];\nB = [1 2 3; 4 5 6];\nB(:, 2) = [];\n");
        assertEquals(3, v("v").numel());
        assertEquals(1, d("v", 0), 0);
        assertEquals(3, d("v", 1), 0);
        assertEquals(2, v("A").rows);
        assertEquals(5, v("A").reAt(1, 0), 0);
        assertEquals(2, v("B").cols);
        assertEquals(3, v("B").reAt(0, 1), 0);
    }

    @Test public void newVariableByIndexAssignment() {
        run("clear x;\nx(3) = 5;\n");
        assertEquals(3, v("x").cols);
        assertEquals(5, d("x", 2), 0);
        assertEquals(0, d("x", 0), 0);
    }

    @Test public void anonymousFunctions() {
        run("f = @(x) x.^2 + 1;\na = f(3);\nb = f([1 2 3]);\n");
        assertEquals(10, d("a"), 0);
        assertEquals(2, d("b", 0), 0);
        assertEquals(5, d("b", 1), 0);
        assertEquals(10, d("b", 2), 0);
    }

    @Test public void anonymousFunctionCapturesVariable() {
        run("k = 5;\nf = @(x) x + k;\nk = 100;\ny = f(1);\n");
        assertEquals(6, d("y"), 1e-12);
    }

    @Test public void functionHandles() {
        run("f = @sin;\na = f(0);\n");
        assertEquals(0, d("a"), 0);
    }

    @Test public void num2strAndSprintf() {
        run("a = num2str(pi);\nb = num2str(5);\nc = mat2str([1 2; 3 4]);\nd = sprintf('%d,', [1 2 3]);\ne = sprintf('%s = %.2f', 'pi', pi);\nf = str2double('2.5');\ng = num2str(42, '%04d');\n");
        assertEquals("3.1416", v("a").text);
        assertEquals("5", v("b").text);
        assertEquals("[1 2; 3 4]", v("c").text);
        assertEquals("1,2,3,", v("d").text);
        assertEquals("pi = 3.14", v("e").text);
        assertEquals(2.5, d("f"), 0);
        assertEquals("0042", v("g").text);
    }

    @Test public void printfGMatchesC() {
        run("a = sprintf('%g', 68);\nb = sprintf('%g', 25);\nc = sprintf('%g', 3.14159265);\nd = sprintf('%g', 0.000012345);\ne = sprintf('%.3g', 1234);\nf = sprintf('%8.2g', 3.14159);\ng = sprintf('%g', 0);\n");
        assertEquals("68", v("a").text);
        assertEquals("25", v("b").text);
        assertEquals("3.14159", v("c").text);
        assertEquals("1.2345e-05", v("d").text);
        assertEquals("1.23e+03", v("e").text);
        assertEquals("     3.1", v("f").text);
        assertEquals("0", v("g").text);
    }

    @Test public void fprintfToConsole() {
        String s = run("fprintf('%s = %.2f\\n', 'Wert', pi);\nprintf('%d!\\n', 5);\n");
        assertEquals("Wert = 3.14\n5!\n", s);
    }

    @Test public void dispOutput() {
        String s = run("disp('Hallo');\ndisp(42);\n");
        assertEquals("Hallo\n42\n", s);
    }

    @Test public void stringFunctions() {
        run("a = strrep('aXbXc', 'X', '-');\nb = strcmp('abc', 'abc');\nc = strcmp('abc', 'abd');\nd = strfind('abcabc', 'bc');\ne = upper('hallo');\nf = lower('WELT');\ng = strtrim('  hi  ');\nh = ['ab' 'cd'];\nk = strcat('a', 'b', 'c');\n");
        assertEquals("a-b-c", v("a").text);
        assertEquals(1, d("b"), 0);
        assertEquals(0, d("c"), 0);
        assertEquals(2, v("d").numel());
        assertEquals(2, d("d", 0), 0);
        assertEquals(5, d("d", 1), 0);
        assertEquals("HALLO", v("e").text);
        assertEquals("welt", v("f").text);
        assertEquals("hi", v("g").text);
        assertEquals("abcd", v("h").text);
        assertEquals("abc", v("k").text);
    }

    @Test public void charIndexingAndDouble() {
        run("s = 'Rhein';\na = s(1);\nb = s(end-1:end);\nc = double('AB');\nd = char([72 105]);\n");
        assertEquals("R", v("a").text);
        assertEquals("in", v("b").text);
        assertEquals(65, d("c", 0), 0);
        assertEquals(66, d("c", 1), 0);
        assertEquals("Hi", v("d").text);
    }

    @Test public void reductions() {
        run("v = [1 2 3 4 5];\na = sum(v);\nb = prod(v);\nc = mean(v);\nd = median(v);\ne = max(v);\nf = min(v);\n[g, gi] = max(v);\n[h, hi] = min(v);\ns = std([2 4 4 4 5 5 7 9]);\nk = var([1 2 3 4 5]);\nanyR = any([0 0 1]);\nallR = all([1 1 0]);\n");
        assertEquals(15, d("a"), 0);
        assertEquals(120, d("b"), 0);
        assertEquals(3, d("c"), 0);
        assertEquals(3, d("d"), 0);
        assertEquals(5, d("e"), 0);
        assertEquals(1, d("f"), 0);
        assertEquals(5, d("g"), 0);
        assertEquals(5, d("gi"), 0);
        assertEquals(1, d("hi"), 0);
        assertEquals(32.0 / 7.0, d("s") * d("s"), 1e-9);
        assertEquals(2.5, d("k"), 0);
        assertEquals(1, d("anyR"), 0);
        assertEquals(0, d("allR"), 0);
    }

    @Test public void matrixReductions() {
        run("M = [1 2; 3 4];\na = sum(M);\nb = sum(M, 2);\nc = sum(M(:));\nd = mean(M, 2);\n");
        assertEquals(4, d("a", 0), 0);
        assertEquals(6, d("a", 1), 0);
        assertEquals(3, d("b", 0), 0);
        assertEquals(7, d("b", 1), 0);
        assertEquals(10, d("c"), 0);
        assertEquals(1.5, d("d", 0), 0);
        assertEquals(3.5, d("d", 1), 0);
    }

    @Test public void cumulativeAndDiff() {
        run("a = cumsum([1 2 3 4]);\nb = cumprod([1 2 3]);\nc = diff([1 4 9 16]);\n");
        assertEquals(10, v("a").re[3], 0);
        assertEquals(6, v("b").re[2], 0);
        assertEquals(3, v("c").numel());
        assertEquals(7, v("c").re[2], 0);
    }

    @Test public void sortAndFind() {
        run("a = sort([3 1 2]);\n[b, i] = sort([30 10 20], 'descend');\nc = find([0 1 0 1]);\n[r, col] = find([0 1; 1 0]);\n");
        assertEquals(1, d("a", 0), 0);
        assertEquals(3, d("a", 2), 0);
        assertEquals(30, d("b", 0), 0);
        assertEquals(1, d("i", 0), 0);
        assertEquals(2, v("c").numel());
        assertEquals(2, d("c", 0), 0);
        assertEquals(2, v("r").numel());
        assertEquals(2, d("r", 0), 0);
        assertEquals(1, d("col", 0), 0);
        assertEquals(1, d("r", 1), 0);
        assertEquals(2, d("col", 1), 0);
    }

    @Test public void constructors() {
        run("z = zeros(2, 3);\no = ones(2, 2);\nI = eye(3);\nL = linspace(0, 1, 5);\nG = logspace(0, 2, 3);\nR = rand(2, 3);\n");
        assertEquals(2, v("z").rows);
        assertEquals(3, v("z").cols);
        assertEquals(1, d("o", 3), 0);
        assertEquals(1, d("I", 4), 0);
        assertEquals(0, d("I", 1), 0);
        assertEquals(0.25, d("L", 1), 1e-12);
        assertEquals(10, d("G", 1), 1e-12);
        assertEquals(100, d("G", 2), 1e-12);
        assertEquals(6, v("R").numel());
        int sz = v("R").numel();
        boolean nonZero = false;
        for (int i = 0; i < sz; i++) if (v("R").re[i] != 0) nonZero = true;
        assertTrue(nonZero);
    }

    @Test public void reshapeRepmatDiag() {
        run("A = reshape(1:6, 2, 3);\nB = reshape(1:6, [], 3);\nC = repmat([1 2], 2, 2);\nD = diag([1 2 3]);\ne = diag([1 2; 3 4]);\nE = triu([1 2; 3 4]);\nF = tril([1 2; 3 4]);\n");
        assertEquals(2, v("A").rows);
        assertEquals(3, v("A").cols);
        assertEquals(4, v("A").reAt(1, 1), 0);
        assertEquals(2, v("B").rows);
        assertEquals(2, v("C").rows);
        assertEquals(4, v("C").cols);
        assertEquals(2, v("C").reAt(0, 1), 0);
        assertEquals(1, d("C", 1), 0);
        assertEquals(3, v("D").rows);
        assertEquals(2, d("D", 4), 0);
        assertEquals(1, v("e").numel() == 2 ? 1 : 0, 0);
        assertEquals(4, d("e", 1), 0);
        assertEquals(0, v("E").reAt(1, 0), 0);
        assertEquals(3, v("F").reAt(1, 0), 0);
    }

    @Test public void flipRotateCat() {
        run("a = fliplr([1 2 3]);\nb = flipud([1; 2; 3]);\nc = rot90([1 2; 3 4]);\nd = cat(1, [1 2], [3 4]);\ne = [horzcat([1 2], [3])];\nF = [1 2] * 2;\nG = 2 * [1 2];\n");
        assertEquals(3, d("a", 0), 0);
        assertEquals(3, d("b", 0), 0);
        assertEquals(2, v("c").reAt(0, 0), 0);
        assertEquals(4, v("c").reAt(0, 1), 0);
        assertEquals(2, v("d").rows);
        assertEquals(3, v("d").reAt(1, 0), 0);
        assertEquals(3, v("e").cols);
        assertEquals(4, d("F", 1), 0);
        assertEquals(2, d("G", 0), 0);
    }

    @Test public void normDotCross() {
        run("a = norm([3 4]);\nb = dot([1 2 3], [4 5 6]);\nc = cross([1 0 0], [0 1 0]);\nd = norm([1 2; 3 4], 'fro');\n");
        assertEquals(5, d("a"), 1e-12);
        assertEquals(32, d("b"), 1e-12);
        assertEquals(1, d("c", 2), 1e-12);
        assertEquals(Math.sqrt(30), d("d"), 1e-12);
    }

    @Test public void sizeAndPredicates() {
        run("M = zeros(2, 3);\n[s1, s2] = size(M);\nn = length([1 2 3 4]);\nk = numel(M);\ne = isempty([]);\nsc = isscalar(5);\nvc = isvector([1 2 3]);\nch = ischar('abc');\nnm = isnumeric([1 2]);\n");
        assertEquals(2, d("s1"), 0);
        assertEquals(3, d("s2"), 0);
        assertEquals(4, d("n"), 0);
        assertEquals(6, d("k"), 0);
        assertEquals(1, d("e"), 0);
        assertEquals(1, d("sc"), 0);
        assertEquals(1, d("vc"), 0);
        assertEquals(1, d("ch"), 0);
        assertEquals(1, d("nm"), 0);
    }

    @Test public void eigSymmetric() {
        run("A = [2 1; 1 2];\n[V, D] = eig(A);\ne = eig(A);\nB = V * D * V';\n");
        assertEquals(1, d("e", 0), 1e-10);
        assertEquals(3, d("e", 1), 1e-10);
        assertEquals(2, d("B", 0), 1e-10);
        assertEquals(1, d("B", 1), 1e-10);
        assertEquals(1, d("B", 2), 1e-10);
        assertEquals(2, d("B", 3), 1e-10);
    }

    @Test public void eigNonSymmetricErrors() {
        try {
            run("A = [1 2; 3 4];\ne = eig(A);\n");
            fail("nicht-symmetrische Matrix muss abgelehnt werden");
        } catch (OctaveError e) {
            assertTrue(e.getMessage().contains("symmetrisch"));
        }
    }

    @Test public void fftRoundTrip() {
        run("x = [1 2 3 4];\nX = fft(x);\ny = ifft(X);\nz = fft([1 0 -1 0]);\n");
        assertEquals(10, d("X", 0), 1e-10);
        assertEquals(-2, d("X", 1), 1e-10);
        assertEquals(2, v("X").im[1], 1e-10);
        assertEquals(0, v("X").im[2], 1e-9);
        for (int i = 0; i < 4; i++) {
            assertEquals(i + 1, d("y", i), 1e-10);
            assertEquals(0, v("y").im[i], 1e-10);
        }
        assertEquals(0, d("z", 2), 1e-10);
        assertEquals(0, d("z", 2) + v("z").re[2], 1e-10);
    }

    @Test public void fftCosine() {
        run("N = 64;\nn = 0:N-1;\nx = cos(2*pi*3*n/N);\nX = fft(x);\nm = max(abs(X));\n");
        assertEquals(32, d("m"), 1e-9);
        assertEquals(0, v("X").im[3], 1e-8);
        assertEquals(32, v("X").re[3], 1e-8);
    }

    @Test public void rootsAndPolyval() {
        run("r = roots([1 0 -1]);\np = polyval([1 2 1], 3);\nq = polyval([1 0 4], 2i);\n");
        assertEquals(2, v("r").numel());
        // Wurzeln von x^2-1 sind 1 und -1 (Reihenfolge egal)
        double r0 = d("r", 0), r1 = d("r", 1);
        assertTrue((Math.abs(r0 - 1) < 1e-9 && Math.abs(r1 + 1) < 1e-9) || (Math.abs(r0 + 1) < 1e-9 && Math.abs(r1 - 1) < 1e-9));
        assertEquals(16, d("p"), 0);
        assertEquals(0, d("q"), 1e-9);
    }

    @Test public void fftShiftedRootsOrder() {
        run("r = roots([1 0 1]);\n");
        double im0 = Math.abs(v("r").im[0]), im1 = Math.abs(v("r").im[1]);
        assertEquals(1, Math.max(im0, im1), 1e-9);
        assertEquals(1, Math.min(im0, im1), 1e-9);
    }

    @Test public void convOfVectors() {
        run("c = conv([1 2], [1 1]);\n");
        assertEquals(3, v("c").numel());
        assertEquals(1, d("c", 0), 0);
        assertEquals(3, d("c", 1), 0);
        assertEquals(2, d("c", 2), 0);
    }

    @Test public void rangeBasics() {
        run("a = 1:5;\nb = 0:0.5:2;\nc = 5:-1:1;\nd = 5:1;\nn = numel(a);\n");
        assertEquals(5, v("a").cols);
        assertEquals(0.5, d("b", 1), 1e-12);
        assertEquals(5, v("c").numel());
        assertEquals(5, d("c", 0), 0);
        assertEquals(1, d("c", 4), 0);
        assertEquals(0, v("d").numel());
    }

    @Test public void matrixPower() {
        run("A = [1 1; 1 0];\nb = A^5;\nc = A^0;\nd = A^-1;\n");
        assertEquals(8, d("b", 0), 1e-12);
        assertEquals(5, d("b", 1), 1e-12);
        assertEquals(1, d("c", 0), 0);
        assertEquals(0, d("d", 0), 1e-10);
        assertEquals(1, d("d", 1), 1e-10);
        assertEquals(1, d("d", 2), 1e-10);
        assertEquals(-1, d("d", 3), 1e-10);
    }

    @Test public void elementwiseBroadcast() {
        run("A = [1 2; 3 4];\nb = A + 10;\nc = A .* [10 20];\nd = [1; 2] .* [10 20];\ne = A ./ 2;\nf = 2 .^ [1 2 3];\ng = [1 2 3] .^ 2;\n");
        assertEquals(11, d("b", 0), 0);
        assertEquals(14, d("b", 3), 0);
        assertEquals(10, d("c", 0), 0);
        assertEquals(30, d("c", 1), 0);
        assertEquals(40, d("c", 2), 0);
        assertEquals(20, d("d", 1), 0);
        assertEquals(0.5, d("e", 0), 0);
        assertEquals(1.5, d("e", 1), 0);
        assertEquals(2, d("f", 0), 0);
        assertEquals(8, d("f", 2), 0);
        assertEquals(9, d("g", 2), 0);
    }

    @Test public void modRemAtan2() {
        run("a = mod(10, 3);\nb = mod(-1, 3);\nc = rem(-1, 3);\nd = atan2(1, 1);\ne = hypot(3, 4);\nf = floor(-0.5);\ng = fix(-0.5);\nh = round(2.5);\n");
        assertEquals(1, d("a"), 0);
        assertEquals(2, d("b"), 0);
        assertEquals(-1, d("c"), 0);
        assertEquals(Math.PI / 4, d("d"), 1e-12);
        assertEquals(5, d("e"), 1e-12);
        assertEquals(-1, d("f"), 0);
        assertEquals(0, d("g"), 0);
        assertEquals(2, d("h"), 0);
    }

    @Test public void commandSyntaxAndFormat() {
        String s = run("format long\nx = pi\nformat short\ny = pi\n");
        assertTrue(s.contains("3.141592653589793"));
        assertTrue(s.contains("y = 3.1416"));
        run("grid on; hold on;\n");
        it.plot.hashCode();
    }

    @Test public void commentsAndContinuation() {
        run("% Kommentar\nx = 1 + ...\n    2;\n# anderer Kommentar\ny = 3;\n%{\nblock\n%}\n");
        assertEquals(3, d("x"), 0);
        assertEquals(3, d("y"), 0);
    }

    @Test public void plotCapture() {
        run("x = linspace(0, 1, 11);\nplot(x, x.^2, 'r--');\nhold on;\nplot(x, x, 'bo');\ngrid on;\ntitle('Test');\nxlabel('X');\nylabel('Y');\nlegend('quadrat', 'linear');\n");
        PlotSpec ps = it.plot;
        assertEquals(2, ps.series.size());
        assertEquals("--", ps.series.get(0).style);
        assertEquals(0, ps.series.get(0).color);
        assertEquals("o", ps.series.get(1).marker);
        assertEquals(2, ps.series.get(1).color);
        assertTrue(ps.grid);
        assertTrue(ps.hold);
        assertEquals("Test", ps.title);
        assertEquals("X", ps.xlabel);
        assertEquals("Y", ps.ylabel);
        assertEquals("quadrat", ps.legend.get(0));
        assertEquals(11, ps.series.get(0).x.length);
        assertEquals(1.0, ps.series.get(0).y[10], 1e-12);
    }

    @Test public void plotWithoutHoldReplaces() {
        run("plot([1 2 3]);\nplot([4 5 6]);\n");
        assertEquals(1, it.plot.series.size());
        assertEquals(4, it.plot.series.get(0).y[0], 0);
    }

    @Test public void plotMatrixColumns() {
        run("Y = [1 2; 3 4; 5 6];\nplot(Y);\n");
        assertEquals(2, it.plot.series.size());
        assertEquals(3, it.plot.series.get(1).y.length);
        assertEquals(6, it.plot.series.get(1).y[2], 0);
    }

    @Test public void semilogyFlags() {
        run("semilogy(1:10, 10.^(1:10));\n");
        assertTrue(it.plot.ylog);
        assertFalse(it.plot.xlog);
    }

    @Test public void parseErrorsHaveLine() {
        try {
            run("x = 1;\ny = [1 2;\nz = 4;\n");
            fail("unvollstaendige Matrix muss Fehler werfen");
        } catch (OctaveError e) {
            assertTrue(e.line >= 2);
        }
    }

    @Test public void undefinedVariableError() {
        try {
            run("a = 1;\nb = foo + 1;\n");
            fail("undefinierte Variable muss Fehler werfen");
        } catch (OctaveError e) {
            assertTrue(e.getMessage().contains("foo"));
            assertEquals(2, e.line);
        }
    }

    @Test public void errorStopsExecution() {
        try {
            run("x = 1;\nerror('Stop');\nx = 2;\n");
            fail("error() muss abbrechen");
        } catch (OctaveError e) {
            assertEquals(1, d("x"), 0);
        }
    }

    @Test public void clearRemovesVariables() {
        run("a = 1;\nb = 2;\nclear a;\n");
        assertFalse(it.vars.containsKey("a"));
        assertTrue(it.vars.containsKey("b"));
        run("a = 1;\nclear;\n");
        assertTrue(it.vars.isEmpty());
    }

    @Test public void whoListsVariables() {
        String s = run("alpha = 1; beta = 2;\nwho\n");
        assertTrue(s.contains("alpha"));
        assertTrue(s.contains("beta"));
    }

    @Test public void existChecks() {
        run("a = 1;\nfunction y = myf(x)\n  y = x;\nend\ne1 = exist('a');\ne2 = exist('myf');\ne3 = exist('sin');\ne4 = exist('gibtsnicht');\n");
        assertEquals(1, d("e1"), 0);
        assertEquals(2, d("e2"), 0);
        assertEquals(5, d("e3"), 0);
        assertEquals(0, d("e4"), 0);
    }

    @Test public void silentAssignments() {
        String s = run("a = 1;\nb = 2; c = 3;\nd = 4\n");
        assertFalse(s.contains("a = 1"));
        assertTrue(s.contains("d = 4"));
    }

    @Test public void multipleStatementsOnLine() {
        run("a = 1, b = 2; c = 3;\n");
        assertEquals(1, d("a"), 0);
        assertEquals(2, d("b"), 0);
        assertEquals(3, d("c"), 0);
    }

    @Test public void doubleQuotedStringsProcessEscapes() {
        run("a = \"a\\nb\";\nb = 'a\\nb';\n");
        assertEquals(3, v("a").text.length());
        assertEquals(4, v("b").text.length());
    }

    @Test public void clampCancel() {
        out = new Interpreter.StringOutput();
        it = new Interpreter(out);
        it.cancel();
        try {
            it.run("while true\nend\n");
            fail("Abbruch muss Fehler werfen");
        } catch (OctaveError e) {
            assertTrue(e.getMessage().contains("Abbruch"));
        }
    }

    @Test public void longOutputNoLoopForNullaryFunctions() {
        String s = run("x = 5\n");
        assertEquals("x = 5\n", s);
    }

    @Test public void sprintfVectorArgs() {
        run("s = sprintf('%d ', [1 2 3]);\nt = sprintf('%.1f;', [1.26 2.34]);\n");
        assertEquals("1 2 3 ", v("s").text);
        assertEquals("1.3;2.3;", v("t").text);
    }

    @Test public void str2numEvaluates() {
        run("x = str2num('3 + 4 * 2');\ny = str2num('[1 2 3]');\n");
        assertEquals(11, d("x"), 0);
        assertEquals(3, v("y").numel());
    }

    @Test public void ctransposeAndHermitian() {
        run("A = [1 2i; 3 4];\nB = A';\nC = A.';\n");
        assertEquals(-2, v("B").imAt(1, 0), 0);
        assertEquals(2, v("C").imAt(1, 0), 0);
    }

    @Test public void matrixDivisionBothWays() {
        run("A = [1 2; 3 4];\nb = [5; 11];\nx = A \\ b;\nc = [5 11] / A';\n");
        assertEquals(1, d("x", 0), 1e-10);
        assertEquals(2, d("x", 1), 1e-10);
        assertClose(1, d("c", 0), 1e-10);
        assertClose(2, d("c", 1), 1e-10);
    }

    @Test public void noOutputForVoidCalls() {
        String s = run("x = 1:5;\nplot(x, x);\ngrid on;\n");
        assertEquals("", s);
    }

    @Test public void ticTocWorks() {
        String s = run("tic;\ntoc;\n");
        assertTrue(s.contains("Elapsed time"));
    }

    @Test public void zerosOnesAcceptVectorDims() {
        run("A = zeros([2 3]);\nB = ones(4);\n");
        assertEquals(2, v("A").rows);
        assertEquals(3, v("A").cols);
        assertEquals(16, v("B").numel());
    }

    @Test public void emptyMatrixLiteral() {
        run("A = [];\nB = isempty(A);\nC = sum(A);\n");
        assertEquals(1, d("B"), 0);
        assertEquals(0, v("A").numel());
    }

    @Test public void endKeywordInFunctionFile() {
        String s = run("function y = dbl(x)\n  y = 2*x;\nend\nr = dbl(21);\n");
        assertEquals(42, d("r"), 0);
        assertEquals("", s);
    }

    @Test public void functionsWithoutExplicitEnd() {
        run("function y = trip(x)\n  y = 3*x;\n");
        assertTrue(it.functions.containsKey("trip"));
    }
}
