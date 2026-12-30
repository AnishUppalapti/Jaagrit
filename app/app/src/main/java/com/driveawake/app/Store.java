package com.driveawake.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Everything the app saves. Stored only on this phone. */
public final class Store {
    public static final int MAX_CONTACTS = 5;
    private static final int MAX_EVENTS = 200;
    private static final Object LOCK = new Object();

    public static final class Contact {
        public final String name, e164, pretty;
        public Contact(String name, String e164, String pretty) { this.name = name; this.e164 = e164; this.pretty = pretty; }
    }

    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("driveawake", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------ simple settings

    public static String driverName(Context c) { return prefs(c).getString("driver", ""); }
    public static void setDriverName(Context c, String v) { prefs(c).edit().putString("driver", v.trim()).apply(); }

    public static boolean voiceOn(Context c) { return prefs(c).getBoolean("voice", true); }
    public static void setVoiceOn(Context c, boolean v) { prefs(c).edit().putBoolean("voice", v).apply(); }

    public static boolean autoCallOn(Context c) { return prefs(c).getBoolean("autocall", true); }
    public static void setAutoCallOn(Context c, boolean v) { prefs(c).edit().putBoolean("autocall", v).apply(); }

    public static int alertCount(Context c) { return prefs(c).getInt("alerts", 0); }
    public static String lastAlert(Context c) { return prefs(c).getString("lastAlert", "--"); }
    public static void recordAlert(Context c, String when) {
        prefs(c).edit().putInt("alerts", alertCount(c) + 1).putString("lastAlert", when).apply();
    }

    public static boolean wantsProtection(Context c) { return prefs(c).getBoolean("protect", false); }
    public static void setWantsProtection(Context c, boolean v) { prefs(c).edit().putBoolean("protect", v).apply(); }

    /** Remembers which permissions were already requested, to spot ones the user blocked. */
    public static boolean askedBefore(Context c, String perm) { return prefs(c).getBoolean("asked_" + perm, false); }
    public static void markAsked(Context c, String perm) { prefs(c).edit().putBoolean("asked_" + perm, true).apply(); }

    // ------------------------------------------------------------ contacts

    public static List<Contact> contacts(Context c) {
        List<Contact> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("contacts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Contact(o.getString("name"), o.getString("e164"), o.getString("pretty")));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    public static List<String> contactNumbers(Context c) {
        List<String> out = new ArrayList<>();
        for (Contact k : contacts(c)) out.add(k.e164);
        return out;
    }

    private static void saveContacts(Context c, List<Contact> list) {
        JSONArray a = new JSONArray();
        try {
            for (Contact k : list) a.put(new JSONObject().put("name", k.name).put("e164", k.e164).put("pretty", k.pretty));
        } catch (JSONException ignored) { }
        prefs(c).edit().putString("contacts", a.toString()).apply();
    }

    public static void addContact(Context c, Contact k) {
        List<Contact> l = contacts(c);
        if (l.size() < MAX_CONTACTS) { l.add(k); saveContacts(c, l); }
    }

    /** Make this contact the one that gets the auto-call (it moves to the top of the list). */
    public static void setAutoCallContact(Context c, int index) {
        List<Contact> l = contacts(c);
        if (index > 0 && index < l.size()) { l.add(0, l.remove(index)); saveContacts(c, l); }
    }

    public static void removeContact(Context c, int index) {
        List<Contact> l = contacts(c);
        if (index >= 0 && index < l.size()) { l.remove(index); saveContacts(c, l); }
    }

    // ------------------------------------------------------------ event log

    public static void logEvent(Context c, String text) {
        synchronized (LOCK) {
            try {
                JSONArray old = new JSONArray(prefs(c).getString("events", "[]"));
                JSONArray a = new JSONArray();
                a.put(new JSONObject().put("t", System.currentTimeMillis()).put("text", text));
                for (int i = 0; i < old.length() && a.length() < MAX_EVENTS; i++) a.put(old.get(i));
                prefs(c).edit().putString("events", a.toString()).apply();
            } catch (JSONException ignored) { }
        }
    }

    /** Newest first, as "dd MMM, hh:mm a  -  text". */
    public static List<String> events(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("events", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(Logic.fmt(o.getLong("t"), "dd MMM, hh:mm a") + "  -  " + o.getString("text"));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    // ------------------------------------------------------------ trips (stored in a file, newest first)

    private static File tripsFile(Context c) { return new File(c.getApplicationContext().getFilesDir(), "trips.json"); }

    private static String readFile(File f) {
        if (!f.exists()) return "[]";
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0, r;
            while (off < b.length && (r = in.read(b, off, b.length - off)) > 0) off += r;
            return new String(b, 0, off, StandardCharsets.UTF_8);
        } catch (Exception e) { return "[]"; }
    }

    private static void writeFile(File f, String s) {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return; }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    static JSONObject tripToJson(Logic.Trip t) throws JSONException {
        JSONArray p = new JSONArray();
        for (Integer v : t.points) p.put(v.intValue());
        return new JSONObject().put("start", t.startMs).put("end", t.endMs).put("min", t.minutes).put("avg", t.avg)
            .put("peak", t.peak).put("tired", t.tiredMin).put("danger", t.dangerMin).put("alerts", t.alerts)
            .put("startLoc", t.startLoc).put("endLoc", t.endLoc).put("driver", t.driver).put("points", p);
    }

    static Logic.Trip tripFromJson(JSONObject o) throws JSONException {
        List<Integer> pts = new ArrayList<>();
        JSONArray p = o.optJSONArray("points");
        if (p != null) for (int i = 0; i < p.length(); i++) pts.add(p.getInt(i));
        return new Logic.Trip(o.getLong("start"), o.getLong("end"), o.getInt("min"), o.getInt("avg"), o.getInt("peak"),
            o.getInt("tired"), o.getInt("danger"), o.getInt("alerts"), o.optString("startLoc", Logic.NO_LOCATION),
            o.optString("endLoc", Logic.NO_LOCATION), o.optString("driver", ""), pts);
    }

    public static List<Logic.Trip> trips(Context c) {
        synchronized (LOCK) {
            List<Logic.Trip> out = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(readFile(tripsFile(c)));
                for (int i = 0; i < a.length(); i++) out.add(tripFromJson(a.getJSONObject(i)));
            } catch (JSONException ignored) { }
            return out;
        }
    }

    public static Logic.Trip tripByStart(Context c, long startMs) {
        for (Logic.Trip t : trips(c)) if (t.startMs == startMs) return t;
        return null;
    }

    public static void addTrip(Context c, Logic.Trip t) {
        synchronized (LOCK) {
            try {
                JSONArray old = new JSONArray(readFile(tripsFile(c)));
                JSONArray a = new JSONArray();
                a.put(tripToJson(t));
                for (int i = 0; i < old.length(); i++) a.put(old.get(i));
                writeFile(tripsFile(c), a.toString());
            } catch (JSONException ignored) { }
        }
    }

    public static void clearHistory(Context c) {
        synchronized (LOCK) {
            writeFile(tripsFile(c), "[]");
            prefs(c).edit().putString("events", "[]").putInt("alerts", 0).putString("lastAlert", "--").apply();
        }
    }

    // ------------------------------------------------------------ trip in progress (survives the app being closed)

    public static void saveActiveTrip(Context c, Logic.TripTracker t) {
        if (t == null) { prefs(c).edit().remove("activeTrip").apply(); return; }
        try {
            JSONArray p = new JSONArray();
            for (Integer v : t.points) p.put(v.intValue());
            JSONObject o = new JSONObject().put("start", t.startMs).put("startLoc", t.startLoc).put("sum", t.sum)
                .put("n", t.n).put("peak", t.peak).put("tiredMs", t.tiredMs).put("dangerMs", t.dangerMs)
                .put("alerts", t.alerts).put("bucketStart", t.bucketStart).put("bucketSum", t.bucketSum)
                .put("bucketN", t.bucketN).put("points", p);
            prefs(c).edit().putString("activeTrip", o.toString()).apply();
        } catch (JSONException ignored) { }
    }

    public static Logic.TripTracker loadActiveTrip(Context c) {
        String s = prefs(c).getString("activeTrip", null);
        if (s == null) return null;
        try {
            JSONObject o = new JSONObject(s);
            Logic.TripTracker t = new Logic.TripTracker(o.getLong("start"), o.getString("startLoc"));
            t.sum = o.getLong("sum"); t.n = o.getInt("n"); t.peak = o.getInt("peak");
            t.tiredMs = o.getLong("tiredMs"); t.dangerMs = o.getLong("dangerMs"); t.alerts = o.getInt("alerts");
            t.bucketStart = o.getLong("bucketStart"); t.bucketSum = o.getInt("bucketSum"); t.bucketN = o.getInt("bucketN");
            JSONArray p = o.getJSONArray("points");
            for (int i = 0; i < p.length(); i++) t.points.add(p.getInt(i));
            return t;
        } catch (JSONException e) { return null; }
    }
}
