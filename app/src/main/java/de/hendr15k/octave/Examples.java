package de.hendr15k.octave;

/** Mitgelieferte Beispielskripte (Dateiname, Quelltext). */
final class Examples {
    private Examples() {}

    static final String WELCOME =
            "% Willkommen bei Octave!\n" +
            "% Tippe einen Befehl und druecke Ausfuehren.\n" +
            "%\n" +
            "% Loese das lineare Gleichungssystem A*x = b:\n" +
            "A = [4 -2 1; -2 4 -2; 1 -2 4];\n" +
            "b = [11; -16; 17];\n" +
            "x = A \\ b\n" +
            "\n" +
            "% Mehr Beispiele findest du im Menue (ganz oben, drei Punkte).";

    static final String[][] ITEMS = {
            {"lineare_algebra.m",
                    "% Lineare Algebra: loesen, Determinante, Inverses\n" +
                    "A = [4 -2 1; -2 4 -2; 1 -2 4];\n" +
                    "b = [11; -16; 17];\n" +
                    "x = A \\ b;\n" +
                    "disp('Loesung:');\n" +
                    "disp(x);\n" +
                    "printf('det(A) = %.4f\\n', det(A));\n" +
                    "printf('Probe A*x:\\n');\n" +
                    "disp(A * x);\n" +
                    "C = inv(A);\n" +
                    "printf('C*A (Einheitsmatrix):\\n');\n" +
                    "disp(C * A);\n"},
            {"komplexe_zahlen.m",
                    "% Komplexe Zahlen\n" +
                    "z = 3 + 4i;\n" +
                    "printf('Betrag: %.4f\\n', abs(z));\n" +
                    "printf('Argument: %.4f rad\\n', angle(z));\n" +
                    "printf('Konjugierte: ');\n" +
                    "disp(conj(z));\n" +
                    "printf('z^2 = ');\n" +
                    "disp(z^2);\n" +
                    "printf('exp(i*pi) = ');\n" +
                    "disp(exp(1i * pi));\n" +
                    "w = roots([1 0 1]);\n" +
                    "printf('Wurzeln von x^2 + 1:\\n');\n" +
                    "disp(w);\n"},
            {"fft_sinussignal.m",
                    "% FFT eines gemischten Sinussignals\n" +
                    "fs = 1000;                 % Abtastfrequenz\n" +
                    "t = 0 : 1/fs : 1 - 1/fs;   % Zeitvektor\n" +
                    "x = sin(2*pi*50*t) + 0.5*sin(2*pi*120*t);\n" +
                    "X = fft(x);\n" +
                    "N = length(x);\n" +
                    "f = (0 : N-1) * (fs / N);\n" +
                    "plot(f(1:200), abs(X(1:200)));\n" +
                    "grid on;\n" +
                    "title('Amplitude-spektrum');\n" +
                    "xlabel('Frequenz / Hz');\n" +
                    "ylabel('|X(f)|');\n" +
                    "printf('Staerkste Frequenz: %.0f Hz\\n', f(find(abs(X) == max(abs(X)), 1)));\n"},
            {"wurfparabel.m",
                    "% Wurfparabel\n" +
                    "v0 = 25;            % Anfangsgeschwindigkeit (m/s)\n" +
                    "winkel = 42;        % Abflugwinkel in Grad\n" +
                    "g = 9.81;\n" +
                    "tmax = 2 * v0 * sind(winkel) / g;\n" +
                    "t = linspace(0, tmax, 200);\n" +
                    "x = v0 * cosd(winkel) * t;\n" +
                    "y = v0 * sind(winkel) * t - 0.5 * g * t.^2;\n" +
                    "plot(x, y);\n" +
                    "grid on;\n" +
                    "title(sprintf('Wurfparabel, v0 = %g m/s, %g Grad', v0, winkel));\n" +
                    "xlabel('x / m');\n" +
                    "ylabel('y / m');\n" +
                    "printf('Flugweite: %.1f m, Flugdauer: %.2f s\\n', x(end), tmax);\n"},
            {"funktionen.m",
                    "% Eigene Funktionen und Rekursion\n" +
                    "function r = fak(n)\n" +
                    "  if n <= 1\n" +
                    "    r = 1;\n" +
                    "  else\n" +
                    "    r = n * fak(n - 1);\n" +
                    "  end\n" +
                    "end\n" +
                    "\n" +
                    "function [quadrat, summe] = stats(v)\n" +
                    "  quadrat = v.^2;\n" +
                    "  summe = sum(v);\n" +
                    "end\n" +
                    "\n" +
                    "for k = 1:8\n" +
                    "  printf('%d! = %d\\n', k, fak(k));\n" +
                    "end\n" +
                    "\n" +
                    "[q, s] = stats([1 2 3 4]);\n" +
                    "printf('v.^2 = ');\n" +
                    "disp(q);\n" +
                    "printf('Summe = %.1f\\n', s);\n" +
                    "\n" +
                    "g = @(x) x.^2 - 4*x + 3;\n" +
                    "printf('g(5) = %.1f\\n', g(5));\n"},
            {"rc_tiefpass_bode.m",
                    "% RC-Tiefpass: Betrag in dB ueber der Frequenz\n" +
                    "fc = 1000;                       % Grenzfrequenz 1 kHz\n" +
                    "f = logspace(1, 5, 200);         % 10 Hz bis 100 kHz\n" +
                    "H = 1 ./ (1 + 1i * (f ./ fc));   % Uebertragungsfunktion\n" +
                    "semilogx(f, 20 * log10(abs(H)));\n" +
                    "grid on;\n" +
                    "title('RC-Tiefpass');\n" +
                    "xlabel('f / Hz');\n" +
                    "ylabel('|H| in dB');\n" +
                    "printf('|H(100 Hz)| = %.3f dB\\n', 20*log10(abs(1/(1+1i*100/fc))));\n" +
                    "printf('|H(1 kHz)|  = %.3f dB\\n', 20*log10(abs(1/(1+1i*1000/fc))));\n" +
                    "printf('|H(10 kHz)| = %.3f dB\\n', 20*log10(abs(1/(1+1i*10000/fc))));\n"},
            {"statistik_sortieren.m",
                    "% Statistik und Sortieren\n" +
                    "messwerte = [42 17 23 17 55 9 42 31 17 68];\n" +
                    "printf('Mittelwert %.2f, Median %.1f\\n', mean(messwerte), median(messwerte));\n" +
                    "[mx, imx] = max(messwerte);\n" +
                    "printf('Max %g an Position %d\\n', mx, imx);\n" +
                    "[mn, imn] = min(messwerte);\n" +
                    "printf('Min %g an Position %d\\n', mn, imn);\n" +
                    "printf('Kumuliert: ');\n" +
                    "disp(cumsum(messwerte));\n" +
                    "sortiert = sort(messwerte, 'descend');\n" +
                    "printf('Absteigend sortiert: ');\n" +
                    "disp(sortiert);\n" +
                    "plot(sortiert);\n" +
                    "grid on;\n" +
                    "title('Sortierte Messwerte');\n"},
            {"symbolisch.m",
                    "% Symbolisches Rechnen mit syms (Paket symbolic, SymPy)\n" +
                    "syms x\n" +
                    "f = x^3 - 2*x + 1;\n" +
                    "printf('Ableitung von f: ');\n" +
                    "disp(diff(f, x));\n" +
                    "printf('Stammfunktion: ');\n" +
                    "disp(int(f, x));\n" +
                    "printf('Nullstellen: ');\n" +
                    "disp(solve(f, x));\n" +
                    "printf('Faktorisiert: ');\n" +
                    "disp(factor(f));\n" +
                    "printf('Grenzwert von sin(x)/x fuer x->0: ');\n" +
                    "disp(limit(sin(x)/x, x, 0));\n" +
                    "printf('Fourier von sin(x): ');\n" +
                    "disp(fourier(sin(x)));\n" +
                    "printf('Laplace von x^2: ');\n" +
                    "disp(laplace(x^2));\n" +
                    "syms a positive\n" +
                    "printf('Partialbruch: ');\n" +
                    "disp(partfrac(1/(x^2-a^2), x));\n" +
                    "syms y\n" +
                    "printf('Integral sin(x)*exp(x): ');\n" +
                    "disp(int(sin(x)*exp(x), x));\n"},
    };
}
