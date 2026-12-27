package app.daylens;

import android.content.Context;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.health.connect.datatypes.StepsRecord;
import android.util.Log;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Brings the saved days up to date, then redraws both widgets. */
final class Refresher {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final int EVENT_DAYS = 5, HEALTH_DAYS = 30;
    private static final long HOUR = 3_600_000L;

    private Refresher() {}

    static void start(Context context, Runnable done) {
        Context c = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                refresh(c);
            } catch (RuntimeException e) {
                Log.e("Daylens", "Refresh failed", e);
            } finally {
                Widgets.draw(c);
                if (done != null) done.run();
            }
        });
    }

    private static void refresh(Context c) {
        LocalDate today = LocalDate.now();
        if (Phone.allowed(c)) {
            for (int i = 0; i < EVENT_DAYS; i++) phone(c, today.minusDays(i), i == 0);
        }
        if (!Health.readable(c)) return;   // keep what was read last
        boolean filled = Store.prefs(c).getBoolean("healthFilled5", false);
        boolean ok = true;
        // The watch can sync late, so the last days are read again each time.
        for (int i = 0; i < (filled ? 3 : HEALTH_DAYS); i++) ok &= health(c, today.minusDays(i));
        if (ok && Health.has(c, Health.SLEEP)) Store.prefs(c).edit().putBoolean("healthFilled5", true).apply();
    }

    private static void phone(Context c, LocalDate date, boolean isToday) {
        if (!isToday && Store.day(c, date).optBoolean("phoneFinal")) return;
        long from = start(date), to = isToday ? System.currentTimeMillis() : start(date.plusDays(1));
        PhoneDay p = Phone.read(c, from, to);
        if (p == null) return;
        Store.update(c, date, d -> {
            d.put("total", p.totalMs).put("opens", p.opens).put("checks", p.quickChecks)
                    .put("autopilot", p.autopilot).put("phoneFinal", !isToday);
            JSONObject apps = new JSONObject();
            for (Map.Entry<String, Long> e : p.appMs.entrySet()) apps.put(e.getKey(), e.getValue());
            d.put("apps", apps);
            d.put("sessions", pairs(p.sessions));
        });
    }

    /** False if something that is allowed could not be read. Then the saved values stay. */
    private static boolean health(Context c, LocalDate date) {
        long from = start(date), to = Math.min(start(date.plusDays(1)), System.currentTimeMillis());
        boolean ok = true;
        if (Health.has(c, Health.STEPS)) {
            ok &= attempt(() -> put(c, date, "steps", Health.total(c, StepsRecord.STEPS_COUNT_TOTAL, from, to)));
        }
        if (Health.has(c, Health.RESTING)) {
            ok &= attempt(() -> put(c, date, "resting", Health.total(c, RestingHeartRateRecord.BPM_AVG, from, to)));
        }
        if (Health.has(c, Health.HEART)) {
            ok &= attempt(() -> put(c, date, "heart", Health.total(c, HeartRateRecord.BPM_AVG, from, to)));
        }
        if (Health.has(c, Health.CALORIES)) {
            ok &= attempt(() -> put(c, date, "calories", Health.calories(c, from, to)));
        }
        if (Health.has(c, Health.ACTIVE_CALORIES)) {
            ok &= attempt(() -> put(c, date, "activeCalories", Health.activeCalories(c, from, to)));
        }
        if (Health.has(c, Health.INTENSITY)) {
            ok &= attempt(() -> put(c, date, "intensity", Health.intensity(c, from, to)));
        }
        if (Health.has(c, Health.EXERCISE)) {
            ok &= attempt(() -> put(c, date, "exercise", Health.exercise(c, from, to)));
        }
        if (Health.has(c, Health.SLEEP)) {
            ok &= attempt(() -> night(c, date, Health.night(c, from, to, Store.sleepSource(c))));
        }
        return ok;
    }

    private static void night(Context c, LocalDate date, Health.Night n) {
        long lastUse = n != null && Phone.allowed(c) ? lastUseBefore(c, n.start) : 0;
        Store.update(c, date, d -> {
            if (n == null) {
                for (String k : new String[] {"asleep", "sleepStart", "sleepEnd", "stages", "lastUse"}) d.remove(k);
                return;
            }
            d.put("asleep", n.asleepMs).put("sleepStart", n.start).put("sleepEnd", n.end)
                    .put("stages", pairs(n.stages));
            // The system's log may be gone by now: then an earlier result stays.
            if (lastUse > 0) d.put("lastUse", lastUse);
        });
    }

    /** When the phone was last put down before falling asleep, or 0 if not known. */
    static long lastUseBefore(Context c, long sleepStart) {
        PhoneDay p = Phone.read(c, sleepStart - 10 * HOUR, sleepStart);
        if (p == null || p.sessions.isEmpty()) return 0;
        return p.sessions.get(p.sessions.size() - 1)[1];
    }

    private interface Task {
        void run() throws Exception;
    }

    private static boolean attempt(Task t) {
        try {
            t.run();
            return true;
        } catch (Exception e) {
            Log.w("Daylens", "Health Connect did not answer", e);
            return false;
        }
    }

    private static void put(Context c, LocalDate date, String key, Long value) {
        if (value != null) Store.update(c, date, d -> d.put(key, value.longValue()));
    }

    private static JSONArray pairs(List<long[]> rows) throws org.json.JSONException {
        JSONArray out = new JSONArray();
        for (long[] row : rows) {
            JSONArray a = new JSONArray();
            for (long v : row) a.put(v);
            out.put(a);
        }
        return out;
    }

    static long start(LocalDate date) {
        return date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
