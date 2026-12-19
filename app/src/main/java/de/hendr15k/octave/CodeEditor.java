package de.hendr15k.octave;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Editable;
import android.text.Layout;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.widget.EditText;

/** Monospace-Editor mit Zeilennummern im linken Gutter und Syntax-Hervorhebung. */
public class CodeEditor extends EditText {
    private final Paint gutterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean highlighting = false;
    private int lastLineCount = -1;

    public CodeEditor(Context context) {
        super(context);
        init(context);
    }

    public CodeEditor(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CodeEditor(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        int padDp = Math.round(12 * density);
        setPadding(Math.round(52 * density), padDp, padDp, padDp);
        gutterPaint.setColor(context.getColor(R.color.text_secondary));
        gutterPaint.setTextSize(getTextSize() * 0.85f);
        gutterPaint.setTypeface(getTypeface());
        dividerPaint.setColor(context.getColor(R.color.border));
        dividerPaint.setStrokeWidth(Math.max(1f, density));

        addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (highlighting) return;
                highlighting = true;
                try {
                    SyntaxHighlighter.highlight(s, CodeEditor.this.getContext());
                } finally {
                    highlighting = false;
                }
                // Logische Zeilenzahl aus dem Text, nicht getLineCount(): die
                // Layout-Zeilen sind beim setText noch veraltet und zaehlen
                // ausserdem umgebrochene Zeilen mit.
                updateGutterWidth(LineNumbers.lineCount(s));
            }
        });
    }

    private void updateGutterWidth(int lineCount) {
        lineCount = Math.max(1, lineCount);
        if (lineCount == lastLineCount) return;
        lastLineCount = lineCount;
        float density = getResources().getDisplayMetrics().density;
        int digits = String.valueOf(Math.max(1, lineCount)).length();
        float charW = getPaint().measureText("0");
        int gutter = Math.round(digits * charW + 22 * density);
        int padDp = Math.round(12 * density);
        setPadding(gutter, padDp, padDp, padDp);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Layout layout = getLayout();
        CharSequence text = getText();
        if (layout == null || text == null || layout.getLineCount() <= 0) return;
        int[] starts = LineNumbers.lineStarts(text);
        int textLen = text.length();
        int firstBaseline = getBaseline();
        int layoutFirstBaseline = layout.getLineBaseline(0);
        int scrollY = getScrollY();
        float density = getResources().getDisplayMetrics().density;
        float x = getPaddingLeft() - 8 * density;
        // Jede logische Zeile bekommt genau eine Nummer an ihrer ersten
        // Layout-Zeile; umgebrochene Fortsetzungszeilen bleiben frei.
        for (int idx = 0; idx < starts.length; idx++) {
            int offset = Math.min(starts[idx], textLen);
            int line = layout.getLineForOffset(offset);
            if (line >= layout.getLineCount()) line = layout.getLineCount() - 1;
            int baseline = firstBaseline + (layout.getLineBaseline(line) - layoutFirstBaseline) - scrollY;
            String num = String.valueOf(idx + 1);
            float w = gutterPaint.measureText(num);
            canvas.drawText(num, x - w, baseline, gutterPaint);
        }
        float dividerX = getPaddingLeft() - 6 * density;
        canvas.drawLine(dividerX, 0, dividerX, getHeight(), dividerPaint);
    }
}
