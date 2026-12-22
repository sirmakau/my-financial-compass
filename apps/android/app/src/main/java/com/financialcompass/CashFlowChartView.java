package com.financialcompass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.financialcompass.util.ChartData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Native area chart for the 30-day cash flow. Draws the same lines as the
 * web Recharts chart: Inflow, Outflow, or Net, with grid lines and axis labels.
 */
public class CashFlowChartView extends View {

    public static final int MODE_ALL = 0;
    public static final int MODE_IN = 1;
    public static final int MODE_OUT = 2;
    public static final int MODE_NET = 3;

    private ChartData.CashFlowSeries series;
    private int mode = MODE_ALL;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;
    private int colorInflow;
    private int colorOutflow;
    private int colorPrimary;
    private int colorGrid;
    private int colorMuted;

    public CashFlowChartView(Context context) {
        this(context, null);
    }

    public CashFlowChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        colorInflow = ContextCompat.getColor(context, R.color.colorInflow);
        colorOutflow = ContextCompat.getColor(context, R.color.colorOutflow);
        colorPrimary = ContextCompat.getColor(context, R.color.colorPrimary);
        colorGrid = ContextCompat.getColor(context, R.color.colorBorder);
        colorMuted = ContextCompat.getColor(context, R.color.colorMutedForeground);

        gridPaint.setColor(colorGrid);
        gridPaint.setAlpha(128);
        gridPaint.setStrokeWidth(1f);

        axisTextPaint.setColor(colorMuted);
        axisTextPaint.setTextSize(10f * getResources().getDisplayMetrics().scaledDensity);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * density);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setSeries(ChartData.CashFlowSeries series) {
        this.series = series;
        invalidate();
    }

    public void setMode(int mode) {
        if (this.mode != mode) {
            this.mode = mode;
            invalidate();
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (series == null || series.labels.length < 2 || getWidth() == 0 || getHeight() == 0) {
            return;
        }

        float left = 42f * density;
        float right = getWidth() - 8f * density;
        float top = 8f * density;
        float bottom = getHeight() - 20f * density;
        if (right <= left || bottom <= top) {
            return;
        }

        int n = series.labels.length;
        double min = 0;
        double max = 0;
        int[] modes = activeModes();
        for (int m : modes) {
            double[] values = valuesFor(m);
            for (double v : values) {
                if (v < min) min = v;
                if (v > max) max = v;
            }
        }
        if (max == min) {
            max = max + 1;
        }

        double step = niceStep((max - min) / 4);
        double tickMin = Math.floor(min / step) * step;
        double tickMax = Math.ceil(max / step) * step;
        int tickCount = (int) Math.round((tickMax - tickMin) / step);

        // Grid lines and y-axis labels.
        axisTextPaint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i <= tickCount; i++) {
            double value = tickMin + i * step;
            float y = yFor(value, tickMin, tickMax, top, bottom);
            canvas.drawLine(left, y, right, y, gridPaint);
            String label = kFmt(value);
            float baseline = y - 4f * density;
            baseline = Math.max(top + axisTextPaint.getTextSize(), Math.min(bottom, baseline));
            canvas.drawText(label, left - 6f * density, baseline, axisTextPaint);
        }

        // X-axis labels: about six across the month.
        axisTextPaint.setTextAlign(Paint.Align.CENTER);
        int every = Math.max(1, (n - 1) / 5);
        for (int i = 0; i < n; i += every) {
            float x = xFor(i, n, left, right);
            canvas.drawText(series.labels[i], x, getHeight() - 4f * density, axisTextPaint);
        }

        float zeroY = yFor(0, tickMin, tickMax, top, bottom);

        for (int m : modes) {
            double[] values = valuesFor(m);
            int color = colorFor(m);

            Path line = new Path();
            for (int i = 0; i < values.length; i++) {
                float x = xFor(i, n, left, right);
                float y = yFor(values[i], tickMin, tickMax, top, bottom);
                if (i == 0) {
                    line.moveTo(x, y);
                } else {
                    line.lineTo(x, y);
                }
            }

            Path area = new Path(line);
            area.lineTo(right, zeroY);
            area.lineTo(left, zeroY);
            area.close();

            int topColor = (color & 0x00FFFFFF) | (0x66 << 24);
            int bottomColor = color & 0x00FFFFFF;
            fillPaint.setShader(new LinearGradient(0, top, 0, bottom,
                    topColor, bottomColor, Shader.TileMode.CLAMP));
            canvas.drawPath(area, fillPaint);
            fillPaint.setShader(null);

            linePaint.setColor(color);
            canvas.drawPath(line, linePaint);
        }
    }

    private int[] activeModes() {
        if (mode == MODE_IN) return new int[]{MODE_IN};
        if (mode == MODE_OUT) return new int[]{MODE_OUT};
        if (mode == MODE_NET) return new int[]{MODE_NET};
        return new int[]{MODE_IN, MODE_OUT};
    }

    private double[] valuesFor(int m) {
        if (m == MODE_IN) return series.inflow;
        if (m == MODE_OUT) return series.outflow;
        if (m == MODE_NET) return series.net;
        return series.inflow;
    }

    private int colorFor(int m) {
        if (m == MODE_IN) return colorInflow;
        if (m == MODE_OUT) return colorOutflow;
        return colorPrimary;
    }

    private static float xFor(int i, int n, float left, float right) {
        return left + (right - left) * i / (float) (n - 1);
    }

    private static float yFor(double value, double min, double max, float top, float bottom) {
        double t = (value - min) / (max - min);
        return (float) (bottom - t * (bottom - top));
    }

    private static double niceStep(double raw) {
        if (raw <= 0) return 1;
        double pow = Math.pow(10, Math.floor(Math.log10(raw)));
        double n = raw / pow;
        double m = n < 1.5 ? 1 : n < 3 ? 2 : n < 7 ? 5 : 10;
        return m * pow;
    }

    private static String kFmt(double v) {
        if (v == 0) return "0";
        double abs = Math.abs(v);
        if (abs >= 1000) {
            double k = v / 1000;
            if (Math.abs(k - Math.rint(k)) < 0.0001) {
                return String.format(Locale.US, "%d%s", (long) Math.rint(k), "k");
            }
            return String.format(Locale.US, "%.1fk", k);
        }
        if (abs == Math.rint(abs)) {
            return String.valueOf((long) v);
        }
        return String.format(Locale.US, "%.1f", v);
    }
}
