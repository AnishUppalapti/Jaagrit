package com.driveawake.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Line icons drawn in code (no image files). All drawn on a 24 x 24 grid. */
public final class IconView extends View {
    public static final int LIVE = 0, SETUP = 1, HISTORY = 2, EYE = 3, TIMER = 4, EYE_CLOSED = 5, CAR = 6,
        SHIELD = 7, BELL = 8, USER = 9, PHONE = 10, BATTERY = 11, ROUTE = 12, GRAPH = 13, WARN = 14, LIST = 15;
    private final int kind;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();

    public IconView(Context c, int kind, int sizeDp) {
        super(c);
        this.kind = kind;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(Ui.MUTED);
        int s = Ui.dp(c, sizeDp);
        setMinimumWidth(s); setMinimumHeight(s);
    }

    public void setColor(int color) { p.setColor(color); invalidate(); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(getSuggestedMinimumWidth(), getSuggestedMinimumHeight());
    }

    private void dot(Canvas c, float x, float y, float r) {
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, r, p);
        p.setStyle(Paint.Style.STROKE);
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()), u = s / 24f;
        p.setStrokeWidth(2f * u);
        path.reset();
        switch (kind) {
            case LIVE:      // gauge arc with a needle
                oval.set(3 * u, 5 * u, 21 * u, 23 * u);
                c.drawArc(oval, 160, 220, false, p);
                c.drawLine(12 * u, 14 * u, 16.5f * u, 9.5f * u, p);
                dot(c, 12 * u, 14 * u, 1.8f * u);
                break;
            case SETUP:     // three sliders
                for (int i = 0; i < 3; i++) {
                    float y = (6 + i * 6) * u, k = (i == 1 ? 15 : 8) * u;
                    c.drawLine(4 * u, y, 20 * u, y, p);
                    dot(c, k, y, 2.4f * u);
                }
                break;
            case HISTORY:   // clock
                c.drawCircle(12 * u, 12 * u, 8.5f * u, p);
                path.moveTo(12 * u, 7.5f * u); path.lineTo(12 * u, 12 * u); path.lineTo(15.5f * u, 14 * u);
                c.drawPath(path, p);
                break;
            case TIMER:     // stopwatch
                c.drawCircle(12 * u, 13.5f * u, 7.5f * u, p);
                c.drawLine(10 * u, 3 * u, 14 * u, 3 * u, p);
                c.drawLine(12 * u, 3 * u, 12 * u, 6 * u, p);
                c.drawLine(12 * u, 13.5f * u, 15 * u, 10.5f * u, p);
                break;
            case EYE_CLOSED: // closed lid with lashes
                path.moveTo(3 * u, 10 * u);
                path.quadTo(12 * u, 18 * u, 21 * u, 10 * u);
                c.drawPath(path, p);
                c.drawLine(12 * u, 14 * u, 12 * u, 18 * u, p);
                c.drawLine(7 * u, 12.8f * u, 5.5f * u, 16 * u, p);
                c.drawLine(17 * u, 12.8f * u, 18.5f * u, 16 * u, p);
                break;
            case CAR:       // car side view
                path.moveTo(3 * u, 16 * u); path.lineTo(3 * u, 12.5f * u); path.lineTo(6 * u, 12 * u);
                path.lineTo(8.5f * u, 7.5f * u); path.lineTo(15.5f * u, 7.5f * u); path.lineTo(18.5f * u, 12 * u);
                path.lineTo(21 * u, 12.8f * u); path.lineTo(21 * u, 16 * u);
                c.drawPath(path, p);
                c.drawLine(9.5f * u, 16 * u, 14.5f * u, 16 * u, p);
                c.drawCircle(7 * u, 16.5f * u, 2.2f * u, p);
                c.drawCircle(17 * u, 16.5f * u, 2.2f * u, p);
                break;
            case SHIELD:    // shield with tick
                path.moveTo(12 * u, 2.5f * u); path.lineTo(19.5f * u, 5.5f * u); path.lineTo(19.5f * u, 11 * u);
                path.quadTo(19.5f * u, 18 * u, 12 * u, 21.5f * u);
                path.quadTo(4.5f * u, 18 * u, 4.5f * u, 11 * u);
                path.lineTo(4.5f * u, 5.5f * u); path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(8.5f * u, 12 * u); path.lineTo(11 * u, 14.5f * u); path.lineTo(15.5f * u, 9.5f * u);
                c.drawPath(path, p);
                break;
            case BELL:
                path.moveTo(5 * u, 17 * u); path.lineTo(19 * u, 17 * u);
                path.quadTo(17 * u, 15 * u, 17 * u, 10.5f * u);
                path.quadTo(17 * u, 5 * u, 12 * u, 5 * u);
                path.quadTo(7 * u, 5 * u, 7 * u, 10.5f * u);
                path.quadTo(7 * u, 15 * u, 5 * u, 17 * u);
                c.drawPath(path, p);
                c.drawLine(12 * u, 2.5f * u, 12 * u, 5 * u, p);
                oval.set(9.5f * u, 17.5f * u, 14.5f * u, 22 * u);
                c.drawArc(oval, 0, 180, false, p);
                break;
            case USER:
                c.drawCircle(12 * u, 8 * u, 4 * u, p);
                oval.set(4.5f * u, 14 * u, 19.5f * u, 28 * u);
                c.drawArc(oval, 180, 180, false, p);
                break;
            case PHONE:     // handset
                path.moveTo(6 * u, 3.5f * u); path.lineTo(9.5f * u, 3.5f * u); path.lineTo(11 * u, 8 * u);
                path.lineTo(8.8f * u, 9.6f * u);
                path.quadTo(10.5f * u, 13.5f * u, 14.4f * u, 15.2f * u);
                path.lineTo(16 * u, 13 * u); path.lineTo(20.5f * u, 14.5f * u); path.lineTo(20.5f * u, 18 * u);
                path.quadTo(20.5f * u, 20.5f * u, 18 * u, 20.5f * u);
                path.quadTo(4 * u, 19.5f * u, 3.5f * u, 6 * u);
                path.quadTo(3.5f * u, 3.5f * u, 6 * u, 3.5f * u);
                c.drawPath(path, p);
                break;
            case BATTERY:
                oval.set(3 * u, 7 * u, 19 * u, 17 * u);
                c.drawRoundRect(oval, 2.5f * u, 2.5f * u, p);
                c.drawLine(21 * u, 10.5f * u, 21 * u, 13.5f * u, p);
                c.drawLine(6.5f * u, 10.5f * u, 6.5f * u, 13.5f * u, p);
                c.drawLine(10 * u, 10.5f * u, 10 * u, 13.5f * u, p);
                break;
            case ROUTE:     // two pins joined by a winding road
                c.drawCircle(6 * u, 5.5f * u, 2.5f * u, p);
                dot(c, 18 * u, 18.5f * u, 2.5f * u);
                path.moveTo(6 * u, 8 * u);
                path.cubicTo(6 * u, 14 * u, 18 * u, 9 * u, 18 * u, 16 * u);
                c.drawPath(path, p);
                break;
            case GRAPH:
                c.drawLine(3.5f * u, 20.5f * u, 20.5f * u, 20.5f * u, p);
                path.moveTo(4 * u, 16 * u); path.lineTo(9 * u, 11 * u); path.lineTo(13 * u, 14 * u); path.lineTo(20 * u, 5.5f * u);
                c.drawPath(path, p);
                dot(c, 20 * u, 5.5f * u, 1.8f * u);
                break;
            case WARN:      // triangle with !
                path.moveTo(12 * u, 3 * u); path.lineTo(21.5f * u, 20 * u); path.lineTo(2.5f * u, 20 * u); path.close();
                c.drawPath(path, p);
                c.drawLine(12 * u, 9.5f * u, 12 * u, 14 * u, p);
                dot(c, 12 * u, 17 * u, 1.3f * u);
                break;
            case LIST:
                for (int i = 0; i < 3; i++) {
                    float y = (6 + i * 6) * u;
                    dot(c, 4.5f * u, y, 1.4f * u);
                    c.drawLine(8.5f * u, y, 20 * u, y, p);
                }
                break;
            default:        // eye
                path.moveTo(2 * u, 12 * u);
                path.quadTo(12 * u, 3 * u, 22 * u, 12 * u);
                path.quadTo(12 * u, 21 * u, 2 * u, 12 * u);
                c.drawPath(path, p);
                c.drawCircle(12 * u, 12 * u, 3.2f * u, p);
                break;
        }
    }
}
