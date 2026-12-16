package de.hendr15k.octave.engine;

import java.util.ArrayList;
import java.util.List;

/** Datensammlung fuer plot()/hold/grid/labels. */
public final class PlotSpec {
    public static final class Series {
        public double[] x, y;
        public String style = "-";   // "-", "--", ":", "-."
        public String marker = "";   // "", "o", "*", "+", "x", ".", "s", "d"
        public int color;            // 0..7 Index in Palette, -1 = automatisch
        public String label = "";
    }

    public final List<Series> series = new ArrayList<>();
    public String title = "";
    public String xlabel = "";
    public String ylabel = "";
    public boolean grid = false;
    public boolean hold = false;
    public boolean xlog = false;
    public boolean ylog = false;
    public final List<String> legend = new ArrayList<>();

    public void clearAll() {
        series.clear();
        title = "";
        xlabel = "";
        ylabel = "";
        grid = false;
        hold = false;
        xlog = false;
        ylog = false;
        legend.clear();
    }

    public boolean hasData() {
        for (Series s : series) if (s.x != null && s.x.length > 0) return true;
        return false;
    }
}
