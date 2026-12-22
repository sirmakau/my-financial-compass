package com.financialcompass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.financialcompass.util.ChartData;
import com.financialcompass.util.MoneyFormat;

import java.util.List;
import java.util.Locale;

/**
 * Native donut chart for top spending categories. Same slice palette and
 * centre total as the web dashboard.
 */
public class PieChartView extends View {

    private final Paint slicePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint totalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    private List<ChartData.SpendingSlice> slices;
    private double total;
    private final float density;
    private final int colorMuted;
    private final int colorForeground;

    public PieChartView(Context context) {
        this(context, null);
    }

    public PieChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        colorMuted = ContextCompat.getColor(context, R.color.colorMutedForeground);
        colorForeground = ContextCompat.getColor(context, R.color.colorForeground);

        slicePaint.setStyle(Paint.Style.STROKE);
        slicePaint.setStrokeCap(Paint.Cap.BUTT);

        float scaled = getResources().getDisplayMetrics().scaledDensity;
        labelPaint.setColor(colorMuted);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(10f * scaled);

        totalPaint.setColor(colorForeground);
        totalPaint.setTextAlign(Paint.Align.CENTER);
        totalPaint.setTextSize(16f * scaled);
        totalPaint.setFakeBoldText(true);
    }

    public void setData(List<ChartData.SpendingSlice> slices, double total) {
        this.slices = slices;
        this.total = total;
        invalidate();
    }

    public static int[] paletteColors(Context context) {
        return new int[]{
                ContextCompat.getColor(context, R.color.colorInflow),
                Color.parseColor("#26D9D9"),
                ContextCompat.getColor(context, R.color.colorWarning),
                Color.parseColor("#9B87F5"),
                ContextCompat.getColor(context, R.color.colorOutflow),
                Color.parseColor("#6B7280"),
        };
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (slices == null || slices.isEmpty() || total <= 0) {
            return;
        }

        float size = Math.min(getWidth(), getHeight());
        float strokeWidth = size * 0.17f;
        float radius = size / 2f - strokeWidth / 2f - 2f * density;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

        slicePaint.setStrokeWidth(strokeWidth);
        int[] colors = paletteColors(getContext());
        float gapDegrees = 2f;
        float startAngle = -90f;

        for (int i = 0; i < slices.size(); i++) {
            ChartData.SpendingSlice slice = slices.get(i);
            float sweep = (float) (slice.value / total * 360f);
            if (sweep <= 0) {
                continue;
            }
            float drawSweep = Math.max(1f, sweep - gapDegrees);
            slicePaint.setColor(colors[i % colors.length]);
            canvas.drawArc(arcRect, startAngle, drawSweep, false, slicePaint);
            startAngle += sweep;
        }

        String caption = "TOTAL";
        canvas.drawText(caption, cx, cy - 4f * density, labelPaint);
        String totalText = MoneyFormat.kes(total);
        canvas.drawText(totalText, cx, cy + totalPaint.getTextSize() * 0.75f, totalPaint);
    }
}
