package com.driveawake.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Round fatigue gauge: a 270 degree arc that fills and changes colour with the score. */
public class GaugeView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
        glow = new Paint(Paint.ANTI_ALIAS_FLAG), big = new Paint(Paint.ANTI_ALIAS_FLAG),
        small = new Paint(Paint.ANTI_ALIAS_FLAG), tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float shown = 0;          // animated value
    private int target = -1;          // -1 = no data
    private int color = Ui.MUTED;
    private ValueAnimator anim, pulse;
    private float pulseK = 0f;        // 0..1 heartbeat glow in the danger zone
    private final Paint zone = new Paint(Paint.ANTI_ALIAS_FLAG), knob = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GaugeView(Context c) {
        super(c);
        float sw = Ui.dp(c, 16);
        track.setStyle(Paint.Style.STROKE); track.setStrokeWidth(sw); track.setStrokeCap(Paint.Cap.ROUND); track.setColor(Ui.LINE);
        arc.setStyle(Paint.Style.STROKE); arc.setStrokeWidth(sw); arc.setStrokeCap(Paint.Cap.ROUND);
        glow.setStyle(Paint.Style.STROKE); glow.setStrokeWidth(sw * 2.2f); glow.setStrokeCap(Paint.Cap.ROUND);
        tick.setStyle(Paint.Style.STROKE); tick.setStrokeWidth(Ui.dp(c, 2)); tick.setColor(Ui.STROKE);
        zone.setStyle(Paint.Style.STROKE); zone.setStrokeWidth(sw); zone.setStrokeCap(Paint.Cap.BUTT);
        knob.setStyle(Paint.Style.FILL);
        big.setTypeface(Ui.DISPLAY); big.setTextAlign(Paint.Align.CENTER); big.setColor(Ui.TEXT);
        small.setTypeface(Ui.MEDIUM); small.setTextAlign(Paint.Align.CENTER); small.setColor(Ui.MUTED);
    }

    /** score 0-100, or -1 when there is no live data. */
    public void setScore(int score, int levelColor) {
        color = levelColor;
        if (score == target) { invalidate(); return; }
        float from = shown;
        target = score;
        float to = Math.max(0, score);
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(700);
        anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
        boolean danger = score >= 70;
        if (danger && pulse == null && ValueAnimator.areAnimatorsEnabled()) {
            pulse = ValueAnimator.ofFloat(0f, 1f);
            pulse.setDuration(900);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.addUpdateListener(a -> { pulseK = (float) a.getAnimatedValue(); invalidate(); });
            pulse.start();
        } else if (!danger && pulse != null) { pulse.cancel(); pulse = null; pulseK = 0f; }
    }

    @Override protected void onDetachedFromWindow() {
        if (pulse != null) { pulse.cancel(); pulse = null; }
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        int size = Math.min(width, Ui.dp(getContext(), 250));
        setMeasuredDimension(width, (int) (size * 0.92f));
    }

    @Override protected void onDraw(Canvas c) {
        float size = Math.min(getWidth(), getHeight() / 0.92f);
        float pad = Ui.dp(getContext(), 22);
        float cx = getWidth() / 2f, cy = size / 2f + Ui.dp(getContext(), 4);
        float r = size / 2f - pad;
        box.set(cx - r, cy - r, cx + r, cy + r);

        // zone ticks at 40 (tired) and 70 (danger)
        for (int z : new int[]{40, 70}) {
            double a = Math.toRadians(135 + 270 * z / 100.0);
            float r1 = r + Ui.dp(getContext(), 12), r2 = r + Ui.dp(getContext(), 18);
            c.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, tick);
        }
        c.drawArc(box, 135, 270, false, track);
        // faint coloured zones: calm 0-40, tired 40-70, danger 70-100
        int[][] zones = {{0, 40, 0x1A2DD4A3}, {40, 70, 0x1AFFA726}, {70, 100, 0x1FF43F5E}};
        for (int[] z : zones) {
            zone.setColor(z[2]);
            c.drawArc(box, 135 + 270 * z[0] / 100f + 1, 270 * (z[1] - z[0]) / 100f - 2, false, zone);
        }
        if (target >= 0 && shown > 0.5f) {
            float sweep = 270 * shown / 100f;
            int ga = 0x22 + (int) (0x40 * pulseK);
            glow.setColor((color & 0x00FFFFFF) | (ga << 24));
            c.drawArc(box, 135, sweep, false, glow);
            arc.setColor(color);
            c.drawArc(box, 135, sweep, false, arc);
            // glowing knob at the tip
            double a = Math.toRadians(135 + sweep);
            float kx = cx + (float) Math.cos(a) * r, ky = cy + (float) Math.sin(a) * r;
            knob.setColor((color & 0x00FFFFFF) | 0x55000000);
            c.drawCircle(kx, ky, Ui.dp(getContext(), 13), knob);
            knob.setColor(Ui.TEXT);
            c.drawCircle(kx, ky, Ui.dp(getContext(), 6), knob);
        }
        big.setTextSize(r * 0.62f);
        big.setColor(target >= 0 ? Ui.TEXT : Ui.MUTED);
        c.drawText(target >= 0 ? String.valueOf(Math.round(shown)) : "--", cx, cy + r * 0.2f, big);
        small.setTextSize(Ui.dp(getContext(), 12));
        small.setLetterSpacing(0.15f);
        c.drawText("FATIGUE  /  100", cx, cy + r * 0.48f, small);
        small.setTextSize(Ui.dp(getContext(), 10));
        small.setLetterSpacing(0.1f);
        double a0 = Math.toRadians(135), a1 = Math.toRadians(45);
        float lr = r + Ui.dp(getContext(), 2);
        c.drawText("0", cx + (float) Math.cos(a0) * lr, cy + (float) Math.sin(a0) * lr + Ui.dp(getContext(), 22), small);
        c.drawText("100", cx + (float) Math.cos(a1) * lr, cy + (float) Math.sin(a1) * lr + Ui.dp(getContext(), 22), small);
    }
}
