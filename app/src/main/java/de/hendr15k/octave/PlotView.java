package de.hendr15k.octave;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.hendr15k.octave.engine.Format;
import de.hendr15k.octave.engine.PlotSpec;

/** Vektor-Plotansicht fuer die von plot() aufgezeichneten Daten. */
public class PlotView extends View {
    private PlotSpec spec;

    private static final int[] PALETTE = {
            0xFF58A6FF, 0xFFF85149, 0xFF3FB950, 0xFFD29922,
            0xFFBC8CFF, 0xFF39C5CF, 0xFFFF7B72, 0xFF8B949E
    };

    private final Paint bgPaint = new Paint();
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint legendBgPaint = new Paint();
    private final Paint legendStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PlotView(Context context) {
        super(context);
        init(context);
    }

    public PlotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PlotView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        bgPaint.setColor(context.getColor(R.color.surface));
        axisPaint.setColor(context.getColor(R.color.border));
        axisPaint.setStrokeWidth(Math.max(1f, density));
        gridPaint.setColor(0x2258A6FF);
        gridPaint.setStrokeWidth(density);
        tickPaint.setColor(context.getColor(R.color.text_secondary));
        tickPaint.setTextSize(11 * getResources().getDisplayMetrics().scaledDensity);
        tickPaint.setTextAlign(Paint.Align.RIGHT);
        labelPaint.setColor(context.getColor(R.color.text_primary));
        labelPaint.setTextSize(13 * getResources().getDisplayMetrics().scaledDensity);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setColor(context.getColor(R.color.text_primary));
        titlePaint.setTextSize(15 * getResources().getDisplayMetrics().scaledDensity);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        linePaint.setStrokeWidth(2.2f * density);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        markerPaint.setStyle(Paint.Style.FILL);
        legendBgPaint.setColor(0xCC11161D);
        legendStrokePaint.setColor(context.getColor(R.color.border));
        legendStrokePaint.setStyle(Paint.Style.STROKE);
        legendStrokePaint.setStrokeWidth(density);
        emptyPaint.setColor(context.getColor(R.color.text_secondary));
        emptyPaint.setTextSize(14 * getResources().getDisplayMetrics().scaledDensity);
        emptyPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setSpec(PlotSpec s) {
        this.spec = s;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
        if (spec == null || !spec.hasData()) {
            String msg = "Kein Plot";
            float cy = getHeight() / 2f;
            canvas.drawText(msg, getWidth() / 2f, cy, emptyPaint);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float leftX = 56 * density;
        float rightX = getWidth() - 16 * density;
        float topY = (spec.title != null && !spec.title.isEmpty()) ? 30 * density : 14 * density;
        float bottomY = getHeight() - (spec.xlabel != null && !spec.xlabel.isEmpty() ? 52 * density : 34 * density);
        float plotW = rightX - leftX;
        float plotH = bottomY - topY;
        if (plotW <= 0 || plotH <= 0) return;

        // --- Achsenbereiche bestimmen ---
        double xMin = Double.POSITIVE_INFINITY, xMax = Double.NEGATIVE_INFINITY;
        double yMin = Double.POSITIVE_INFINITY, yMax = Double.NEGATIVE_INFINITY;
        for (PlotSpec.Series s : spec.series) {
            if (s.x == null) continue;
            int n = Math.min(s.x.length, s.y.length);
            for (int i = 0; i < n; i++) {
                double xv = s.x[i], yv = s.y[i];
                if (Double.isNaN(xv) || Double.isInfinite(xv) || Double.isNaN(yv) || Double.isInfinite(yv)) continue;
                if (spec.xlog) {
                    if (xv <= 0) continue;
                    xv = Math.log10(xv);
                }
                if (spec.ylog) {
                    if (yv <= 0) continue;
                    yv = Math.log10(yv);
                }
                xMin = Math.min(xMin, xv); xMax = Math.max(xMax, xv);
                yMin = Math.min(yMin, yv); yMax = Math.max(yMax, yv);
            }
        }
        if (Double.isInfinite(xMin)) return;
        if (xMax <= xMin) { xMin -= 0.5; xMax += 0.5; }
        if (yMax <= yMin) { yMin -= 0.5; yMax += 0.5; }
        double xPad = (xMax - xMin) * 0.05;
        double yPad = (yMax - yMin) * 0.08;
        xMin -= xPad; xMax += xPad; yMin -= yPad; yMax += yPad;

        final double fxMin = xMin, fxMax = xMax, fyMin = yMin, fyMax = yMax;

        List<Double> xTicks = spec.xlog ? logTicks(fxMin, fxMax) : niceTicks(fxMin, fxMax, 6);
        List<Double> yTicks = spec.ylog ? logTicks(fyMin, fyMax) : niceTicks(fyMin, fyMax, 6);

        // --- Raster und Reihenfolge ---
        if (spec.grid) {
            for (double t : xTicks) {
                float sx = mapX(t, fxMin, fxMax, leftX, plotW);
                canvas.drawLine(sx, topY, sx, bottomY, gridPaint);
            }
            for (double t : yTicks) {
                float sy = mapY(t, fyMin, fyMax, topY, plotH);
                canvas.drawLine(leftX, sy, rightX, sy, gridPaint);
            }
        }

        // --- Achsenrahmen ---
        canvas.drawLine(leftX, topY, leftX, bottomY, axisPaint);
        canvas.drawLine(leftX, bottomY, rightX, bottomY, axisPaint);
        canvas.drawLine(leftX, topY, rightX, topY, axisPaint);
        canvas.drawLine(rightX, topY, rightX, bottomY, axisPaint);

        // --- Tick-Beschriftungen ---
        tickPaint.setTextAlign(Paint.Align.RIGHT);
        for (double t : yTicks) {
            float sy = mapY(t, fyMin, fyMax, topY, plotH);
            String lbl = spec.ylog ? "10" + superscript((int) Math.round(t)) : tickLabel(t);
            canvas.drawText(lbl, leftX - 6 * density, sy + tickPaint.getTextSize() * 0.35f, tickPaint);
        }
        tickPaint.setTextAlign(Paint.Align.CENTER);
        for (double t : xTicks) {
            float sx = mapX(t, fxMin, fxMax, leftX, plotW);
            String lbl = spec.xlog ? "10" + superscript((int) Math.round(t)) : tickLabel(t);
            canvas.drawText(lbl, sx, bottomY + 16 * density, tickPaint);
        }

        // --- Reihen zeichnen ---
        Path path = new Path();
        for (int si = 0; si < spec.series.size(); si++) {
            PlotSpec.Series s = spec.series.get(si);
            if (s.x == null || s.x.length == 0) continue;
            int color = paletteColor(s.color, si);
            linePaint.setColor(color);
            linePaint.setPathEffect(effectFor(s.style, density));
            markerPaint.setColor(color);
            path.reset();
            boolean started = false;
            int n = Math.min(s.x.length, s.y.length);
            for (int i = 0; i < n; i++) {
                double xv = s.x[i], yv = s.y[i];
                if (Double.isNaN(xv) || Double.isInfinite(xv) || Double.isNaN(yv) || Double.isInfinite(yv)) {
                    started = false;
                    continue;
                }
                if (spec.xlog) {
                    if (xv <= 0) { started = false; continue; }
                    xv = Math.log10(xv);
                }
                if (spec.ylog) {
                    if (yv <= 0) { started = false; continue; }
                    yv = Math.log10(yv);
                }
                float sx = mapX(xv, fxMin, fxMax, leftX, plotW);
                float sy = mapY(yv, fyMin, fyMax, topY, plotH);
                if (!started) {
                    path.moveTo(sx, sy);
                    started = true;
                } else {
                    path.lineTo(sx, sy);
                }
            }
            if (s.style != null && !s.style.isEmpty()) {
                canvas.drawPath(path, linePaint);
            }
            if (s.marker != null && !s.marker.isEmpty()) {
                drawMarkers(canvas, s, fxMin, fxMax, fyMin, fyMax, leftX, plotW, topY, plotH, density);
            }
        }
        linePaint.setPathEffect(null);

        // --- Legende ---
        if (spec.legend != null && !spec.legend.isEmpty() && !spec.series.isEmpty()) {
            drawLegend(canvas, leftX, rightX, topY, density);
        }

        // --- Titel und Achsenbeschriftungen ---
        if (spec.title != null && !spec.title.isEmpty()) {
            canvas.drawText(spec.title, getWidth() / 2f, 20 * density, titlePaint);
        }
        if (spec.xlabel != null && !spec.xlabel.isEmpty()) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(spec.xlabel, leftX + plotW / 2, getHeight() - 8 * density, labelPaint);
        }
        if (spec.ylabel != null && !spec.ylabel.isEmpty()) {
            canvas.save();
            canvas.translate(14 * density, topY + plotH / 2);
            canvas.rotate(-90);
            labelPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(spec.ylabel, 0, 0, labelPaint);
            canvas.restore();
        }
    }

    private int paletteColor(int colorIdx, int seriesIdx) {
        if (colorIdx >= 0 && colorIdx < PALETTE.length) return PALETTE[colorIdx];
        return PALETTE[seriesIdx % PALETTE.length];
    }

    private static DashPathEffect effectFor(String style, float density) {
        if (style == null) return null;
        if (style.equals("--")) return new DashPathEffect(new float[]{12 * density, 7 * density}, 0);
        if (style.equals("-.")) return new DashPathEffect(new float[]{12 * density, 5 * density, 2.5f * density, 5 * density}, 0);
        if (style.equals(":")) return new DashPathEffect(new float[]{2.5f * density, 5 * density}, 0);
        return null;
    }

    private static float mapX(double v, double min, double max, float left, float width) {
        double t = (v - min) / (max - min);
        return (float) (left + t * width);
    }

    private static float mapY(double v, double min, double max, float top, float height) {
        double t = (v - min) / (max - min);
        return (float) (top + height - t * height);
    }

    private void drawMarkers(Canvas canvas, PlotSpec.Series s, double xMin, double xMax, double yMin, double yMax,
                             float leftX, float plotW, float topY, float plotH, float density) {
        float r = 4.2f * density;
        int n = Math.min(s.x.length, s.y.length);
        for (int i = 0; i < n; i++) {
            double xv = s.x[i], yv = s.y[i];
            if (Double.isNaN(xv) || Double.isInfinite(xv) || Double.isNaN(yv) || Double.isInfinite(yv)) continue;
            if (spec.xlog) {
                if (xv <= 0) continue;
                xv = Math.log10(xv);
            }
            if (spec.ylog) {
                if (yv <= 0) continue;
                yv = Math.log10(yv);
            }
            float sx = mapX(xv, xMin, xMax, leftX, plotW);
            float sy = mapY(yv, yMin, yMax, topY, plotH);
            String mk = s.marker;
            switch (mk) {
                case "o":
                    canvas.drawCircle(sx, sy, r, markerPaint);
                    break;
                case "+":
                    canvas.drawLine(sx - r * 1.3f, sy, sx + r * 1.3f, sy, markerPaint);
                    canvas.drawLine(sx, sy - r * 1.3f, sx, sy + r * 1.3f, markerPaint);
                    break;
                case "x":
                    canvas.drawLine(sx - r, sy - r, sx + r, sy + r, markerPaint);
                    canvas.drawLine(sx - r, sy + r, sx + r, sy - r, markerPaint);
                    break;
                case "*": {
                    for (int k = 0; k < 4; k++) {
                        double ang = k * Math.PI / 4;
                        float dx = (float) Math.cos(ang) * r * 1.4f;
                        float dy = (float) Math.sin(ang) * r * 1.4f;
                        canvas.drawLine(sx - dx, sy - dy, sx + dx, sy + dy, markerPaint);
                    }
                    break;
                }
                case ".":
                    canvas.drawCircle(sx, sy, r * 0.55f, markerPaint);
                    break;
                case "s": {
                    RectF rect = new RectF(sx - r, sy - r, sx + r, sy + r);
                    canvas.drawRect(rect, markerPaint);
                    break;
                }
                case "d": {
                    Path p = new Path();
                    p.moveTo(sx, sy - r * 1.2f);
                    p.lineTo(sx + r, sy);
                    p.lineTo(sx, sy + r * 1.2f);
                    p.lineTo(sx - r, sy);
                    p.close();
                    canvas.drawPath(p, markerPaint);
                    break;
                }
                case "^": {
                    Path p = new Path();
                    p.moveTo(sx, sy - r * 1.2f);
                    p.lineTo(sx + r, sy + r);
                    p.lineTo(sx - r, sy + r);
                    p.close();
                    canvas.drawPath(p, markerPaint);
                    break;
                }
                case "v": {
                    Path p = new Path();
                    p.moveTo(sx, sy + r * 1.2f);
                    p.lineTo(sx + r, sy - r);
                    p.lineTo(sx - r, sy - r);
                    p.close();
                    canvas.drawPath(p, markerPaint);
                    break;
                }
                default:
                    break;
            }
        }
    }

    private void drawLegend(Canvas canvas, float leftX, float rightX, float topY, float density) {
        Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
        lp.setColor(0xFFE6EDF3);
        lp.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        float lineLen = 26 * density;
        float rowH = 20 * density;
        float pad = 8 * density;
        float maxW = 0;
        for (String t : spec.legend) maxW = Math.max(maxW, lp.measureText(t));
        float boxW = pad * 2 + lineLen + 6 * density + maxW;
        float boxH = pad * 2 + spec.legend.size() * rowH;
        float bx = rightX - boxW - 8 * density;
        float by = topY + 8 * density;
        RectF box = new RectF(bx, by, bx + boxW, by + boxH);
        canvas.drawRoundRect(box, 6 * density, 6 * density, legendBgPaint);
        canvas.drawRoundRect(box, 6 * density, 6 * density, legendStrokePaint);
        Paint lpLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        lpLine.setStrokeWidth(2.2f * density);
        lpLine.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < spec.legend.size() && i < spec.series.size(); i++) {
            float ly = by + pad + rowH * (i + 0.5f);
            PlotSpec.Series s = spec.series.get(i);
            lpLine.setColor(paletteColor(s.color, i));
            lpLine.setPathEffect(effectFor(s.style, density));
            canvas.drawLine(bx + pad, ly, bx + pad + lineLen, ly, lpLine);
            lpLine.setPathEffect(null);
            canvas.drawText(spec.legend.get(i), bx + pad + lineLen + 6 * density, ly + lp.getTextSize() * 0.35f, lp);
        }
    }

    private static String tickLabel(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return String.valueOf((long) Math.rint(v));
        return Format.realScalar(v, false);
    }

    private static List<Double> logTicks(double min, double max) {
        List<Double> out = new ArrayList<>();
        int lo = (int) Math.ceil(min - 1e-9);
        int hi = (int) Math.floor(max + 1e-9);
        for (int k = lo; k <= hi; k++) out.add((double) k);
        if (out.isEmpty()) {
            int k = (int) Math.floor(min);
            out.add((double) k);
            out.add((double) (k + 1));
        }
        return out;
    }

    private static String superscript(int k) {
        String s = String.valueOf(k);
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '-': sb.append('⁻'); break;
                case '0': sb.append('⁰'); break;
                case '1': sb.append('¹'); break;
                case '2': sb.append('²'); break;
                case '3': sb.append('³'); break;
                case '4': sb.append('⁴'); break;
                case '5': sb.append('⁵'); break;
                case '6': sb.append('⁶'); break;
                case '7': sb.append('⁷'); break;
                case '8': sb.append('⁸'); break;
                case '9': sb.append('⁹'); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    private static List<Double> niceTicks(double min, double max, int target) {
        List<Double> ticks = new ArrayList<>();
        if (max <= min) {
            ticks.add(min);
            return ticks;
        }
        double span = max - min;
        double rawStep = span / Math.max(1, target);
        double mag = Math.pow(10, Math.floor(Math.log10(rawStep)));
        double norm = rawStep / mag;
        double step;
        if (norm < 1.5) step = 1;
        else if (norm < 3) step = 2;
        else if (norm < 7) step = 5;
        else step = 10;
        step *= mag;
        double start = Math.ceil(min / step) * step;
        for (double v = start; v <= max + step * 1e-9; v += step) {
            ticks.add(v);
            if (ticks.size() > 40) break;
        }
        if (ticks.isEmpty()) ticks.add(min);
        return ticks;
    }
}
