package com.driveawake.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.animation.DecelerateInterpolator;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Jaagrit design system: colours, type and small builders so every screen looks the same. */
public final class Ui {
    private Ui() {}

    public static final String NAME = "Jaagrit";
    public static final String MOTTO = "Stay awake. Stay alive.";

    // Night-drive palette: deep navy surfaces, saffron accent
    public static final int BG = 0xFF070B14, CARD = 0xFF0F1729, CARD_HI = 0xFF16213A, LINE = 0xFF1E2A42, FIELD = 0xFF0A1120;
    public static final int STROKE = 0xFF22304D;
    public static final int TEXT = 0xFFF8FAFC, MUTED = 0xFF8A97AE, SOFT = 0xFFCBD5E1;
    public static final int BLUE = 0xFF60A5FA, VIOLET = 0xFFA78BFA;
    public static final int AMBER = 0xFFFFA726, SAFFRON = 0xFFFF7A1A, GREEN = 0xFF2DD4A3, RED = 0xFFF43F5E, ERR_TEXT = 0xFFFDA4AF;

    public static final Typeface DISPLAY = Typeface.create("sans-serif-black", Typeface.NORMAL);
    public static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    public static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    public static GradientDrawable rounded(Context c, int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable outlined(Context c, int color, int stroke, int radiusDp) {
        GradientDrawable g = rounded(c, color, radiusDp);
        g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    public static GradientDrawable gradient(Context c, int from, int to, GradientDrawable.Orientation o, int radiusDp) {
        GradientDrawable g = new GradientDrawable(o, new int[]{from, to});
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static LinearLayout.LayoutParams full(Context c, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topMarginDp);
        return lp;
    }

    public static LinearLayout.LayoutParams weight(Context c, int sideMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(c, sideMarginDp); lp.rightMargin = dp(c, sideMarginDp);
        return lp;
    }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** A surface card with a hairline border and a subtle top-to-bottom sheen. */
    public static LinearLayout card(Context c) {
        LinearLayout l = vbox(c);
        GradientDrawable g = gradient(c, CARD_HI, CARD, GradientDrawable.Orientation.TOP_BOTTOM, 22);
        g.setStroke(Math.max(1, dp(c, 1)), STROKE);
        l.setBackground(g);
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        l.setLayoutParams(full(c, 14));
        l.setElevation(dp(c, 2));
        return l;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(sp >= 20 ? DISPLAY : MEDIUM);
        t.setLineSpacing(0, 1.18f);
        return t;
    }

    public static TextView caption(Context c, String s) {
        TextView t = text(c, s, 11, MUTED, true);
        t.setLetterSpacing(0.14f);
        return t;
    }

    /** Big gradient wordmark: the app's name in saffron. */
    public static TextView wordmark(Context c, float sp) {
        TextView t = text(c, NAME, sp, AMBER, false);
        t.setTypeface(DISPLAY);
        t.setLetterSpacing(-0.01f);
        float w = t.getPaint().measureText(NAME);
        t.getPaint().setShader(new LinearGradient(0, 0, w, 0, new int[]{0xFFFFC145, SAFFRON, 0xFFFF4D3A},
            new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        return t;
    }

    public static final int STYLE_PRIMARY = 0, STYLE_SECONDARY = 1, STYLE_DANGER = 2, STYLE_GHOST = 3, STYLE_SUCCESS = 4;

    /** Background with a soft ripple when pressed. */
    public static Drawable pressable(Drawable bg, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), bg, null);
    }

    public static void style(Button b, int style) {
        styleRaw(b, style);
        b.setBackground(pressable(b.getBackground(), style == STYLE_PRIMARY || style == STYLE_SUCCESS ? 0x40FFFFFF : 0x30FFA726));
    }

    private static void styleRaw(Button b, int style) {
        Context c = b.getContext();
        switch (style) {
            case STYLE_PRIMARY:
                b.setBackground(gradient(c, 0xFFFFB238, SAFFRON, GradientDrawable.Orientation.LEFT_RIGHT, 16));
                b.setTextColor(0xFF1A0F02); break;
            case STYLE_DANGER:
                b.setBackground(gradient(c, 0xFFFB7185, 0xFFE11D48, GradientDrawable.Orientation.LEFT_RIGHT, 16));
                b.setTextColor(TEXT); break;
            case STYLE_SUCCESS:
                b.setBackground(gradient(c, 0xFF5EEAD4, 0xFF10B981, GradientDrawable.Orientation.LEFT_RIGHT, 22));
                b.setTextColor(0xFF04211A); break;
            case STYLE_GHOST:
                b.setBackground(outlined(c, 0x00000000, STROKE, 16));
                b.setTextColor(MUTED); break;
            default:
                b.setBackground(outlined(c, CARD_HI, STROKE, 16));
                b.setTextColor(TEXT); break;
        }
    }

    public static Button button(Context c, String label, boolean primary, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(MEDIUM);
        b.setLetterSpacing(0.01f);
        style(b, primary ? STYLE_PRIMARY : STYLE_SECONDARY);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 52));
        b.setLayoutParams(full(c, 10));
        b.setOnClickListener(click);
        return b;
    }

    public static EditText field(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(0xFF5B6A84);
        e.setTextColor(TEXT);
        e.setTextSize(17);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setBackground(outlined(c, FIELD, STROKE, 14));
        int p = dp(c, 14);
        e.setPadding(p, p, p, p);
        e.setLayoutParams(full(c, 10));
        return e;
    }

    /** A pill-shaped status chip: coloured dot + label. Returns {dot, label}. */
    public static TextView[] chip(Context c, LinearLayout parent) {
        LinearLayout pill = hbox(c);
        pill.setBackground(outlined(c, 0x33070B14, 0x33FFFFFF, 30));
        int px = dp(c, 12), py = dp(c, 7);
        pill.setPadding(px, py, px + dp(c, 2), py);
        TextView dot = text(c, "\u25CF", 13, MUTED, false);
        TextView label = text(c, "", 13, TEXT, true);
        label.setPadding(dp(c, 8), 0, 0, 0);
        pill.addView(dot); pill.addView(label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 14);
        pill.setLayoutParams(lp);
        parent.addView(pill);
        return new TextView[]{dot, label};
    }

    /** A small stat tile: grey caption on top, big value below. Returns the value TextView. */
    public static TextView statBox(Context c, LinearLayout row, String caption) {
        LinearLayout box = vbox(c);
        box.setBackground(outlined(c, CARD, STROKE, 18));
        int p = dp(c, 12);
        box.setPadding(p, p + dp(c, 2), p, p + dp(c, 2));
        box.setLayoutParams(weight(c, 4));
        TextView cap = text(c, caption, 10, MUTED, true);
        cap.setLetterSpacing(0.1f);
        box.addView(cap);
        TextView v = text(c, "--", 21, TEXT, true);
        v.setPadding(0, dp(c, 4), 0, 0);
        box.addView(v);
        row.addView(box);
        return v;
    }

    /** Page background: deep navy with a warm saffron glow at the top, like dashboard lights at night. */
    public static Drawable backdrop(Context c) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B1224, BG, BG});
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setColors(new int[]{0x2EFF7A1A, 0x10FF7A1A, 0x00070B14});
        glow.setGradientCenter(0.5f, 0f);
        glow.setGradientRadius(c.getResources().getDisplayMetrics().widthPixels * 0.95f);
        return new LayerDrawable(new Drawable[]{base, glow});
    }

    /** Round tinted badge holding an icon. */
    public static LinearLayout badge(Context c, int icon, int color, int sizeDp) {
        LinearLayout b = vbox(c);
        b.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor((color & 0x00FFFFFF) | 0x24000000);
        g.setStroke(Math.max(1, dp(c, 1)), (color & 0x00FFFFFF) | 0x40000000);
        b.setBackground(g);
        IconView iv = new IconView(c, icon, Math.round(sizeDp * 0.52f));
        iv.setColor(color);
        b.addView(iv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
        b.setLayoutParams(lp);
        return b;
    }

    /** Card heading: tinted icon badge + spaced caption. Returns the caption so it can be changed later. */
    public static TextView header(Context c, LinearLayout card, int icon, int color, String title) {
        LinearLayout row = hbox(c);
        row.addView(badge(c, icon, color, 30));
        TextView t = caption(c, title);
        t.setTextColor(SOFT);
        t.setPadding(dp(c, 10), 0, 0, 0);
        row.addView(t);
        LinearLayout.LayoutParams lp = full(c, 0);
        lp.bottomMargin = dp(c, 10);
        row.setLayoutParams(lp);
        card.addView(row);
        return t;
    }

    /** Big page title with a short saffron underline and a subtitle. */
    public static void pageTitle(Context c, LinearLayout page, String title, String subtitle) {
        TextView t = text(c, title, 30, TEXT, true);
        t.setLetterSpacing(-0.01f);
        page.addView(t);
        View bar = new View(c);
        bar.setBackground(gradient(c, 0xFFFFC145, SAFFRON, GradientDrawable.Orientation.LEFT_RIGHT, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 40), dp(c, 4));
        lp.topMargin = dp(c, 6);
        page.addView(bar, lp);
        TextView sub = text(c, subtitle, 14, MUTED, false);
        sub.setPadding(0, dp(c, 8), 0, dp(c, 2));
        page.addView(sub);
    }

    /** Stat tile: icon badge, big value, caption. Returns the value TextView. */
    public static TextView statTile(Context c, LinearLayout row, int icon, int color, String caption) {
        LinearLayout box = vbox(c);
        GradientDrawable g = gradient(c, CARD_HI, CARD, GradientDrawable.Orientation.TOP_BOTTOM, 20);
        g.setStroke(Math.max(1, dp(c, 1)), STROKE);
        box.setBackground(g);
        int p = dp(c, 14);
        box.setPadding(p, p, p, p);
        box.setLayoutParams(weight(c, 5));
        box.addView(badge(c, icon, color, 32));
        TextView v = text(c, "--", 24, TEXT, true);
        v.setPadding(0, dp(c, 10), 0, 0);
        v.setSingleLine(true);
        box.addView(v);
        TextView cap = text(c, caption, 10, MUTED, true);
        cap.setLetterSpacing(0.12f);
        cap.setPadding(0, dp(c, 2), 0, 0);
        box.addView(cap);
        row.addView(box);
        return v;
    }

    /** Cards rise and fade in one after another when a page opens. */
    public static void animateIn(LinearLayout page) {
        if (android.animation.ValueAnimator.areAnimatorsEnabled() == false) return;
        int n = page.getChildCount();
        for (int i = 0; i < n; i++) {
            View v = page.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(dp(page.getContext(), 18));
            v.animate().alpha(1f).translationY(0).setStartDelay(Math.min(i, 8) * 45L).setDuration(380)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }
}
