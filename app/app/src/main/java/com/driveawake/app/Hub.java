package com.driveawake.app;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArraySet;

/** Live state shared between the background service and the screens. */
public final class Hub {
    private Hub() {}

    public static final int C_STOPPED = 0, C_NO_BLUETOOTH = 1, C_BT_OFF = 2, C_NO_PERMISSION = 3,
        C_SEARCHING = 4, C_NOT_FOUND = 5, C_CONNECTING = 6, C_CONNECTED = 7;

    public static volatile boolean running;
    public static volatile int conn = C_STOPPED;
    public static volatile Logic.Status latest;
    public static volatile long lastStatusMs;
    public static volatile Logic.Prediction prediction;
    public static volatile Logic.TripTracker trip;
    public static volatile int countdown = -1;          // seconds left before the auto-call, -1 = none
    public static volatile String countdownName = "";
    public static volatile long snoozedUntil;

    private static final List<Logic.Point> recent = new ArrayList<>();   // last 10 minutes of scores
    private static final CopyOnWriteArraySet<Runnable> listeners = new CopyOnWriteArraySet<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void addPoint(Logic.Point p) {
        synchronized (recent) {
            recent.add(p);
            while (!recent.isEmpty() && recent.get(0).timeMs < p.timeMs - 10 * 60_000L) recent.remove(0);
        }
    }

    public static List<Logic.Point> recentPoints() {
        synchronized (recent) { return new ArrayList<>(recent); }
    }

    public static List<Integer> recentScores() {
        List<Integer> out = new ArrayList<>();
        for (Logic.Point p : recentPoints()) out.add(p.score);
        return out;
    }

    public static void clearRecent() { synchronized (recent) { recent.clear(); } }

    public static void listen(Runnable r) { listeners.add(r); }
    public static void unlisten(Runnable r) { listeners.remove(r); }

    /** Tell every open screen to refresh (always on the main thread). */
    public static void changed() {
        MAIN.post(() -> { for (Runnable r : listeners) r.run(); });
    }
}
