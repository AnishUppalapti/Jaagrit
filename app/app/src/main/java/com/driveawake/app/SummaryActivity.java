package com.driveawake.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Full-screen trip summary. Closes with the X button, the Close button or Back. */
public class SummaryActivity extends Activity {
    public static final String EXTRA_START = "start";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0B1224);
        getWindow().setNavigationBarColor(Ui.BG);
        Logic.Trip t = Store.tripByStart(this, getIntent().getLongExtra(EXTRA_START, -1));
        if (t == null) {
            Toast.makeText(this, "This trip could not be found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.backdrop(this));
        ScrollView scroll = new ScrollView(this);
        LinearLayout p = Ui.vbox(this);
        int pad = Ui.dp(this, 16);
        p.setPadding(pad, pad, pad, pad);
        scroll.addView(p);
        root.addView(scroll);

        // header with X
        LinearLayout head = Ui.hbox(this);
        TextView title = Ui.text(this, "Trip summary", 28, Ui.TEXT, true);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button x = Ui.button(this, "X", false, v -> finish());
        x.setTextSize(20);
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52));
        x.setLayoutParams(xl);
        x.setContentDescription("Close");
        head.addView(x);
        p.addView(head);

        // rating
        Logic.Rating r = Logic.ratingFor(t.level());
        LinearLayout rc = Ui.card(this);
        rc.setBackground(Ui.gradient(this, (r.color & 0x00FFFFFF) | 0x55000000, r.bg,
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR, 24));
        Ui.header(this, rc, IconView.SHIELD, r.color, "TRIP RATING");
        TextView rt = Ui.text(this, r.title, 30, r.color, true);
        rt.setTypeface(Ui.DISPLAY);
        rc.addView(rt);
        rc.addView(Ui.text(this, r.message, 15, Ui.TEXT, false));
        p.addView(rc);

        // when
        LinearLayout wc = Ui.card(this);
        Ui.header(this, wc, IconView.HISTORY, Ui.BLUE, "WHEN");
        wc.addView(Ui.text(this, "Started " + Logic.fmt(t.startMs, "dd MMM yyyy, hh:mm a"), 16, Ui.TEXT, true));
        wc.addView(Ui.text(this, "Ended " + Logic.fmt(t.endMs, "hh:mm a"), 15, Ui.MUTED, false));
        wc.addView(Ui.text(this, t.minutes + " min", 22, Ui.AMBER, true));
        p.addView(wc);

        // stats
        LinearLayout r1 = Ui.hbox(this), r2 = Ui.hbox(this), r3 = Ui.hbox(this);
        r1.setLayoutParams(Ui.full(this, 12)); r2.setLayoutParams(Ui.full(this, 8)); r3.setLayoutParams(Ui.full(this, 8));
        Ui.statTile(this, r1, IconView.LIVE, Ui.AMBER, "AVG FATIGUE").setText(t.avg + "/100");
        Ui.statTile(this, r1, IconView.GRAPH, Ui.SAFFRON, "PEAK FATIGUE").setText(t.peak + "/100");
        Ui.statTile(this, r2, IconView.EYE_CLOSED, Ui.VIOLET, "TIRED (40+)").setText(t.tiredMin + " min");
        Ui.statTile(this, r2, IconView.WARN, Ui.RED, "DANGER (70+)").setText(t.dangerMin + " min");
        Ui.statTile(this, r3, IconView.BELL, Ui.BLUE, "ALERT SMS").setText(String.valueOf(t.alerts));
        TextView drv = Ui.statTile(this, r3, IconView.USER, Ui.GREEN, "DRIVER");
        drv.setText(Logic.driverOrDefault(t.driver));
        drv.setTextSize(18);
        p.addView(r1); p.addView(r2); p.addView(r3);

        // graph
        LinearLayout gc = Ui.card(this);
        Ui.header(this, gc, IconView.GRAPH, Ui.AMBER, "FATIGUE DURING THE TRIP");
        GraphView g = new GraphView(this);
        g.setEmptyText("Trip too short for a graph");
        g.setValues(t.points);
        g.setLayoutParams(Ui.full(this, 8));
        gc.addView(g);
        gc.addView(Ui.text(this, "Each step is 30 seconds. Yellow band = tired, red band = danger.", 12, Ui.MUTED, false));
        p.addView(gc);

        // route
        LinearLayout lc = Ui.card(this);
        Ui.header(this, lc, IconView.ROUTE, Ui.GREEN, "ROUTE");
        boolean any = false;
        if (t.startLoc.startsWith("https://")) { lc.addView(Ui.button(this, "Open start point in Maps", false, v -> openLink(t.startLoc))); any = true; }
        if (t.endLoc.startsWith("https://")) { lc.addView(Ui.button(this, "Open end point in Maps", false, v -> openLink(t.endLoc))); any = true; }
        if (!any) lc.addView(Ui.text(this, "Location was not available for this trip (phone location was off).", 14, Ui.MUTED, false));
        p.addView(lc);

        p.addView(Ui.button(this, "Share summary", true, v -> {
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Logic.tripSummaryText(t));
            startActivity(Intent.createChooser(s, "Share trip summary"));
        }));
        p.addView(Ui.button(this, "Close", false, v -> finish()));
        TextView foot = Ui.text(this, " ", 8, Ui.MUTED, false);
        foot.setGravity(Gravity.CENTER);
        p.addView(foot);
        setContentView(root);
        Ui.animateIn(p);
    }

    private void openLink(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Toast.makeText(this, "No maps or browser app found.", Toast.LENGTH_SHORT).show(); }
    }
}
