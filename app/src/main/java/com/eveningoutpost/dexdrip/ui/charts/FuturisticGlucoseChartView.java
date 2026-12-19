package com.eveningoutpost.dexdrip.ui.charts;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Hardware-accelerated futuristic glucose trend graph featuring a neon glowing
 * Bezier curve, target-range corridor, live beacon, 30-min velocity prediction,
 * and Omnipod/treatment markers.
 */
public class FuturisticGlucoseChartView extends View {

    public static class GlucosePoint {
        public final long timestampMs;
        public final float mgdl;
        public final float delta;

        public GlucosePoint(long timestampMs, float mgdl, float delta) {
            this.timestampMs = timestampMs;
            this.mgdl = mgdl;
            this.delta = delta;
        }
    }

    public static class TreatmentMarker {
        public final long timestampMs;
        public final String label;
        public final int color;

        public TreatmentMarker(long timestampMs, String label, int color) {
            this.timestampMs = timestampMs;
            this.label = label;
            this.color = color;
        }
    }

    private final List<GlucosePoint> points = new ArrayList<>();
    private final List<TreatmentMarker> markers = new ArrayList<>();

    private float lowThreshold = 70f;
    private float highThreshold = 250f;
    private float targetBg = 140f;
    private int accentColor = Color.parseColor("#38BDF8");
    private boolean useMmol = false;
    private int windowHours = 6;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corridorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thresholdPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint areaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint predictPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beaconHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint beaconCorePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path curvePath = new Path();
    private final Path areaPath = new Path();
    private final RectF cardRect = new RectF();
    private final RectF tooltipRect = new RectF();
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private float touchX = -1f;
    private float dp = 1f;

    public FuturisticGlucoseChartView(Context context) {
        super(context);
        init();
    }

    public FuturisticGlucoseChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FuturisticGlucoseChartView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        dp = getResources().getDisplayMetrics().density;

        bgPaint.setColor(Color.parseColor("#070C15"));
        bgPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(Color.parseColor("#1E2C42"));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f * dp);

        corridorPaint.setStyle(Paint.Style.FILL);

        gridPaint.setColor(Color.parseColor("#18253A"));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * dp);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4f * dp, 5f * dp}, 0));

        thresholdPaint.setStyle(Paint.Style.STROKE);
        thresholdPaint.setStrokeWidth(1.2f * dp);
        thresholdPaint.setPathEffect(new DashPathEffect(new float[]{6f * dp, 5f * dp}, 0));

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
        glowPaint.setStrokeWidth(7.5f * dp);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeWidth(2.6f * dp);

        areaPaint.setStyle(Paint.Style.FILL);

        predictPaint.setColor(Color.parseColor("#A78BFA"));
        predictPaint.setStyle(Paint.Style.STROKE);
        predictPaint.setStrokeWidth(2.1f * dp);
        predictPaint.setPathEffect(new DashPathEffect(new float[]{6f * dp, 4f * dp}, 0));

        dotPaint.setStyle(Paint.Style.FILL);

        beaconHaloPaint.setStyle(Paint.Style.FILL);
        beaconCorePaint.setStyle(Paint.Style.FILL);
        beaconCorePaint.setColor(Color.parseColor("#F8FAFC"));

        labelPaint.setColor(Color.parseColor("#64748B"));
        labelPaint.setTextSize(10.5f * dp);

        markerLabelPaint.setTextSize(9.5f * dp);
        markerLabelPaint.setTextAlign(Paint.Align.CENTER);
        markerLabelPaint.setFakeBoldText(true);

        tooltipBgPaint.setColor(Color.parseColor("#E6101827"));
        tooltipBgPaint.setStyle(Paint.Style.FILL);

        tooltipTextPaint.setColor(Color.parseColor("#F8FAFC"));
        tooltipTextPaint.setTextSize(11.5f * dp);
        tooltipTextPaint.setFakeBoldText(true);
    }

    public void setChartData(
            List<GlucosePoint> newPoints,
            List<TreatmentMarker> newMarkers,
            float lowTh,
            float highTh,
            float target,
            int accent,
            boolean mmol,
            int hours) {
        points.clear();
        if (newPoints != null) {
            points.addAll(newPoints);
            Collections.sort(points, (a, b) -> Long.compare(a.timestampMs, b.timestampMs));
        }
        markers.clear();
        if (newMarkers != null) {
            markers.addAll(newMarkers);
        }
        this.lowThreshold = Math.max(40f, lowTh);
        this.highThreshold = Math.max(this.lowThreshold + 30f, highTh);
        this.targetBg = target;
        this.accentColor = accent;
        this.useMmol = mmol;
        this.windowHours = Math.max(1, hours);
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            touchX = event.getX();
            invalidate();
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touchX = -1f;
            invalidate();
            return true;
        }
        return super.onTouchEvent(event);
    }

    private String formatBg(float mgdl) {
        if (useMmol) {
            return String.format(Locale.US, "%.1f", mgdl / 18.0182f);
        }
        return String.valueOf(Math.round(mgdl));
    }

    private int colorWithAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float radius = 14f * dp;
        cardRect.set(dp * 0.5f, dp * 0.5f, w - dp * 0.5f, h - dp * 0.5f);
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint);
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint);

        float padLeft = 36f * dp;
        float padRight = 32f * dp;
        float padTop = 16f * dp;
        float padBottom = 24f * dp;
        float plotW = w - padLeft - padRight;
        float plotH = h - padTop - padBottom;
        if (plotW <= 10 || plotH <= 10) return;

        long now = System.currentTimeMillis();
        long minTime = now - windowHours * 3600L * 1000L;
        long maxTime = now + 25L * 60L * 1000L; // +25m prediction horizon

        List<GlucosePoint> visible = new ArrayList<>();
        float peakBg = Math.max(highThreshold + 30f, 250f);
        for (GlucosePoint p : points) {
            if (p.timestampMs >= minTime && p.mgdl > 0) {
                visible.add(p);
                if (p.mgdl + 20f > peakBg) peakBg = p.mgdl + 20f;
            }
        }
        float yMin = 40f;
        float yMax = Math.min(400f, (float) (Math.ceil(peakBg / 25.0) * 25.0));

        float lowY = padTop + (1f - (lowThreshold - yMin) / (yMax - yMin)) * plotH;
        float highY = padTop + (1f - (highThreshold - yMin) / (yMax - yMin)) * plotH;
        float targetY = padTop + (1f - (targetBg - yMin) / (yMax - yMin)) * plotH;

        // Target range translucent corridor
        corridorPaint.setColor(colorWithAlpha(accentColor, 18));
        canvas.drawRect(padLeft, highY, padLeft + plotW, lowY, corridorPaint);

        // Horizontal Y ticks
        float[] ticks = new float[]{lowThreshold, targetBg, highThreshold};
        labelPaint.setTextAlign(Paint.Align.RIGHT);
        for (float t : ticks) {
            if (t < yMin || t > yMax) continue;
            float y = padTop + (1f - (t - yMin) / (yMax - yMin)) * plotH;
            if (t == lowThreshold) {
                thresholdPaint.setColor(Color.parseColor("#80EF4444"));
                labelPaint.setColor(Color.parseColor("#FCA5A5"));
            } else if (t == highThreshold) {
                thresholdPaint.setColor(Color.parseColor("#80F59E0B"));
                labelPaint.setColor(Color.parseColor("#FCD34D"));
            } else {
                thresholdPaint.setColor(Color.parseColor("#5010B981"));
                labelPaint.setColor(Color.parseColor("#64748B"));
            }
            canvas.drawLine(padLeft, y, padLeft + plotW, y, thresholdPaint);
            canvas.drawText(formatBg(t), padLeft - 6f * dp, y + 3.5f * dp, labelPaint);
        }

        // X time axis labels
        labelPaint.setTextAlign(Paint.Align.CENTER);
        int xSegments = 3;
        for (int i = 0; i <= xSegments; i++) {
            long ts = minTime + ((now - minTime) * i) / xSegments;
            float x = padLeft + ((float) (ts - minTime) / (maxTime - minTime)) * plotW;
            labelPaint.setColor(i == xSegments ? accentColor : Color.parseColor("#64748B"));
            String lbl = (i == xSegments) ? "NOW" : timeFmt.format(new Date(ts));
            canvas.drawText(lbl, x, h - 7f * dp, labelPaint);
            if (i == xSegments) {
                canvas.drawLine(x, padTop, x, padTop + plotH, gridPaint);
            }
        }

        // Treatment & Omnipod 5 markers
        for (TreatmentMarker m : markers) {
            if (m.timestampMs < minTime || m.timestampMs > now) continue;
            float mx = padLeft + ((float) (m.timestampMs - minTime) / (maxTime - minTime)) * plotW;
            float my = padTop + plotH - 6f * dp;
            dotPaint.setColor(colorWithAlpha(m.color, 60));
            canvas.drawLine(mx, padTop + 4f * dp, mx, my, dotPaint);
            dotPaint.setColor(m.color);
            canvas.drawCircle(mx, my, 4f * dp, dotPaint);
            if (m.label != null && !m.label.isEmpty()) {
                markerLabelPaint.setColor(m.color);
                canvas.drawText(m.label, mx, my - 7f * dp, markerLabelPaint);
            }
        }

        if (visible.isEmpty()) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setColor(Color.parseColor("#64748B"));
            canvas.drawText("Waiting for CGM readings...", w / 2f, padTop + plotH / 2f, labelPaint);
            return;
        }

        int n = visible.size();
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            GlucosePoint p = visible.get(i);
            xs[i] = padLeft + ((float) (p.timestampMs - minTime) / (maxTime - minTime)) * plotW;
            float clamped = Math.max(yMin, Math.min(yMax, p.mgdl));
            ys[i] = padTop + (1f - (clamped - yMin) / (yMax - yMin)) * plotH;
        }

        // Smooth cubic Bezier spline
        curvePath.reset();
        curvePath.moveTo(xs[0], ys[0]);
        for (int i = 0; i < n - 1; i++) {
            int i0 = Math.max(0, i - 1);
            int i3 = Math.min(n - 1, i + 2);
            float cp1x = xs[i] + (xs[i + 1] - xs[i0]) / 6f;
            float cp1y = ys[i] + (ys[i + 1] - ys[i0]) / 6f;
            float cp2x = xs[i + 1] - (xs[i3] - xs[i]) / 6f;
            float cp2y = ys[i + 1] - (ys[i3] - ys[i]) / 6f;
            curvePath.cubicTo(cp1x, cp1y, cp2x, cp2y, xs[i + 1], ys[i + 1]);
        }

        // Vertical neon area gradient under curve
        if (n >= 2) {
            areaPath.reset();
            areaPath.addPath(curvePath);
            areaPath.lineTo(xs[n - 1], padTop + plotH);
            areaPath.lineTo(xs[0], padTop + plotH);
            areaPath.close();
            areaPaint.setShader(new LinearGradient(
                    0, padTop, 0, padTop + plotH,
                    colorWithAlpha(accentColor, 72),
                    colorWithAlpha(accentColor, 0),
                    Shader.TileMode.CLAMP
            ));
            canvas.drawPath(areaPath, areaPaint);
        }

        // Dual-layer neon curve glow + crisp core
        glowPaint.setColor(colorWithAlpha(accentColor, 65));
        canvas.drawPath(curvePath, glowPaint);
        linePaint.setColor(accentColor);
        canvas.drawPath(curvePath, linePaint);

        // Out-of-range colored points
        for (int i = 0; i < n; i++) {
            float bg = visible.get(i).mgdl;
            int c = bg <= lowThreshold
                    ? Color.parseColor("#EF4444")
                    : (bg >= highThreshold ? Color.parseColor("#F59E0B") : accentColor);
            dotPaint.setColor(c);
            float r = (bg <= lowThreshold || bg >= highThreshold) ? 3.2f * dp : 1.9f * dp;
            canvas.drawCircle(xs[i], ys[i], r, dotPaint);
        }

        // 25-min predictive velocity curve
        if (n >= 2) {
            GlucosePoint last = visible.get(n - 1);
            GlucosePoint ref = visible.get(Math.max(0, n - 3));
            float dtMin = Math.max(1f, (last.timestampMs - ref.timestampMs) / 60000f);
            float slope = Math.max(-4f, Math.min(4f, (last.mgdl - ref.mgdl) / dtMin));
            float projBg = Math.max(45f, Math.min(395f, last.mgdl + slope * 25f));
            float px = padLeft + ((float) (last.timestampMs + 25L * 60000L - minTime) / (maxTime - minTime)) * plotW;
            float clampedProj = Math.max(yMin, Math.min(yMax, projBg));
            float py = padTop + (1f - (clampedProj - yMin) / (yMax - yMin)) * plotH;
            canvas.drawLine(xs[n - 1], ys[n - 1], Math.min(padLeft + plotW, px), py, predictPaint);
            dotPaint.setColor(Color.parseColor("#A78BFA"));
            canvas.drawCircle(Math.min(padLeft + plotW, px), py, 3f * dp, dotPaint);
        }

        // Latest live reading beacon
        GlucosePoint latest = visible.get(n - 1);
        int latestColor = latest.mgdl <= lowThreshold
                ? Color.parseColor("#EF4444")
                : (latest.mgdl >= highThreshold ? Color.parseColor("#F59E0B") : accentColor);
        beaconHaloPaint.setColor(colorWithAlpha(latestColor, 75));
        canvas.drawCircle(xs[n - 1], ys[n - 1], 9f * dp, beaconHaloPaint);
        dotPaint.setColor(latestColor);
        canvas.drawCircle(xs[n - 1], ys[n - 1], 5f * dp, dotPaint);
        canvas.drawCircle(xs[n - 1], ys[n - 1], 2.5f * dp, beaconCorePaint);

        // Touch crosshair tooltip
        if (touchX >= padLeft && touchX <= padLeft + plotW) {
            int bestIdx = 0;
            float bestDist = Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                float d = Math.abs(xs[i] - touchX);
                if (d < bestDist) {
                    bestDist = d;
                    bestIdx = i;
                }
            }
            if (bestDist < 36f * dp) {
                GlucosePoint hp = visible.get(bestIdx);
                canvas.drawLine(xs[bestIdx], padTop, xs[bestIdx], padTop + plotH, gridPaint);
                String text = formatBg(hp.mgdl) + (useMmol ? " mmol/L" : " mg/dL") + " · " + timeFmt.format(new Date(hp.timestampMs));
                float tw = tooltipTextPaint.measureText(text) + 18f * dp;
                float tx = Math.max(padLeft + 4f * dp, Math.min(w - padRight - tw, xs[bestIdx] - tw / 2f));
                tooltipRect.set(tx, padTop + 2f * dp, tx + tw, padTop + 24f * dp);
                canvas.drawRoundRect(tooltipRect, 7f * dp, 7f * dp, tooltipBgPaint);
                canvas.drawRoundRect(tooltipRect, 7f * dp, 7f * dp, borderPaint);
                canvas.drawText(text, tx + 9f * dp, padTop + 17f * dp, tooltipTextPaint);
            }
        }
    }
}
