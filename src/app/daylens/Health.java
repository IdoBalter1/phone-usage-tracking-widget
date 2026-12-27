package app.daylens;

import android.content.Context;
import android.content.pm.PackageManager;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.AggregateRecordsResponse;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord;
import android.health.connect.datatypes.ActivityIntensityRecord;
import android.health.connect.datatypes.AggregationType;
import android.health.connect.datatypes.DataOrigin;
import android.health.connect.datatypes.ExerciseSessionRecord;
import android.health.connect.datatypes.SleepSessionRecord;
import android.health.connect.datatypes.TotalCaloriesBurnedRecord;
import android.health.connect.datatypes.units.Energy;
import android.os.Build;
import android.os.OutcomeReceiver;
import android.os.ext.SdkExtensions;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Reads from Health Connect. Every call blocks, so never use it on the main thread. */
final class Health {
    static final String STEPS = "android.permission.health.READ_STEPS";
    static final String SLEEP = "android.permission.health.READ_SLEEP";
    static final String HEART = "android.permission.health.READ_HEART_RATE";
    static final String RESTING = "android.permission.health.READ_RESTING_HEART_RATE";
    static final String BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";

    static final class Night {
        long start, end, asleepMs;
        /** Start, end and stage type of each part. */
        final List<long[]> stages = new ArrayList<>();
    }

    private Health() {}

    static boolean has(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    static final String CALORIES = "android.permission.health.READ_TOTAL_CALORIES_BURNED";
    static final String ACTIVE_CALORIES = "android.permission.health.READ_ACTIVE_CALORIES_BURNED";
    static final String EXERCISE = "android.permission.health.READ_EXERCISE";
    static final String INTENSITY = "android.permission.health.READ_ACTIVITY_INTENSITY";
    static final String[] ALL = {STEPS, SLEEP, HEART, RESTING, CALORIES, ACTIVE_CALORIES, EXERCISE, INTENSITY,
            BACKGROUND};

    /** What an older Android may not know. It can never be allowed there, so it is asked for only once. */
    static boolean optional(String permission) {
        return permission.equals(BACKGROUND) || permission.equals(INTENSITY);
    }

    /** Without the background permission, Android gives health data only while the app is on screen. */
    static boolean readable(Context c) {
        return MainActivity.visible || has(c, BACKGROUND);
    }

    /** The watch's own figure if there is one, else what Health Connect makes of all sources. */
    static <T> T total(Context c, AggregationType<T> type, long from, long to) throws Exception {
        T watch = aggregate(c, type, from, to, Store.GOOGLE_HEALTH);
        return watch != null ? watch : aggregate(c, type, from, to, null);
    }

    private static <T> T aggregate(Context c, AggregationType<T> type, long from, long to, String source)
            throws Exception {
        AggregateRecordsRequest.Builder<T> b =
                new AggregateRecordsRequest.Builder<T>(range(from, to)).addAggregationType(type);
        if (source != null) b.addDataOriginsFilter(origin(source));
        AggregateRecordsResponse<T> r = await(done -> manager(c).aggregate(b.build(), Runnable::run, done));
        // With no app behind it, a total can be Health Connect's own guess (a resting burn, for one).
        return r.getDataOrigins(type).isEmpty() ? null : r.get(type);
    }

    /** Calories of the whole day with resting, as Google Health shows them. In kcal, or null. */
    static Long calories(Context c, long from, long to) throws Exception {
        return kcal(total(c, TotalCaloriesBurnedRecord.ENERGY_TOTAL, from, to));
    }

    static Long activeCalories(Context c, long from, long to) throws Exception {
        return kcal(total(c, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, from, to));
    }

    private static Long kcal(Energy e) {
        return e == null ? null : Math.round(e.getInCalories() / 1000);
    }

    /** Moderate and vigorous time in ms, or null. Health Connect knows it since an update of 2025. */
    static Long intensity(Context c, long from, long to) throws Exception {
        if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) < 16) return null;
        Duration d = total(c, ActivityIntensityRecord.DURATION_TOTAL, from, to);
        return d == null ? null : d.toMillis();
    }

    static Long exercise(Context c, long from, long to) throws Exception {
        return total(c, ExerciseSessionRecord.EXERCISE_DURATION_TOTAL, from, to);
    }

    /** The longest sleep that ended within the day, or null. */
    static Night night(Context c, long dayStart, long dayEnd, String source) throws Exception {
        Night best = null;
        for (SleepSessionRecord s : sleep(c, dayStart - 18 * 3_600_000L, dayEnd, source)) {
            long end = s.getEndTime().toEpochMilli();
            if (end < dayStart || end >= dayEnd) continue;
            Night n = new Night();
            n.start = s.getStartTime().toEpochMilli();
            n.end = end;
            for (SleepSessionRecord.Stage st : s.getStages()) {
                long a = st.getStartTime().toEpochMilli(), b = st.getEndTime().toEpochMilli();
                n.stages.add(new long[] {a, b, st.getType()});
                if (asleep(st.getType())) n.asleepMs += b - a;
            }
            if (n.stages.isEmpty()) n.asleepMs = n.end - n.start;
            if (best == null || n.asleepMs > best.asleepMs) best = n;
        }
        return best;
    }

    /** Which apps saved any sleep in this time. */
    static Set<String> sleepSources(Context c, long from, long to) throws Exception {
        Set<String> out = new TreeSet<>();
        for (SleepSessionRecord s : sleep(c, from, to, Store.ANY_SOURCE)) {
            out.add(s.getMetadata().getDataOrigin().getPackageName());
        }
        return out;
    }

    static boolean asleep(int stage) {
        return stage == 2 || stage == 4 || stage == 5 || stage == 6;
    }

    private static List<SleepSessionRecord> sleep(Context c, long from, long to, String source) throws Exception {
        ReadRecordsRequestUsingFilters.Builder<SleepSessionRecord> b =
                new ReadRecordsRequestUsingFilters.Builder<>(SleepSessionRecord.class)
                        .setTimeRangeFilter(range(from, to)).setPageSize(500);
        if (!Store.ANY_SOURCE.equals(source)) b.addDataOrigins(origin(source));
        ReadRecordsResponse<SleepSessionRecord> r =
                await(done -> manager(c).readRecords(b.build(), Runnable::run, done));
        return r.getRecords();
    }

    private static HealthConnectManager manager(Context c) {
        return c.getSystemService(HealthConnectManager.class);
    }

    private static TimeInstantRangeFilter range(long from, long to) {
        return new TimeInstantRangeFilter.Builder()
                .setStartTime(Instant.ofEpochMilli(from)).setEndTime(Instant.ofEpochMilli(to)).build();
    }

    private static DataOrigin origin(String pkg) {
        return new DataOrigin.Builder().setPackageName(pkg).build();
    }

    private static <T> T await(Consumer<OutcomeReceiver<T, HealthConnectException>> call) throws Exception {
        CompletableFuture<T> f = new CompletableFuture<>();
        call.accept(new OutcomeReceiver<T, HealthConnectException>() {
            @Override public void onResult(T result) { f.complete(result); }
            @Override public void onError(HealthConnectException e) { f.completeExceptionally(e); }
        });
        return f.get(8, TimeUnit.SECONDS);
    }
}
