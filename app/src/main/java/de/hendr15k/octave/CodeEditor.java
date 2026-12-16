package de.hendr15k.octave;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Editable;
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
                updateGutterWidth(getLineCount());
            }
        });
    }

    private void updateGutterWidth(int lineCount) {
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
        int lineCount = getLineCount();
        if (lineCount <= 0) return;
        int baseline = getBaseline();
        int lineHeight = getLineHeight();
        int scrollY = getScrollY();
        float x = getPaddingLeft() - 8 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < lineCount; i++) {
            String num = String.valueOf(i + 1);
            float w = gutterPaint.measureText(num);
            canvas.drawText(num, x - w, baseline + i * lineHeight - scrollY, gutterPaint);
        }
        float dividerX = getPaddingLeft() - 6 * getResources().getDisplayMetrics().density;
        canvas.drawLine(dividerX, 0, dividerX, getHeight(), dividerPaint);
    }
}
