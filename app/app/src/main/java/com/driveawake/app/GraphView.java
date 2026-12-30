package com.driveawake.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Smooth fatigue line chart (0-100) with a soft glow fill and tired (40+) / danger (70+) zones. */
public class GraphView extends View {
    private final List<Integer> values = new ArrayList<>();
    private final Paint zone = new Paint(), grid = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
        fill = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), area = new Path();
    private String emptyText = "The graph appears once the glasses send data";

    public GraphView(Context c) {
        super(c);
        grid.setColor(Ui.LINE); grid.setStrokeWidth(Ui.dp(c, 1));
        line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(Ui.dp(c, 3));
        line.setStrokeJoin(Paint.Join.ROUND); line.setStrokeCap(Paint.Cap.ROUND);
        label.setColor(Ui.MUTED); label.setTextSize(Ui.dp(c, 10)); label.setTypeface(Ui.MEDIUM);
    }

    public void setEmptyText(String s) { emptyText = s; invalidate(); }

    public void setValues(List<Integer> v) {
        values.clear();
        if (v != null) values.addAll(v);
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), 180));
    }

    @Override protected void onDraw(Canvas c) {
        float left = Ui.dp(getContext(), 26), top = Ui.dp(getContext(), 8);
        float w = getWidth() - left - Ui.dp(getContext(), 6), h = getHeight() - top - Ui.dp(getContext(), 8);
        zone.setColor(0x1AF43F5E); c.drawRect(left, top, left + w, top + h * 0.30f, zone);
        zone.setColor(0x14FFA726); c.drawRect(left, top + h * 0.30f, left + w, top + h * 0.60f, zone);
        for (int s : new int[]{0, 40, 70, 100}) {
            float y = top + h * (1 - s / 100f);
            c.drawLine(left, y, left + w, y, grid);
            c.drawText(String.valueOf(s), 0, y + Ui.dp(getContext(), 4), label);
        }
        if (values.size() < 2) {
            c.drawText(emptyText, left + Ui.dp(getContext(), 8), top + h * 0.5f, label);
            return;
        }
        int n = values.size();
        int col = Logic.levelFor(values.get(n - 1)).color;
        path.reset(); area.reset();
        float px = 0, py = 0;
        for (int i = 0; i < n; i++) {
            int v = Math.max(0, Math.min(100, values.get(i)));
            float x = left + w * i / (n - 1f), y = top + h * (1 - v / 100f);
            if (i == 0) { path.moveTo(x, y); area.moveTo(x, top + h); area.lineTo(x, y); }
            else {
                float mx = (px + x) / 2f;       // smooth curve through midpoints
                path.quadTo(px, py, mx, (py + y) / 2f);
                area.quadTo(px, py, mx, (py + y) / 2f);
            }
            px = x; py = y;
        }
        path.lineTo(px, py); area.lineTo(px, py);
        area.lineTo(px, top + h); area.close();
        fill.setShader(new LinearGradient(0, top, 0, top + h, (col & 0x00FFFFFF) | 0x55000000, col & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(area, fill);
        line.setColor(col);
        c.drawPath(path, line);
        dot.setColor(col);
        c.drawCircle(px, py, Ui.dp(getContext(), 5), dot);
        dot.setColor(Ui.BG);
        c.drawCircle(px, py, Ui.dp(getContext(), 2), dot);
    }
}
