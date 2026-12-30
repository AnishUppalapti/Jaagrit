package com.driveawake.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Runs in the background (as a "foreground service" with a notification), so Jaagrit keeps
 * working when the app is closed or the screen is off: Bluetooth link to the glasses, voice
 * warnings, alert SMS, auto-call, location and trip recording.
 */
public class DriveService extends Service {
    public static final String ACT_START = "com.driveawake.app.START";
    public static final String ACT_STOP = "com.driveawake.app.STOP";
    public static final String ACT_IM_OK = "com.driveawake.app.IM_OK";

    static final UUID SERVICE_UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
    static final UUID TX_UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E");
    static final UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private static final String CH_STATUS = "status", CH_ALERT = "alerts";
    private static final int NOTIF_STATUS = 1, NOTIF_ALERT = 2;
    private static final long ALERT_COOLDOWN_MS = 60_000L, SNOOZE_MS = 15 * 60_000L;
    private static final int COUNTDOWN_SECONDS = 10;

    private static volatile DriveService instance;
    public static DriveService get() { return instance; }

    private final Handler h = new Handler(Looper.getMainLooper());
    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private BluetoothGatt gatt;
    private boolean scanning, wasConnected;
    private TextToSpeech tts;
    private boolean ttsReady;
    private LocationManager lm;
    private Location lastLoc;
    private long lastAlertMs, lastVoice50, lastVoice70, lastVoicePred, lastNotifMs, lastTripSaveMs;

    // ============================================================ life cycle

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        createChannels();
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = bm == null ? null : bm.getAdapter();
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        tts = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady && tts.setLanguage(new Locale("en", "IN")) < 0) tts.setLanguage(Locale.ENGLISH);
        });
        IntentFilter f = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(btReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(btReceiver, f);
        if (Hub.trip == null) Hub.trip = Store.loadActiveTrip(this);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String act = intent == null ? ACT_START : intent.getAction();
        if (ACT_STOP.equals(act)) { stopProtection(); return START_NOT_STICKY; }
        if (ACT_IM_OK.equals(act)) { cancelCountdown(true); if (!Hub.running) stopSelf(); return START_STICKY; }
        if (!goForeground()) { stopSelf(); return START_NOT_STICKY; }
        if (!Hub.running) {
            Hub.running = true;
            Hub.clearRecent();
            Hub.latest = null;
            Hub.prediction = null;
            Store.setWantsProtection(this, true);
            Store.logEvent(this, "Protection started");
            startLocation();
            connectFlow();
        }
        Hub.changed();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        Hub.running = false;
        Hub.conn = Hub.C_STOPPED;
        h.removeCallbacksAndMessages(null);
        Hub.countdown = -1;
        stopScan();
        closeGatt();
        if (lm != null) try { lm.removeUpdates(locListener); } catch (Exception ignored) { }
        try { unregisterReceiver(btReceiver); } catch (Exception ignored) { }
        if (tts != null) tts.shutdown();
        if (Hub.trip != null) Store.saveActiveTrip(this, Hub.trip);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIF_ALERT);
        instance = null;
        Hub.changed();
        super.onDestroy();
    }

    /** Called from the app's Stop button or the notification. Ends any trip in progress. */
    public Logic.Trip stopProtection() {
        Logic.Trip ended = Hub.trip != null ? endTrip() : null;
        Store.setWantsProtection(this, false);
        Store.logEvent(this, "Protection stopped");
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        return ended;
    }

    private boolean goForeground() {
        int type = 0;
        if (Build.VERSION.SDK_INT >= 29) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION))
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        }
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_STATUS, statusNotification(), type);
            else startForeground(NOTIF_STATUS, statusNotification());
            return true;
        } catch (Exception e) {
            Store.logEvent(this, "Could not start background protection: " + e.getClass().getSimpleName());
            return false;
        }
    }

    boolean granted(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    boolean hasBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31)
            return granted(Manifest.permission.BLUETOOTH_SCAN) && granted(Manifest.permission.BLUETOOTH_CONNECT);
        return granted(Manifest.permission.ACCESS_FINE_LOCATION);
    }

    // ============================================================ Bluetooth: find and connect to the glasses

    private final BroadcastReceiver btReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int state = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
            if (!Hub.running) return;
            if (state == BluetoothAdapter.STATE_ON) {
                Store.logEvent(DriveService.this, "Bluetooth turned on");
                h.postDelayed(DriveService.this::connectFlow, 1000);
            } else if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
                if (Hub.conn != Hub.C_BT_OFF) {
                    Store.logEvent(DriveService.this, "Bluetooth turned off");
                    say("Bluetooth is off. Your glasses are disconnected.");
                }
                h.removeCallbacks(scanTimeout); h.removeCallbacks(retry); h.removeCallbacks(connectTimeout);
                scanning = false;
                closeGatt();
                setConn(Hub.C_BT_OFF);
            }
        }
    };

    private final Runnable retry = this::connectFlow;
    private final Runnable scanTimeout = () -> {
        stopScan();
        setConn(Hub.C_NOT_FOUND);
        h.postDelayed(retry, 15_000);
    };
    private final Runnable connectTimeout = () -> {
        if (Hub.conn == Hub.C_CONNECTING) { closeGatt(); setConn(Hub.C_NOT_FOUND); h.postDelayed(retry, 3000); }
    };

    void connectFlow() {
        if (!Hub.running) return;
        h.removeCallbacks(retry);
        if (gatt != null || scanning) return;
        if (adapter == null) { setConn(Hub.C_NO_BLUETOOTH); return; }
        if (!hasBluetoothPermission()) { setConn(Hub.C_NO_PERMISSION); return; }
        if (!adapter.isEnabled()) { setConn(Hub.C_BT_OFF); return; }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { setConn(Hub.C_BT_OFF); return; }
        List<ScanFilter> filters = new ArrayList<>();
        filters.add(new ScanFilter.Builder().setServiceUuid(new ParcelUuid(SERVICE_UUID)).build());
        filters.add(new ScanFilter.Builder().setDeviceName("Jaagrit").build());
        filters.add(new ScanFilter.Builder().setDeviceName("DriveAwake").build());   // older glasses code
        ScanSettings settings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
        try {
            scanner.startScan(filters, settings, scanCallback);
            scanning = true;
            setConn(Hub.C_SEARCHING);
            h.postDelayed(scanTimeout, 15_000);
        } catch (SecurityException e) {
            setConn(Hub.C_NO_PERMISSION);
        }
    }

    private void stopScan() {
        h.removeCallbacks(scanTimeout);
        if (scanning && scanner != null && adapter != null && adapter.isEnabled()) {
            try { scanner.stopScan(scanCallback); } catch (Exception ignored) { }
        }
        scanning = false;
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            h.post(() -> {
                if (!scanning || gatt != null) return;
                stopScan();
                connect(r.getDevice());
            });
        }
        @Override public void onScanFailed(int errorCode) {
            h.post(() -> { scanning = false; h.removeCallbacks(scanTimeout); setConn(Hub.C_NOT_FOUND); h.postDelayed(retry, 15_000); });
        }
    };

    private void connect(BluetoothDevice d) {
        try {
            setConn(Hub.C_CONNECTING);
            gatt = d.connectGatt(this, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
            h.postDelayed(connectTimeout, 15_000);
        } catch (SecurityException e) {
            setConn(Hub.C_NO_PERMISSION);
        }
    }

    private void closeGatt() {
        h.removeCallbacks(connectTimeout);
        if (gatt != null) {
            try { gatt.disconnect(); gatt.close(); } catch (Exception ignored) { }
            gatt = null;
        }
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            h.post(() -> {
                if (g != gatt) { try { g.close(); } catch (Exception ignored) { } return; }
                try {
                    if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                        // Ask for bigger packets so long status lines are never cut off.
                        if (!g.requestMtu(185)) g.discoverServices();
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                        lostConnection();
                    }
                } catch (SecurityException e) { setConn(Hub.C_NO_PERMISSION); }
            });
        }

        @Override public void onMtuChanged(BluetoothGatt g, int mtu, int status) {
            h.post(() -> { try { if (g == gatt) g.discoverServices(); } catch (SecurityException ignored) { } });
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            h.post(() -> enableNotifications(g));
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            h.post(() -> {
                if (g != gatt) return;
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    h.removeCallbacks(connectTimeout);
                    wasConnected = true;
                    setConn(Hub.C_CONNECTED);
                    Store.logEvent(DriveService.this, "Glasses connected");
                    say("Glasses connected. Jaagrit is watching.");
                } else lostConnection();
            });
        }

        @Override @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT >= 33) return;      // newer phones use the method below
            byte[] v = c.getValue();
            if (v != null) handleRaw(v);
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] value) {
            handleRaw(value);
        }
    };

    @SuppressWarnings("deprecation")
    private void enableNotifications(BluetoothGatt g) {
        if (g != gatt) return;
        try {
            BluetoothGattService s = g.getService(SERVICE_UUID);
            BluetoothGattCharacteristic c = s == null ? null : s.getCharacteristic(TX_UUID);
            BluetoothGattDescriptor d = c == null ? null : c.getDescriptor(CCCD_UUID);
            if (d == null) {
                Store.logEvent(this, "Found a device with that name, but it is not the Jaagrit glasses");
                lostConnection();
                return;
            }
            g.setCharacteristicNotification(c, true);
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            } else {
                d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                g.writeDescriptor(d);
            }
        } catch (SecurityException e) { setConn(Hub.C_NO_PERMISSION); }
    }

    private void lostConnection() {
        closeGatt();
        if (!Hub.running) return;
        if (wasConnected) {
            wasConnected = false;
            Store.logEvent(this, "Glasses disconnected");
            say("Glasses disconnected. Reconnecting.");
            vibrate(500);
        }
        if (adapter != null && adapter.isEnabled()) { setConn(Hub.C_SEARCHING); h.postDelayed(retry, 2000); }
        else setConn(Hub.C_BT_OFF);
    }

    private void handleRaw(byte[] value) {
        final String s = new String(value, StandardCharsets.UTF_8);
        h.post(() -> handleMessage(s));
    }

    // ============================================================ data from the glasses

    void handleMessage(String s) {
        Logic.Msg m = Logic.parse(s);
        if (m.type == Logic.MSG_STATS) onStatus(m.status);
        else if (m.type == Logic.MSG_ALERT) triggerAlert(false);
        else if (m.type == Logic.MSG_SNOOZE) {
            Hub.snoozedUntil = System.currentTimeMillis() + SNOOZE_MS;
            cancelCountdown(false);
            Store.logEvent(this, "Snooze pressed on the glasses (15 min)");
            say("Snoozed for 15 minutes.");
            Hub.changed();
        }
    }

    private void onStatus(Logic.Status st) {
        long now = System.currentTimeMillis();
        Hub.latest = st;
        Hub.lastStatusMs = now;
        Hub.addPoint(new Logic.Point(now, st.score));
        Logic.Prediction p = Logic.predict(Hub.recentPoints());
        Hub.prediction = p;

        Logic.TripTracker t = Hub.trip;
        if (t != null) {
            t.addSample(now, st.score);
            if (now - lastTripSaveMs > 30_000) { lastTripSaveMs = now; Store.saveActiveTrip(this, t); }
        }

        boolean quiet = now < Hub.snoozedUntil || Hub.countdown >= 0 || !Store.voiceOn(this);
        if (!quiet) {
            if (st.score >= 70 && now - lastVoice70 > 3 * 60_000L) {
                lastVoice70 = now; lastVoice50 = now;
                say("Warning. You are very drowsy. Please pull over safely and rest.");
            } else if (st.score >= 50 && st.score < 70 && now - lastVoice50 > 5 * 60_000L) {
                lastVoice50 = now;
                say("You seem tired. Please take a break soon.");
            } else if (p.kind == Logic.T_RISING && p.minutes <= 15 && now - lastVoicePred > 10 * 60_000L) {
                lastVoicePred = now;
                say("Early warning. At this rate, you may become unsafe in about " + p.minutes + " minutes. Plan a break now.");
            }
        }
        if (now - lastNotifMs > 5000) { lastNotifMs = now; updateStatusNotification(); }
        Hub.changed();
    }

    // ============================================================ alerts: SMS, then auto-call countdown

    /** Sends the alert SMS to every contact, then starts the auto-call countdown. */
    public void triggerAlert(boolean test) {
        long now = System.currentTimeMillis();
        if (!test && now - lastAlertMs < ALERT_COOLDOWN_MS) return;
        if (!test) lastAlertMs = now;
        vibrate(1500);
        List<Store.Contact> contacts = Store.contacts(this);
        if (contacts.isEmpty()) {
            speak("Emergency! Wake up! No emergency contact is saved.");
            Store.logEvent(this, test ? "Test alert - no emergency contact saved" : "ALERT - no emergency contact saved");
            showAlertNotification("Emergency alert", "No emergency contacts are saved, so no SMS was sent. Add contacts in Setup.", false);
            Hub.changed();
            return;
        }
        speak(test ? "This is a test alert." : "Emergency! Wake up! Sending an alert to your emergency contacts.");
        Logic.Status st = Hub.latest;
        boolean fresh = st != null && now - Hub.lastStatusMs < 30_000;
        String sms = Logic.alertSms(Store.driverName(this), fresh ? String.valueOf(st.score) : "--",
            fresh ? String.valueOf(st.driveMin) : "--", locationText(), now, test);
        int sent = sendSmsToAll(contacts, sms);
        if (!test) {
            Store.recordAlert(this, Logic.fmt(now, "dd MMM, hh:mm a"));
            if (Hub.trip != null) Hub.trip.alerts++;
        }
        String what = sent < 0 ? "SMS could not be sent (permission missing)"
            : (test ? "TEST SMS sent to " : "ALERT SMS sent to ") + sent + " contact(s)";
        Store.logEvent(this, what);
        if (Store.autoCallOn(this) && granted(Manifest.permission.CALL_PHONE)) startCountdown(contacts.get(0));
        else showAlertNotification(test ? "Test alert sent" : "Drowsiness alert sent", what, false);
        Hub.changed();
    }

    @SuppressWarnings("deprecation")
    private int sendSmsToAll(List<Store.Contact> contacts, String text) {
        if (!granted(Manifest.permission.SEND_SMS)) return -1;
        try {
            SmsManager sm = Build.VERSION.SDK_INT >= 31 ? getSystemService(SmsManager.class) : SmsManager.getDefault();
            if (sm == null) return -1;
            ArrayList<String> parts = sm.divideMessage(text);
            int n = 0;
            for (Store.Contact c : contacts) {
                try { sm.sendMultipartTextMessage(c.e164, null, parts, null, null); n++; }
                catch (Exception e) { Store.logEvent(this, "SMS to " + c.name + " failed"); }
            }
            return n;
        } catch (Exception e) { return -1; }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (Hub.countdown < 0) return;
            Hub.countdown--;
            if (Hub.countdown <= 0) {
                Hub.countdown = -1;
                cancelAlertNotification();
                List<Store.Contact> cs = Store.contacts(DriveService.this);
                if (!cs.isEmpty()) placeCall(cs.get(0));
            } else {
                showCountdownNotification();
                h.postDelayed(this, 1000);
            }
            Hub.changed();
        }
    };

    private void startCountdown(Store.Contact c) {
        h.removeCallbacks(tick);
        Hub.countdown = COUNTDOWN_SECONDS;
        Hub.countdownName = c.name;
        showCountdownNotification();
        speak("Calling " + c.name + " in " + COUNTDOWN_SECONDS + " seconds. Tap I'm okay to cancel.");
        h.postDelayed(tick, 1000);
        Hub.changed();
    }

    /** The driver tapped "I'M OKAY" (or pressed snooze on the glasses). */
    public void cancelCountdown(boolean byDriver) {
        if (Hub.countdown < 0) return;
        h.removeCallbacks(tick);
        Hub.countdown = -1;
        cancelAlertNotification();
        if (byDriver) {
            Store.logEvent(this, "Driver tapped I'm okay - call cancelled");
            if (ttsReady) tts.speak("Okay. Call cancelled. Please stay safe and take a break.", TextToSpeech.QUEUE_FLUSH, null, "da");
        }
        Hub.changed();
    }

    private void placeCall(Store.Contact c) {
        try {
            TelecomManager tm = getSystemService(TelecomManager.class);
            Bundle extras = new Bundle();
            extras.putBoolean(TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE, true);
            tm.placeCall(Uri.fromParts("tel", c.e164, null), extras);
            Store.logEvent(this, "Auto-called " + c.name + " (" + c.pretty + ")");
        } catch (Exception e) {
            Store.logEvent(this, "Could not call " + c.name + " - allow phone calls for Jaagrit");
            showAlertNotification("Could not call " + c.name, "Allow phone calls for Jaagrit in Settings.", false);
        }
    }

    // ============================================================ trips

    public void startTrip() {
        if (Hub.trip != null) return;
        Hub.trip = new Logic.TripTracker(System.currentTimeMillis(), locationText());
        Store.saveActiveTrip(this, Hub.trip);
        Store.logEvent(this, "Trip started");
        say("Trip started. Drive safe.");
        Hub.changed();
    }

    public Logic.Trip endTrip() {
        Logic.TripTracker t = Hub.trip;
        if (t == null) return null;
        Logic.Trip trip = t.finish(System.currentTimeMillis(), locationText(), Store.driverName(this));
        Store.addTrip(this, trip);
        Store.saveActiveTrip(this, null);
        Hub.trip = null;
        Store.logEvent(this, "Trip ended - " + Logic.ratingFor(trip.level()).title + ", " + trip.minutes + " min");
        Hub.changed();
        return trip;
    }

    // ============================================================ location

    private final LocationListener locListener = new LocationListener() {
        @Override public void onLocationChanged(Location l) {
            if (lastLoc == null || l.getAccuracy() <= lastLoc.getAccuracy() + 50 || l.getTime() - lastLoc.getTime() > 60_000)
                lastLoc = l;
        }
        @Override public void onProviderEnabled(String p) { }
        @Override public void onProviderDisabled(String p) { }
        @Override @SuppressWarnings("deprecation") public void onStatusChanged(String p, int s, Bundle b) { }
    };

    private void startLocation() {
        if (lm == null) return;
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION) && !granted(Manifest.permission.ACCESS_COARSE_LOCATION)) return;
        for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (lastLoc == null || l.getTime() > lastLoc.getTime())) lastLoc = l;
                lm.requestLocationUpdates(p, 10_000L, 0f, locListener, Looper.getMainLooper());
            } catch (Exception ignored) { }   // provider missing or permission removed
        }
    }

    String locationText() {
        return lastLoc == null ? Logic.NO_LOCATION : Logic.mapsLink(lastLoc.getLatitude(), lastLoc.getLongitude());
    }

    // ============================================================ voice, vibration, notifications

    /** Emergency speech: always spoken, queued after anything already playing. */
    void speak(String s) {
        if (ttsReady) tts.speak(s, TextToSpeech.QUEUE_ADD, null, "da");
    }

    /** Information and tiredness warnings: only when voice warnings are switched on. */
    void say(String s) {
        if (ttsReady && Store.voiceOn(this)) tts.speak(s, TextToSpeech.QUEUE_ADD, null, "da");
    }

    @SuppressWarnings("deprecation")
    private void vibrate(long ms) {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
    }

    private void setConn(int c) {
        if (Hub.conn != c) { Hub.conn = c; updateStatusNotification(); }
        Hub.changed();
    }

    private void createChannels() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel s = new NotificationChannel(CH_STATUS, "Protection status", NotificationManager.IMPORTANCE_LOW);
        s.setDescription("Shows that Jaagrit is running");
        NotificationChannel a = new NotificationChannel(CH_ALERT, "Drowsiness alerts", NotificationManager.IMPORTANCE_HIGH);
        a.setDescription("Emergency alerts and the auto-call countdown");
        a.enableVibration(true);
        nm.createNotificationChannel(s);
        nm.createNotificationChannel(a);
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent serviceAction(String action, int code) {
        Intent i = new Intent(this, DriveService.class).setAction(action);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static String connText(int c) {
        switch (c) {
            case Hub.C_CONNECTED: return "Glasses connected";
            case Hub.C_CONNECTING: return "Connecting to your glasses...";
            case Hub.C_SEARCHING: return "Looking for your glasses...";
            case Hub.C_NOT_FOUND: return "Glasses not found - retrying";
            case Hub.C_BT_OFF: return "Bluetooth is off";
            case Hub.C_NO_PERMISSION: return "Bluetooth permission needed";
            case Hub.C_NO_BLUETOOTH: return "This phone has no Bluetooth LE";
            default: return "Protection is off";
        }
    }

    private Notification statusNotification() {
        String text = connText(Hub.conn);
        Logic.Status st = Hub.latest;
        if (Hub.conn == Hub.C_CONNECTED && st != null)
            text = "Fatigue " + st.score + "/100 - " + Logic.levelFor(st.score).label;
        return new Notification.Builder(this, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(Hub.trip != null ? "Jaagrit - trip in progress" : "Jaagrit is protecting you")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openApp())
            .addAction(new Notification.Action.Builder(null, "Stop", serviceAction(ACT_STOP, 1)).build())
            .build();
    }

    private void updateStatusNotification() {
        if (!Hub.running) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_STATUS, statusNotification());
    }

    private void showCountdownNotification() {
        Notification n = new Notification.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Calling " + Hub.countdownName + " in " + Hub.countdown + " s")
            .setContentText("Drowsiness detected. Tap I'M OKAY if you are awake.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openApp())
            .setFullScreenIntent(openApp(), true)
            .addAction(new Notification.Action.Builder(null, "I'M OKAY", serviceAction(ACT_IM_OK, 2)).build())
            .build();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ALERT, n);
    }

    private void showAlertNotification(String title, String text, boolean ongoing) {
        Notification n = new Notification.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setOngoing(ongoing)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(NOTIF_ALERT, n);
    }

    private void cancelAlertNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIF_ALERT);
    }
}
