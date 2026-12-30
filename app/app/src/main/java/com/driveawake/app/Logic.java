package com.driveawake.app;

// Pure logic with no Android dependencies, so it can be tested on its own.

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class Logic {
    private Logic() {}

    // ------------------------------------------------------------ messages from the glasses

    public static final class Status {
        public final int score, blinksPerMin, avgBlinkMs, perclos, nods, driveMin;
        public Status(int score, int blinksPerMin, int avgBlinkMs, int perclos, int nods, int driveMin) {
            this.score = score; this.blinksPerMin = blinksPerMin; this.avgBlinkMs = avgBlinkMs;
            this.perclos = perclos; this.nods = nods; this.driveMin = driveMin;
        }
    }

    public static final int MSG_UNKNOWN = 0, MSG_STATS = 1, MSG_ALERT = 2, MSG_SNOOZE = 3;

    public static final class Msg {
        public final int type; public final Status status;
        Msg(int type, Status status) { this.type = type; this.status = status; }
    }

    private static int intAt(String[] p, int i) {
        if (i >= p.length) return 0;
        try { return Integer.parseInt(p[i].trim()); } catch (NumberFormatException e) { return 0; }
    }

    /** Glasses send "S,score,blinks/min,avg blink ms,PERCLOS %,(old nod slot, now 0),drive min", "ALERT" or "SNOOZE". */
    public static Msg parse(String raw) {
        if (raw == null) return new Msg(MSG_UNKNOWN, null);
        String s = raw.trim();
        if (s.contains("ALERT")) return new Msg(MSG_ALERT, null);
        if (s.contains("SNOOZE")) return new Msg(MSG_SNOOZE, null);
        String[] p = s.split(",");
        if (p.length < 2 || !p[0].trim().equals("S")) return new Msg(MSG_UNKNOWN, null);
        int score;
        try { score = Integer.parseInt(p[1].trim()); } catch (NumberFormatException e) { return new Msg(MSG_UNKNOWN, null); }
        score = Math.max(0, Math.min(100, score));
        return new Msg(MSG_STATS, new Status(score, intAt(p, 2), intAt(p, 3), intAt(p, 4), intAt(p, 5), intAt(p, 6)));
    }

    // ------------------------------------------------------------ score levels (same 5 colours as before)

    public static final class Level {
        public final int index; public final String label; public final int color;
        Level(int index, String label, int color) { this.index = index; this.label = label; this.color = color; }
    }

    public static Level levelFor(int score) {
        if (score >= 70) return new Level(4, "DANGER - stop and rest now", 0xFFEF4444);
        if (score >= 55) return new Level(3, "Tired - take a break soon", 0xFFF97316);
        if (score >= 40) return new Level(2, "Getting tired - plan a break", 0xFFEAB308);
        if (score >= 20) return new Level(1, "Alert", 0xFF84CC16);
        return new Level(0, "Fully alert - good to drive", 0xFF22C55E);
    }

    // ------------------------------------------------------------ early danger prediction

    public static final class Point {
        public final long timeMs; public final int score;
        public Point(long timeMs, int score) { this.timeMs = timeMs; this.score = score; }
    }

    public static final int T_WAITING = 0, T_LEARNING = 1, T_IMPROVING = 2, T_STEADY = 3, T_RISING = 4, T_DANGER = 5;
    public static final int DANGER_SCORE = 70;

    public static final class Prediction {
        public final int kind, minutes; public final String text;
        Prediction(int kind, int minutes, String text) { this.kind = kind; this.minutes = minutes; this.text = text; }
    }

    /**
     * Fits a straight line to the last 5 minutes of scores. If tiredness is rising,
     * estimates the minutes until the score reaches the danger zone (70).
     */
    public static Prediction predict(List<Point> points) {
        if (points == null || points.isEmpty()) return new Prediction(T_WAITING, -1, "Waiting for data from the glasses");
        Point last = points.get(points.size() - 1);
        if (last.score >= DANGER_SCORE) return new Prediction(T_DANGER, 0, "You are in the danger zone now. Stop and rest.");
        List<Point> w = new ArrayList<>();
        for (Point p : points) if (p.timeMs >= last.timeMs - 5 * 60_000L) w.add(p);
        double spanMin = (last.timeMs - w.get(0).timeMs) / 60_000.0;
        if (w.size() < 20 || spanMin < 2.0)
            return new Prediction(T_LEARNING, -1, "Learning your trend (needs 2 minutes of driving)");
        long t0 = w.get(0).timeMs;
        double mx = 0, my = 0;
        for (Point p : w) { mx += (p.timeMs - t0) / 60_000.0; my += p.score; }
        mx /= w.size(); my /= w.size();
        double num = 0, den = 0;
        for (Point p : w) {
            double x = (p.timeMs - t0) / 60_000.0 - mx;
            num += x * (p.score - my); den += x * x;
        }
        double slope = den == 0 ? 0 : num / den;          // score points per minute
        if (slope <= -0.5) return new Prediction(T_IMPROVING, -1, "Improving - you are getting more alert");
        if (slope < 0.5) return new Prediction(T_STEADY, -1, "Steady - no sign of rising tiredness");
        int minutes = Math.max(1, (int) Math.ceil((DANGER_SCORE - last.score) / slope));
        if (minutes > 60) return new Prediction(T_STEADY, -1, "Slowly rising - fine for the next hour");
        return new Prediction(T_RISING, minutes, "At this rate you may be unsafe in about " + minutes + " min. Plan a break.");
    }

    // ------------------------------------------------------------ Indian mobile number check

    public static final String MSG_BAD_NUMBER =
        "That doesn't look like a valid Indian mobile number. It needs 10 digits and must start with 6, 7, 8 or 9.";
    public static final String MSG_DUP_NUMBER = "This number is already in your emergency contacts.";

    public static final class NumberResult {
        public final boolean ok; public final String e164, pretty, error;
        NumberResult(boolean ok, String e164, String pretty, String error) {
            this.ok = ok; this.e164 = e164; this.pretty = pretty; this.error = error;
        }
    }

    /** Accepts 10-digit Indian mobiles starting 6-9, with optional +91 / 91 / 0 in front. */
    public static NumberResult checkIndianNumber(String raw, List<String> existingE164) {
        StringBuilder b = new StringBuilder();
        for (char ch : (raw == null ? "" : raw).toCharArray()) {
            if (ch == ' ' || ch == '-' || ch == '+' || ch == '(' || ch == ')') continue;
            if (ch < '0' || ch > '9') return new NumberResult(false, null, null, MSG_BAD_NUMBER);
            b.append(ch);
        }
        String c = b.toString();
        if (c.length() == 12 && c.startsWith("91")) c = c.substring(2);
        else if (c.length() == 11 && c.startsWith("0")) c = c.substring(1);
        if (c.length() != 10 || "6789".indexOf(c.charAt(0)) < 0) return new NumberResult(false, null, null, MSG_BAD_NUMBER);
        String e164 = "+91" + c;
        if (existingE164 != null && existingE164.contains(e164)) return new NumberResult(false, null, null, MSG_DUP_NUMBER);
        return new NumberResult(true, e164, "+91 " + c.substring(0, 5) + " " + c.substring(5), null);
    }

    // ------------------------------------------------------------ trips

    public static final class Trip {
        public final long startMs, endMs;
        public final int minutes, avg, peak, tiredMin, dangerMin, alerts;
        public final String startLoc, endLoc, driver;
        public final List<Integer> points;       // average score every 30 seconds, for the graph
        public Trip(long startMs, long endMs, int minutes, int avg, int peak, int tiredMin, int dangerMin, int alerts,
                    String startLoc, String endLoc, String driver, List<Integer> points) {
            this.startMs = startMs; this.endMs = endMs; this.minutes = minutes; this.avg = avg; this.peak = peak;
            this.tiredMin = tiredMin; this.dangerMin = dangerMin; this.alerts = alerts;
            this.startLoc = startLoc; this.endLoc = endLoc; this.driver = driver; this.points = points;
        }
        /** 2 = risky, 1 = tiring, 0 = safe */
        public int level() { return (alerts > 0 || peak >= 70) ? 2 : (peak >= 40 ? 1 : 0); }
    }

    public static final class Rating {
        public final String title, message; public final int color, bg;
        Rating(String title, String message, int color, int bg) { this.title = title; this.message = message; this.color = color; this.bg = bg; }
    }

    public static Rating ratingFor(int level) {
        if (level == 2) return new Rating("RISKY TRIP", "You were dangerously drowsy. Rest before your next drive.", 0xFFEF4444, 0xFF3B1219);
        if (level == 1) return new Rating("TIRING TRIP", "You got tired on this trip. Take more breaks next time.", 0xFFF59E0B, 0xFF3A2A0A);
        return new Rating("SAFE TRIP", "You stayed alert. Well done!", 0xFF22C55E, 0xFF0F2E1C);
    }

    public static final long BUCKET_MS = 30_000L;

    /** Collects scores during a trip. Each sample counts for the time since the previous one (max 5 s). */
    public static final class TripTracker {
        public final long startMs; public final String startLoc;
        public long sum, tiredMs, dangerMs, lastSampleMs, bucketStart;
        public int n, peak, alerts, bucketSum, bucketN;
        public final List<Integer> points = new ArrayList<>();

        public TripTracker(long startMs, String startLoc) { this.startMs = startMs; this.startLoc = startLoc; this.bucketStart = startMs; }

        public void addSample(long now, int score) {
            long dt = lastSampleMs == 0 ? 2000L : Math.max(0L, Math.min(5000L, now - lastSampleMs));
            lastSampleMs = now;
            sum += score; n++; if (score > peak) peak = score;
            if (score >= 40) tiredMs += dt;
            if (score >= 70) dangerMs += dt;
            while (now - bucketStart >= BUCKET_MS) { flushBucket(); bucketStart += BUCKET_MS; }
            bucketSum += score; bucketN++;
        }

        private void flushBucket() {
            if (bucketN > 0) points.add(Math.round((float) bucketSum / bucketN));
            bucketSum = 0; bucketN = 0;
        }

        public int avg() { return n == 0 ? 0 : Math.round((float) sum / n); }
        public int minutesSoFar(long now) { return (int) ((now - startMs) / 60_000L); }

        public Trip finish(long endMs, String endLoc, String driver) {
            flushBucket();
            return new Trip(startMs, endMs, (int) ((endMs - startMs) / 60_000L), avg(), peak,
                Math.round(tiredMs / 60_000f), Math.round(dangerMs / 60_000f), alerts,
                startLoc, endLoc, driver, new ArrayList<>(points));
        }
    }

    // ------------------------------------------------------------ text builders

    public static final String NO_LOCATION = "not available (phone location is off)";

    public static String mapsLink(double lat, double lon) {
        return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lon);
    }

    public static String fmt(long ms, String pattern) {
        return new SimpleDateFormat(pattern, Locale.ENGLISH).format(new Date(ms));
    }

    public static String driverOrDefault(String name) {
        return (name == null || name.trim().isEmpty()) ? "The driver" : name.trim();
    }

    public static String alertSms(String driver, String score, String driveMin, String location, long nowMs, boolean test) {
        return (test ? "TEST MESSAGE - please ignore.\n\n" : "")
            + "Jaagrit SAFETY ALERT\n\n"
            + driverOrDefault(driver) + " is falling asleep while driving.\n\n"
            + "Time: " + fmt(nowMs, "hh:mm a") + "\n"
            + "Fatigue score: " + score + "/100\n"
            + "Driving for: " + driveMin + " min\n\n"
            + "Live location: " + location + "\n\n"
            + "Please CALL them now and ask them to stop the vehicle safely and rest. "
            + "If they don't answer, call again or contact someone nearby.";
    }

    public static String tripSummaryText(Trip t) {
        Rating r = ratingFor(t.level());
        return "Jaagrit TRIP SUMMARY\n\n"
            + "Driver: " + driverOrDefault(t.driver) + "\n"
            + "Started: " + fmt(t.startMs, "dd MMM yyyy, hh:mm a") + "\n"
            + "Ended: " + fmt(t.endMs, "hh:mm a") + "\n"
            + "Duration: " + t.minutes + " min\n\n"
            + "Average fatigue: " + t.avg + "/100\n"
            + "Peak fatigue: " + t.peak + "/100\n"
            + "Time tired (40+): " + t.tiredMin + " min\n"
            + "Time in danger (70+): " + t.dangerMin + " min\n"
            + "Alert SMS sent: " + t.alerts + "\n\n"
            + "Rating: " + r.title + " - " + r.message + "\n\n"
            + "Start point: " + t.startLoc + "\n"
            + "End point: " + t.endLoc;
    }

    private static String csvCell(String s) {
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    public static String tripsCsv(List<Trip> trips) {
        StringBuilder sb = new StringBuilder("Start,End,Duration (min),Average,Peak,Tired (min),Danger (min),Alerts,Rating,Driver,Start location,End location\n");
        for (Trip t : trips) {
            String[] row = { fmt(t.startMs, "yyyy-MM-dd HH:mm"), fmt(t.endMs, "yyyy-MM-dd HH:mm"),
                String.valueOf(t.minutes), String.valueOf(t.avg), String.valueOf(t.peak), String.valueOf(t.tiredMin),
                String.valueOf(t.dangerMin), String.valueOf(t.alerts), ratingFor(t.level()).title,
                driverOrDefault(t.driver), t.startLoc, t.endLoc };
            for (int i = 0; i < row.length; i++) { if (i > 0) sb.append(','); sb.append(csvCell(row[i])); }
            sb.append('\n');
        }
        return sb.toString();
    }
}
