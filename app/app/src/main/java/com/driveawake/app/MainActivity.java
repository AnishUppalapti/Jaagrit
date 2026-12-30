package com.driveawake.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 1, REQ_BT = 2;
    private static final String VERSION = "Jaagrit v8.2  \u00B7  Stay awake. Stay alive.";

    private ScrollView scroll;
    private LinearLayout pageLive, pageSetup, pageHistory;
    private LinearLayout tabLive, tabSetup, tabHistory;
    private final IconView[] tabIcons = new IconView[3];
    private final TextView[] tabLabels = new TextView[3];
    private int tab = 0;

    // Live tab
    private TextView connDot, connText, greetText, protectTitle, protectSub, levelText, predText, tripText;
    private IconView heroEye;
    private android.animation.ObjectAnimator eyePulse;
    private Button connBtn, protectBtn, tripBtn, lastSummaryBtn;
    private GaugeView gauge;
    private LinearLayout heroCard;
    private LinearLayout fixCard, fixList;
    private TextView stBlink, stDur, stClosed, stDrive;
    private GraphView graph;

    // Setup tab
    private EditText nameField, cName, cNumber;
    private TextView contactsCap, contactMsg, noContacts;
    private LinearLayout contactList;
    private Switch voiceSw, callSw;

    // History tab
    private TextView totTrips, totAlerts, lastAlertV;
    private LinearLayout tripList, eventList;

    // "I'M OKAY" overlay
    private FrameLayout overlay;
    private TextView overlayTitle;

    private final Runnable refresher = this::refreshLive;

    // ============================================================ set up

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0B1224);
        getWindow().setNavigationBarColor(Ui.BG);

        FrameLayout root = new FrameLayout(this);
        root.setBackground(Ui.backdrop(this));

        LinearLayout column = Ui.vbox(this);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        column.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        column.addView(buildTabs());
        root.addView(column);

        pageLive = buildLive();
        pageSetup = buildSetup();
        pageHistory = buildHistory();
        root.addView(buildOverlay());
        setContentView(root);
        showTab(0);

        // If protection was on before (for example the phone restarted the app), turn it back on.
        if (Store.wantsProtection(this) && !Hub.running && hasBluetoothPermission()) startProtection();
    }

    @Override protected void onResume() {
        super.onResume();
        Hub.listen(refresher);
        showTab(tab);
    }

    @Override protected void onPause() {
        Hub.unlisten(refresher);
        super.onPause();
    }

    private LinearLayout page() {
        LinearLayout p = Ui.vbox(this);
        int pad = Ui.dp(this, 16);
        p.setPadding(pad, pad, pad, pad);
        return p;
    }

    private View buildTabs() {
        LinearLayout bar = Ui.hbox(this);
        android.graphics.drawable.GradientDrawable bg = Ui.gradient(this, 0xFF141E36, 0xFF0D1528, android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, 26);
        bg.setStroke(Math.max(1, Ui.dp(this, 1)), Ui.STROKE);
        bar.setBackground(bg);
        bar.setElevation(Ui.dp(this, 10));
        int p = Ui.dp(this, 6);
        bar.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        int m = Ui.dp(this, 12);
        lp.setMargins(m, Ui.dp(this, 4), m, m);
        bar.setLayoutParams(lp);
        tabLive = tabButton("Live", IconView.LIVE, 0);
        tabSetup = tabButton("Setup", IconView.SETUP, 1);
        tabHistory = tabButton("History", IconView.HISTORY, 2);
        bar.addView(tabLive); bar.addView(tabSetup); bar.addView(tabHistory);
        return bar;
    }

    private LinearLayout tabButton(String label, int icon, int index) {
        LinearLayout t = Ui.vbox(this);
        t.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 7);
        t.setPadding(p, p, p, p);
        IconView iv = new IconView(this, icon, 24);
        TextView tv = Ui.text(this, label, 12, Ui.MUTED, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, Ui.dp(this, 3), 0, 0);
        t.addView(iv); t.addView(tv);
        tabIcons[index] = iv; tabLabels[index] = tv;
        t.setLayoutParams(Ui.weight(this, 4));
        t.setOnClickListener(v -> showTab(index));
        return t;
    }

    private void showTab(int i) {
        tab = i;
        scroll.removeAllViews();
        scroll.addView(i == 0 ? pageLive : i == 1 ? pageSetup : pageHistory);
        scroll.scrollTo(0, 0);
        LinearLayout[] tabs = {tabLive, tabSetup, tabHistory};
        for (int k = 0; k < 3; k++) {
            boolean on = k == i;
            tabs[k].setBackground(Ui.pressable(on ? Ui.outlined(this, 0x24FFA726, 0x55FFA726, 20) : Ui.rounded(this, 0x00000000, 20), 0x30FFA726));
            tabIcons[k].setColor(on ? Ui.AMBER : Ui.MUTED);
            tabLabels[k].setTextColor(on ? Ui.AMBER : Ui.MUTED);
        }
        if (i == 1) refreshSetup();      // name, switches and contacts
        if (i == 2) refreshHistory();
        refreshLive();
        Ui.animateIn(i == 0 ? pageLive : i == 1 ? pageSetup : pageHistory);
    }

    // ============================================================ Live tab

    private LinearLayout buildLive() {
        LinearLayout p = page();
        // Hero: wordmark, motto and live connection chip
        heroCard = Ui.vbox(this);
        heroCard.setBackground(Ui.gradient(this, 0xFF1C2B52, 0xFF0B1122, android.graphics.drawable.GradientDrawable.Orientation.TL_BR, 26));
        int hp = Ui.dp(this, 22);
        heroCard.setPadding(hp, hp, hp, hp);
        heroCard.setElevation(Ui.dp(this, 4));
        greetText = Ui.caption(this, "");
        greetText.setTextColor(Ui.MUTED);
        greetText.setPadding(0, 0, 0, Ui.dp(this, 8));
        heroCard.addView(greetText);
        LinearLayout brand = Ui.hbox(this);
        LinearLayout eyeBadge = Ui.badge(this, IconView.EYE, Ui.AMBER, 46);
        heroEye = (IconView) eyeBadge.getChildAt(0);
        brand.addView(eyeBadge);
        eyePulse = android.animation.ObjectAnimator.ofPropertyValuesHolder(eyeBadge,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f));
        eyePulse.setDuration(1400);
        eyePulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        eyePulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        TextView mark = Ui.wordmark(this, 36);
        mark.setPadding(Ui.dp(this, 10), 0, 0, 0);
        brand.addView(mark);
        heroCard.addView(brand);
        TextView motto = Ui.text(this, Ui.MOTTO, 15, Ui.SOFT, true);
        motto.setLetterSpacing(0.04f);
        motto.setPadding(0, Ui.dp(this, 2), 0, 0);
        heroCard.addView(motto);
        TextView[] chip = Ui.chip(this, heroCard);
        connDot = chip[0]; connText = chip[1];
        connBtn = Ui.button(this, "", false, v -> fixConnection());
        heroCard.addView(connBtn);
        p.addView(heroCard);

        LinearLayout prot = Ui.card(this);
        Ui.header(this, prot, IconView.SHIELD, Ui.GREEN, "PROTECTION");
        protectTitle = Ui.text(this, "", 18, Ui.TEXT, true);
        protectSub = Ui.text(this, "", 14, Ui.MUTED, false);
        protectBtn = Ui.button(this, "", true, v -> toggleProtection());
        prot.addView(protectTitle); prot.addView(protectSub); prot.addView(protectBtn);
        p.addView(prot);

        fixCard = Ui.card(this);
        Ui.header(this, fixCard, IconView.WARN, Ui.RED, "PLEASE FIX");
        fixList = Ui.vbox(this);
        fixCard.addView(fixList);
        p.addView(fixCard);

        LinearLayout sc = Ui.card(this);
        Ui.header(this, sc, IconView.LIVE, Ui.AMBER, "LIVE FATIGUE");
        gauge = new GaugeView(this);
        gauge.setLayoutParams(Ui.full(this, 4));
        sc.addView(gauge);
        levelText = Ui.text(this, "Waiting for the glasses", 17, Ui.MUTED, true);
        levelText.setGravity(Gravity.CENTER);
        sc.addView(levelText);
        LinearLayout ewBox = Ui.vbox(this);
        ewBox.setBackground(Ui.outlined(this, Ui.FIELD, Ui.STROKE, 16));
        int ep = Ui.dp(this, 14);
        ewBox.setPadding(ep, ep, ep, ep);
        ewBox.setLayoutParams(Ui.full(this, 14));
        Ui.header(this, ewBox, IconView.GRAPH, Ui.BLUE, "EARLY WARNING");
        predText = Ui.text(this, "", 15, Ui.SOFT, false);
        ewBox.addView(predText);
        sc.addView(ewBox);
        p.addView(sc);

        LinearLayout r1 = Ui.hbox(this), r2 = Ui.hbox(this);
        r1.setLayoutParams(Ui.full(this, 14)); r2.setLayoutParams(Ui.full(this, 10));
        stBlink = Ui.statTile(this, r1, IconView.EYE, Ui.AMBER, "BLINKS / MIN");
        stDur = Ui.statTile(this, r1, IconView.TIMER, Ui.BLUE, "AVG BLINK");
        stClosed = Ui.statTile(this, r2, IconView.EYE_CLOSED, Ui.VIOLET, "EYES CLOSED");
        stDrive = Ui.statTile(this, r2, IconView.CAR, Ui.GREEN, "DRIVING");
        p.addView(r1); p.addView(r2);

        LinearLayout g = Ui.card(this);
        Ui.header(this, g, IconView.GRAPH, Ui.AMBER, "LAST 10 MINUTES");
        graph = new GraphView(this);
        graph.setLayoutParams(Ui.full(this, 8));
        g.addView(graph);
        p.addView(g);

        LinearLayout trip = Ui.card(this);
        Ui.header(this, trip, IconView.ROUTE, Ui.SAFFRON, "TRIP");
        tripText = Ui.text(this, "", 15, Ui.TEXT, false);
        trip.addView(tripText);
        tripBtn = Ui.button(this, "", true, v -> toggleTrip());
        trip.addView(tripBtn);
        lastSummaryBtn = Ui.button(this, "View last trip summary", false, v -> {
            List<Logic.Trip> t = Store.trips(this);
            if (t.isEmpty()) toast("No trips yet. Start a trip first.");
            else openSummary(t.get(0).startMs);
        });
        trip.addView(lastSummaryBtn);
        p.addView(trip);

        p.addView(Ui.button(this, "Send a test alert", false, v -> testAlert()));
        TextView foot = Ui.text(this, VERSION, 12, Ui.MUTED, false);
        foot.setGravity(Gravity.CENTER);
        foot.setLayoutParams(Ui.full(this, 16));
        p.addView(foot);
        return p;
    }

    private void refreshLive() {
        refreshOverlay();
        if (pageLive == null) return;
        long now = System.currentTimeMillis();
        int c = Hub.conn;
        boolean stale = c == Hub.C_CONNECTED && now - Hub.lastStatusMs > 15_000;
        connText.setText(stale ? "Connected - waiting for data" : DriveService.connText(c));
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String who = Store.driverName(this);
        String hello = hr < 5 ? "DRIVING LATE" : hr < 12 ? "GOOD MORNING" : hr < 17 ? "GOOD AFTERNOON" : "GOOD EVENING";
        greetText.setText(who.isEmpty() ? hello : hello + ", " + who.toUpperCase(java.util.Locale.ROOT));
        boolean glow = c == Hub.C_CONNECTED && Hub.running;
        heroEye.setColor(glow ? Ui.GREEN : Ui.AMBER);
        if (glow && !eyePulse.isStarted() && android.animation.ValueAnimator.areAnimatorsEnabled()) eyePulse.start();
        else if (!glow && eyePulse.isStarted()) { eyePulse.cancel(); ((View) heroEye.getParent()).setScaleX(1f); ((View) heroEye.getParent()).setScaleY(1f); }
        connDot.setTextColor(c == Hub.C_CONNECTED ? Ui.GREEN
            : (c == Hub.C_SEARCHING || c == Hub.C_CONNECTING || c == Hub.C_NOT_FOUND) ? Ui.AMBER
            : c == Hub.C_STOPPED ? Ui.MUTED : Ui.RED);
        if (c == Hub.C_BT_OFF) { connBtn.setText("Turn on Bluetooth"); connBtn.setVisibility(View.VISIBLE); }
        else if (c == Hub.C_NO_PERMISSION) { connBtn.setText("Allow Bluetooth"); connBtn.setVisibility(View.VISIBLE); }
        else if (c == Hub.C_NOT_FOUND) { connBtn.setText("Help - glasses not found"); connBtn.setVisibility(View.VISIBLE); }
        else connBtn.setVisibility(View.GONE);

        if (Hub.running) {
            protectTitle.setText("Protection is ON");
            protectSub.setText("Keeps working when you close the app or lock the phone.");
            protectBtn.setText("Stop protection");
            Ui.style(protectBtn, Ui.STYLE_SECONDARY);
            protectTitle.setTextColor(Ui.GREEN);
        } else {
            protectTitle.setText("Protection is OFF");
            protectSub.setText("Switch on your glasses, then start protection.");
            protectBtn.setText("Start protection");
            Ui.style(protectBtn, Ui.STYLE_PRIMARY);
            protectTitle.setTextColor(Ui.TEXT);
        }

        refreshFixes();

        Logic.Status st = Hub.latest;
        boolean live = st != null && Hub.running && now - Hub.lastStatusMs < 30_000;
        if (live) {
            Logic.Level lv = Logic.levelFor(st.score);
            gauge.setScore(st.score, lv.color);
            levelText.setText(lv.label); levelText.setTextColor(lv.color);
            stBlink.setText(String.valueOf(st.blinksPerMin));
            stDur.setText(st.avgBlinkMs + " ms");
            stClosed.setText(st.perclos + " %");
            stDrive.setText(st.driveMin + " min");
        } else {
            gauge.setScore(-1, Ui.MUTED);
            levelText.setText(Hub.running ? "Waiting for data from the glasses" : "Start protection to see your score");
            levelText.setTextColor(Ui.MUTED);
            for (TextView t : new TextView[]{stBlink, stDur, stClosed, stDrive}) t.setText("--");
        }
        Logic.Prediction pr = Hub.prediction;
        if (!live || pr == null) { predText.setText("Appears after 2 minutes of driving"); predText.setTextColor(Ui.MUTED); }
        else {
            predText.setText(pr.text);
            predText.setTextColor(pr.kind == Logic.T_DANGER ? Ui.RED : pr.kind == Logic.T_RISING ? Ui.AMBER : Ui.SOFT);
        }
        graph.setValues(Hub.recentScores());

        Logic.TripTracker t = Hub.trip;
        if (t != null) {
            tripText.setText("Trip in progress - " + t.minutesSoFar(now) + " min   |   Avg " + t.avg() + "   |   Peak " + t.peak);
            tripBtn.setText("End trip");
            Ui.style(tripBtn, Ui.STYLE_DANGER);
            tripBtn.setEnabled(true);
        } else {
            tripText.setText(Hub.running ? "No trip in progress. Start one when you begin driving."
                : "Start protection first, then start a trip.");
            tripBtn.setText("Start trip");
            Ui.style(tripBtn, Hub.running ? Ui.STYLE_PRIMARY : Ui.STYLE_GHOST);
            tripBtn.setEnabled(Hub.running);
        }
    }

    /** "Please fix" list: everything that would stop an alert from working properly. */
    private String lastFixKey = null;

    private void refreshFixes() {
        List<String[]> fixes = new ArrayList<>();      // {message, button label, action id}
        if (Store.contacts(this).isEmpty()) fixes.add(new String[]{"No emergency contacts saved. Nobody will get an SMS.", "Add contacts", "setup"});
        if (!granted(Manifest.permission.SEND_SMS)) fixes.add(new String[]{"SMS permission is off, so alerts cannot be sent.", "Allow SMS", "perms"});
        if (Store.autoCallOn(this) && !granted(Manifest.permission.CALL_PHONE))
            fixes.add(new String[]{"Phone call permission is off, so auto-call cannot work.", "Allow calls", "perms"});
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS))
            fixes.add(new String[]{"Notifications are off, so you won't see the I'M OKAY button when the app is closed.", "Allow notifications", "perms"});
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION))
            fixes.add(new String[]{"Location permission is off. The SMS won't include your location.", "Allow location", "perms"});
        else if (!locationOn())
            fixes.add(new String[]{"Phone location (GPS) is switched off. The SMS won't include your location.", "Turn on location", "gps"});
        if (!ignoringBatteryOptimizations())
            fixes.add(new String[]{"Battery saver may stop Jaagrit in the background.", "Allow background running", "battery"});

        StringBuilder key = new StringBuilder();
        for (String[] f : fixes) key.append(f[0]).append('|');
        if (key.toString().equals(lastFixKey)) return;      // unchanged: don't rebuild (keeps buttons tappable)
        lastFixKey = key.toString();

        fixList.removeAllViews();
        for (String[] f : fixes) {
            TextView t = Ui.text(this, f[0], 14, Ui.ERR_TEXT, false);
            t.setLayoutParams(Ui.full(this, fixList.getChildCount() == 0 ? 6 : 14));
            fixList.addView(t);
            final String action = f[2];
            fixList.addView(Ui.button(this, f[1], false, v -> runFix(action)));
        }
        fixCard.setVisibility(fixes.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void runFix(String action) {
        switch (action) {
            case "setup": showTab(1); break;
            case "perms": askPermissions(); break;
            case "gps": startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); break;
            case "battery": askBatteryExemption(); break;
            default: break;
        }
    }

    // ============================================================ protection, permissions, Bluetooth

    private boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    private boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31) return granted(Manifest.permission.BLUETOOTH_SCAN) && granted(Manifest.permission.BLUETOOTH_CONNECT);
        return granted(Manifest.permission.ACCESS_FINE_LOCATION);
    }

    private boolean locationOn() {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= 28) return lm.isLocationEnabled();
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    private boolean ignoringBatteryOptimizations() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void askBatteryExemption() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private boolean permsFromButton = false;

    /** "Check app permissions" button: always tells the user the result. */
    private void checkPermissionsButton() {
        permsFromButton = true;
        askPermissions();
    }

    /** Names of permissions that are still off, in plain words. */
    private String missingPermissionNames() {
        List<String> off = new ArrayList<>();
        if (!hasBluetoothPermission()) off.add("Nearby devices (Bluetooth)");
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) off.add("Location");
        if (!granted(Manifest.permission.SEND_SMS)) off.add("SMS");
        if (!granted(Manifest.permission.CALL_PHONE)) off.add("Phone (for the auto-call)");
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) off.add("Notifications");
        if (!ignoringBatteryOptimizations()) off.add("Background running (battery)");
        return android.text.TextUtils.join("\n\u2022 ", off);
    }

    private void reportPermissions() {
        String off = missingPermissionNames();
        if (off.isEmpty()) dialog("All set", "Every permission Jaagrit needs is allowed. Alerts, SMS and the auto-call will work.", "OK", null, null);
        else dialog("Still turned off", "These are not allowed yet:\n\u2022 " + off + "\n\nAlerts may not work fully until you allow them.",
            "Open Settings", () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))), "Later");
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) { need.add(Manifest.permission.BLUETOOTH_SCAN); need.add(Manifest.permission.BLUETOOTH_CONNECT); }
        need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        need.add(Manifest.permission.SEND_SMS);
        need.add(Manifest.permission.CALL_PHONE);
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS);
        List<String> missing = new ArrayList<>();
        boolean blocked = false;
        for (String p : need) if (!granted(p)) {
            missing.add(p);
            if (Store.askedBefore(this, p) && !shouldShowRequestPermissionRationale(p)) blocked = true;
        }
        if (missing.isEmpty()) {
            refreshLive();
            if (permsFromButton) { permsFromButton = false; reportPermissions(); }
            return;
        }
        if (blocked) {
            dialog("Permission needed", "Some permissions were turned off. Open Settings > Permissions and allow "
                + "Nearby devices, Location, SMS, Phone and Notifications for Jaagrit.", "Open Settings",
                () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))), "Cancel");
            permsFromButton = false;
            return;
        }
        for (String p : missing) Store.markAsked(this, p);
        requestPermissions(missing.toArray(new String[0]), REQ_PERMS);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERMS) return;
        if (Store.wantsProtection(this) || pendingStart) {
            pendingStart = false;
            if (hasBluetoothPermission()) startProtection();
            else dialog("Bluetooth permission needed", "Jaagrit needs the Nearby devices (Bluetooth) permission to talk to your glasses.",
                "Try again", this::askPermissions, "Cancel");
        }
        refreshLive();
        if (permsFromButton) { permsFromButton = false; reportPermissions(); }
    }

    private boolean pendingStart;

    private void toggleProtection() {
        if (Hub.running) {
            if (Hub.trip != null) dialog("Stop protection?", "This also ends the trip in progress and shows its summary.",
                "Stop", this::stopProtection, "Keep running");
            else stopProtection();
            return;
        }
        if (!hasBluetoothPermission() || missingAny()) { pendingStart = true; askPermissions(); return; }
        startProtection();
    }

    private boolean missingAny() {
        String[] important = {Manifest.permission.SEND_SMS, Manifest.permission.CALL_PHONE, Manifest.permission.ACCESS_FINE_LOCATION};
        for (String p : important) if (!granted(p) && !Store.askedBefore(this, p)) return true;
        return Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) && !Store.askedBefore(this, Manifest.permission.POST_NOTIFICATIONS);
    }

    private void startProtection() {
        Intent i = new Intent(this, DriveService.class).setAction(DriveService.ACT_START);
        try { startForegroundService(i); }
        catch (Exception e) { toast("Could not start protection. Open the app and try again."); }
    }

    private void stopProtection() {
        DriveService s = DriveService.get();
        if (s == null) { Store.setWantsProtection(this, false); refreshLive(); return; }
        Logic.Trip t = s.stopProtection();
        if (t != null) openSummary(t.startMs);
    }

    private void fixConnection() {
        int c = Hub.conn;
        if (c == Hub.C_BT_OFF) {
            try { startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_BT); }
            catch (SecurityException e) { askPermissions(); }
        } else if (c == Hub.C_NO_PERMISSION) {
            pendingStart = true;
            askPermissions();
        } else if (c == Hub.C_NOT_FOUND) {
            String extra = (Build.VERSION.SDK_INT < 31 && !locationOn())
                ? "\n\n- On this phone, Location (GPS) must be ON to find Bluetooth devices." : "";
            dialog("Glasses not found", "- Switch on the glasses (the pocket box).\n- Keep the phone within 2-3 metres.\n"
                + "- Make sure no other phone is connected to the glasses." + extra + "\n\nJaagrit keeps searching automatically.", "OK", null, null);
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BT && res != RESULT_OK) toast("Bluetooth is still off. Jaagrit can't reach your glasses.");
    }

    // ============================================================ trips and test alert

    private void toggleTrip() {
        DriveService s = DriveService.get();
        if (s == null) { toast("Start protection first."); return; }
        if (Hub.trip == null) s.startTrip();
        else {
            Logic.Trip t = s.endTrip();
            if (t != null) openSummary(t.startMs);
        }
        refreshLive();
    }

    private void openSummary(long startMs) {
        startActivity(new Intent(this, SummaryActivity.class).putExtra(SummaryActivity.EXTRA_START, startMs));
    }

    private void testAlert() {
        DriveService s = DriveService.get();
        if (s == null) { toast("Start protection first."); return; }
        List<Store.Contact> cs = Store.contacts(this);
        if (cs.isEmpty()) { dialog("No emergency contacts", "Add at least one emergency contact in Setup first.", "Go to Setup", () -> showTab(1), "Cancel"); return; }
        String call = Store.autoCallOn(this)
            ? "\n\nIt will then CALL " + cs.get(0).name + " unless you tap I'M OKAY within 10 seconds." : "";
        dialog("Send a test alert?", "This sends a TEST SMS to " + cs.size() + " contact(s)." + call, "Send test", () -> s.triggerAlert(true), "Cancel");
    }

    // ============================================================ "I'M OKAY" overlay

    private View buildOverlay() {
        overlay = new FrameLayout(this);
        overlay.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xF57F1D1D, 0xF5070B14}));
        overlay.setClickable(true);
        LinearLayout box = Ui.vbox(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 24);
        box.setPadding(p, p, p, p);
        TextView warn = Ui.text(this, "DROWSINESS ALERT", 15, 0xFFFDA4AF, true);
        warn.setLetterSpacing(0.2f);
        warn.setGravity(Gravity.CENTER);
        overlayTitle = Ui.text(this, "", 30, Ui.TEXT, true);
        overlayTitle.setGravity(Gravity.CENTER);
        TextView sub = Ui.text(this, "Your glasses detected you falling asleep.\nAre you awake? Tap I'M OKAY to cancel the call.", 16, Ui.SOFT, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        Button ok = Ui.button(this, "I'M OKAY", false, v -> {
            DriveService s = DriveService.get();
            if (s != null) s.cancelCountdown(true);
        });
        Ui.style(ok, Ui.STYLE_SUCCESS);
        ok.setTextSize(28);
        ok.setTypeface(Ui.DISPLAY);
        // gentle pulse so it is easy to find
        android.animation.ObjectAnimator px = android.animation.ObjectAnimator.ofFloat(ok, "scaleX", 1f, 1.05f);
        android.animation.ObjectAnimator py = android.animation.ObjectAnimator.ofFloat(ok, "scaleY", 1f, 1.05f);
        for (android.animation.ObjectAnimator a : new android.animation.ObjectAnimator[]{px, py}) {
            a.setDuration(600); a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE); a.start();
        }
        ok.setMinHeight(Ui.dp(this, 110));
        LinearLayout alarm = Ui.badge(this, IconView.WARN, 0xFFFDA4AF, 84);
        LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) alarm.getLayoutParams();
        alp.gravity = Gravity.CENTER_HORIZONTAL;
        alp.bottomMargin = Ui.dp(this, 18);
        box.addView(alarm);
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            android.animation.ObjectAnimator ring = android.animation.ObjectAnimator.ofPropertyValuesHolder(alarm,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.15f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.15f));
            ring.setDuration(500);
            ring.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            ring.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            ring.start();
        }
        box.addView(warn); box.addView(overlayTitle); box.addView(sub); box.addView(ok);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(box, lp);
        overlay.setVisibility(View.GONE);
        return overlay;
    }

    private void refreshOverlay() {
        if (overlay == null) return;
        boolean on = Hub.countdown >= 0;
        overlay.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) overlayTitle.setText("Calling " + Hub.countdownName + "\nin " + Hub.countdown + " s");
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(on); setTurnScreenOn(on); }
    }

    // ============================================================ Setup tab

    private LinearLayout buildSetup() {
        LinearLayout p = page();
        Ui.pageTitle(this, p, "Setup", "Who you are, who to call, and how Jaagrit warns you.");

        LinearLayout nc = Ui.card(this);
        Ui.header(this, nc, IconView.USER, Ui.AMBER, "DRIVER NAME");
        nc.addView(Ui.text(this, "Used in the alert SMS and trip summaries.", 14, Ui.MUTED, false));
        nameField = Ui.field(this, "Your name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nc.addView(nameField);
        nc.addView(Ui.button(this, "Save name", true, v -> {
            Store.setDriverName(this, nameField.getText().toString());
            toast("Name saved");
        }));
        p.addView(nc);

        LinearLayout cc = Ui.card(this);
        contactsCap = Ui.header(this, cc, IconView.PHONE, Ui.GREEN, "");
        cc.addView(Ui.text(this, "Everyone here gets an SMS with the driver's live location. The one marked AUTO-CALL is phoned if you don't tap I'M OKAY. Tap any contact to make it the auto-call contact or to remove it.", 14, Ui.MUTED, false));
        noContacts = Ui.text(this, "No contacts yet.", 15, Ui.ERR_TEXT, false);
        noContacts.setLayoutParams(Ui.full(this, 8));
        cc.addView(noContacts);
        contactList = Ui.vbox(this);
        cc.addView(contactList);
        cName = Ui.field(this, "Contact name, e.g. Dad", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        cNumber = Ui.field(this, "Mobile number, e.g. 98765 43210", InputType.TYPE_CLASS_PHONE);
        cc.addView(cName); cc.addView(cNumber);
        contactMsg = Ui.text(this, "", 14, Ui.ERR_TEXT, false);
        cc.addView(contactMsg);
        cc.addView(Ui.button(this, "Add contact", true, v -> addContact()));
        p.addView(cc);

        LinearLayout sc = Ui.card(this);
        Ui.header(this, sc, IconView.BELL, Ui.SAFFRON, "ALERTS");
        voiceSw = makeSwitch("Voice warnings (\"You seem tired...\")", Store.voiceOn(this), on -> Store.setVoiceOn(this, on));
        callSw = makeSwitch("Auto-call my AUTO-CALL contact if I don't tap I'M OKAY within 10 s", Store.autoCallOn(this), on -> {
            Store.setAutoCallOn(this, on);
            if (on && !granted(Manifest.permission.CALL_PHONE)) askPermissions();
        });
        sc.addView(voiceSw); sc.addView(callSw);
        p.addView(sc);

        LinearLayout bc = Ui.card(this);
        Ui.header(this, bc, IconView.BATTERY, Ui.BLUE, "BACKGROUND RUNNING");
        bc.addView(Ui.text(this, "Some phones (Xiaomi, Vivo, Oppo, Realme, Samsung) stop apps to save battery. Allow Jaagrit to run in the background so it keeps protecting you with the app closed.", 14, Ui.MUTED, false));
        bc.addView(Ui.button(this, "Allow background running", false, v -> {
            if (ignoringBatteryOptimizations()) toast("Already allowed");
            else askBatteryExemption();
        }));
        bc.addView(Ui.button(this, "Check app permissions", false, v -> checkPermissionsButton()));
        p.addView(bc);
        return p;
    }

    private interface OnToggle { void set(boolean on); }

    private Switch makeSwitch(String label, boolean value, OnToggle t) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(Ui.TEXT);
        s.setTextSize(15);
        s.setChecked(value);
        s.setLayoutParams(Ui.full(this, 12));
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new android.content.res.ColorStateList(states, new int[]{Ui.AMBER, 0xFF94A3B8}));
        s.setTrackTintList(new android.content.res.ColorStateList(states, new int[]{0x88FF7A1A, 0xFF334155}));
        int sp = Ui.dp(this, 12);
        s.setPadding(sp, sp, sp, sp);
        s.setBackground(Ui.outlined(this, Ui.FIELD, Ui.STROKE, 16));
        s.setOnCheckedChangeListener((b, on) -> t.set(on));
        return s;
    }

    private void refreshSetup() {
        nameField.setText(Store.driverName(this));
        voiceSw.setChecked(Store.voiceOn(this));
        callSw.setChecked(Store.autoCallOn(this));
        refreshContacts();
    }

    /** Only the contact list, so a name being typed is not wiped. */
    private void refreshContacts() {
        List<Store.Contact> cs = Store.contacts(this);
        contactsCap.setText("EMERGENCY CONTACTS (" + cs.size() + "/" + Store.MAX_CONTACTS + ")");
        noContacts.setVisibility(cs.isEmpty() ? View.VISIBLE : View.GONE);
        contactList.removeAllViews();
        for (int i = 0; i < cs.size(); i++) {
            final int index = i;
            Store.Contact k = cs.get(i);
            LinearLayout row = Ui.hbox(this);
            row.setBackground(Ui.pressable(Ui.outlined(this, Ui.FIELD, Ui.STROKE, 16), 0x30FFA726));
            int pd = Ui.dp(this, 12);
            row.setPadding(pd, pd, pd, pd);
            row.setLayoutParams(Ui.full(this, 8));
            TextView av = Ui.text(this, k.name.isEmpty() ? "?" : k.name.substring(0, 1).toUpperCase(java.util.Locale.ROOT), 18, i == 0 ? 0xFF1A0F02 : Ui.TEXT, true);
            av.setTypeface(Ui.DISPLAY);
            av.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable avBg = i == 0
                ? Ui.gradient(this, 0xFFFFC145, Ui.SAFFRON, android.graphics.drawable.GradientDrawable.Orientation.TL_BR, 0)
                : new android.graphics.drawable.GradientDrawable();
            avBg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            if (i != 0) avBg.setColor(Ui.CARD_HI);
            av.setBackground(avBg);
            row.addView(av, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
            LinearLayout info = Ui.vbox(this);
            info.setPadding(Ui.dp(this, 12), 0, 0, 0);
            info.addView(Ui.text(this, k.name, 16, Ui.TEXT, true));
            info.addView(Ui.text(this, k.pretty, 14, Ui.SOFT, false));
            row.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView tag = Ui.text(this, i == 0 ? "AUTO-CALL" : "SMS", 10, i == 0 ? Ui.AMBER : Ui.MUTED, true);
            tag.setLetterSpacing(0.1f);
            tag.setBackground(Ui.outlined(this, 0x00000000, i == 0 ? 0x66FFA726 : Ui.STROKE, 20));
            tag.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
            row.addView(tag);
            row.setOnClickListener(v -> contactOptions(index, k));
            contactList.addView(row);
        }
    }

    /** Tap a contact: choose it for the auto-call, or remove it. */
    private void contactOptions(int index, Store.Contact k) {
        boolean isAuto = index == 0;
        String[] items = isAuto ? new String[]{"Remove this contact"}
            : new String[]{"Make " + k.name + " the auto-call contact", "Remove this contact"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(k.name + "  \u00B7  " + k.pretty + (isAuto ? "\n(auto-call contact)" : ""))
            .setItems(items, (d, which) -> {
                if (!isAuto && which == 0) {
                    Store.setAutoCallContact(this, index);
                    Store.logEvent(this, "Auto-call contact set to " + k.name);
                    toast(k.name + " will get the auto-call");
                    refreshContacts(); refreshLive();
                } else {
                    dialog("Remove contact?", "Remove " + k.name + " (" + k.pretty + ") from your emergency contacts?",
                        "Remove", () -> { Store.removeContact(this, index); contactMsg.setText(""); refreshContacts(); refreshLive(); }, "Keep");
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void addContact() {
        List<Store.Contact> cs = Store.contacts(this);
        String name = cName.getText().toString().trim();
        if (cs.size() >= Store.MAX_CONTACTS) { contactMsg.setText("You can save up to 5 contacts. Remove one first."); return; }
        if (name.isEmpty()) { contactMsg.setText("Enter a name for this contact (for example Dad)."); return; }
        Logic.NumberResult r = Logic.checkIndianNumber(cNumber.getText().toString(), Store.contactNumbers(this));
        if (!r.ok) { contactMsg.setText(r.error); return; }
        contactMsg.setText("");
        // Ask once to double-check the number before saving.
        dialog("Confirm contact", "Please check this number carefully. Alerts will be sent to it.\n\n" + name + "\n" + r.pretty + "\n\nIs it correct?",
            "Yes, save", () -> {
                Store.addContact(this, new Store.Contact(name, r.e164, r.pretty));
                Store.logEvent(this, "Emergency contact added: " + name);
                cName.setText(""); cNumber.setText("");
                toast(name + " saved");
                refreshContacts(); refreshLive();
            }, "Edit number");
    }

    // ============================================================ History tab

    private LinearLayout buildHistory() {
        LinearLayout p = page();
        Ui.pageTitle(this, p, "History", "Every trip, every alert - your safety record.");
        LinearLayout r = Ui.hbox(this);
        r.setLayoutParams(Ui.full(this, 14));
        totTrips = Ui.statTile(this, r, IconView.ROUTE, Ui.AMBER, "TRIPS");
        totAlerts = Ui.statTile(this, r, IconView.BELL, Ui.RED, "ALERTS");
        lastAlertV = Ui.statTile(this, r, IconView.HISTORY, Ui.BLUE, "LAST ALERT");
        lastAlertV.setTextSize(13);
        lastAlertV.setSingleLine(false);
        p.addView(r);

        LinearLayout tc = Ui.card(this);
        Ui.header(this, tc, IconView.CAR, Ui.SAFFRON, "MY TRIPS");
        tc.addView(Ui.text(this, "Tap a trip to open its summary.", 13, Ui.MUTED, false));
        tripList = Ui.vbox(this);
        tc.addView(tripList);
        p.addView(tc);

        LinearLayout ec = Ui.card(this);
        Ui.header(this, ec, IconView.LIST, Ui.VIOLET, "ACTIVITY LOG");
        eventList = Ui.vbox(this);
        ec.addView(eventList);
        p.addView(ec);

        p.addView(Ui.button(this, "Export trips (CSV)", false, v -> {
            List<Logic.Trip> t = Store.trips(this);
            if (t.isEmpty()) { toast("No trips to export yet."); return; }
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Jaagrit trips")
                .putExtra(Intent.EXTRA_TEXT, Logic.tripsCsv(t));
            startActivity(Intent.createChooser(s, "Export trips"));
        }));
        p.addView(Ui.button(this, "Clear history", false, v -> dialog("Clear history?",
            "This deletes all trips, the activity log and the alert count. Contacts and settings are kept.", "Clear",
            () -> { Store.clearHistory(this); refreshHistory(); }, "Cancel")));
        return p;
    }

    private void refreshHistory() {
        List<Logic.Trip> trips = Store.trips(this);
        totTrips.setText(String.valueOf(trips.size()));
        totAlerts.setText(String.valueOf(Store.alertCount(this)));
        lastAlertV.setText(Store.lastAlert(this));
        tripList.removeAllViews();
        if (trips.isEmpty()) tripList.addView(Ui.text(this, "No trips yet. Start one from the Live tab.", 15, Ui.MUTED, false));
        for (int i = 0; i < trips.size() && i < 50; i++) {
            Logic.Trip t = trips.get(i);
            Logic.Rating rt = Logic.ratingFor(t.level());
            LinearLayout row = Ui.hbox(this);
            row.setBackground(Ui.pressable(Ui.outlined(this, Ui.FIELD, Ui.STROKE, 16), 0x30FFA726));
            int pd = Ui.dp(this, 12);
            row.setPadding(pd, pd, pd, pd);
            row.setLayoutParams(Ui.full(this, 8));
            View stripe = new View(this);
            stripe.setBackground(Ui.rounded(this, rt.color, 3));
            row.addView(stripe, new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 40)));
            LinearLayout info = Ui.vbox(this);
            info.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
            info.addView(Ui.text(this, Logic.fmt(t.startMs, "dd MMM yyyy, hh:mm a"), 15, Ui.TEXT, true));
            info.addView(Ui.text(this, t.minutes + " min  \u00B7  Avg " + t.avg + "  \u00B7  Peak " + t.peak, 13, Ui.MUTED, false));
            row.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView chip = Ui.text(this, rt.title, 11, rt.color, true);
            chip.setBackground(Ui.outlined(this, (rt.color & 0x00FFFFFF) | 0x1A000000, (rt.color & 0x00FFFFFF) | 0x55000000, 20));
            chip.setPadding(Ui.dp(this, 9), Ui.dp(this, 4), Ui.dp(this, 9), Ui.dp(this, 4));
            chip.setMaxWidth(Ui.dp(this, 120));
            row.addView(chip);
            row.setOnClickListener(v -> openSummary(t.startMs));
            tripList.addView(row);
        }
        eventList.removeAllViews();
        List<String> ev = Store.events(this);
        if (ev.isEmpty()) eventList.addView(Ui.text(this, "Nothing yet.", 15, Ui.MUTED, false));
        for (int i = 0; i < ev.size() && i < 40; i++) {
            LinearLayout line = Ui.hbox(this);
            line.setLayoutParams(Ui.full(this, 8));
            line.setGravity(Gravity.TOP);
            TextView dot = Ui.text(this, "\u25CF", 9, i == 0 ? Ui.AMBER : Ui.STROKE, false);
            dot.setPadding(0, Ui.dp(this, 4), Ui.dp(this, 10), 0);
            line.addView(dot);
            TextView t = Ui.text(this, ev.get(i), 13, i == 0 ? Ui.TEXT : Ui.SOFT, false);
            line.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            eventList.addView(line);
        }
    }

    // ============================================================ helpers

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void dialog(String title, String msg, String yes, Runnable onYes, String no) {
        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title).setMessage(msg)
            .setPositiveButton(yes, (d, w) -> { if (onYes != null) onYes.run(); });
        if (no != null) b.setNegativeButton(no, null);
        b.show();
    }
}
