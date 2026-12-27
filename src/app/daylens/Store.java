package app.daylens;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;

/** One JSON object per day, in a private file. Android itself forgets app activity after some days. */
final class Store {
    static final String[] GROUPS = {"learn", "create", "connect", "scroll", "other"};
    static final String[] GROUP_NAMES = {"Learn", "Create", "Connect", "Scroll", "Other"};
    static final String GOOGLE_HEALTH = "com.fitbit.FitbitMobile";
    static final String ANY_SOURCE = "any";

    interface Change {
        void apply(JSONObject day) throws JSONException;
    }

    private static final Map<String, String> DEFAULT_GROUPS = Map.ofEntries(
            Map.entry("com.instagram.android", "scroll"),
            Map.entry("com.zhiliaoapp.musically", "scroll"),
            Map.entry("com.facebook.katana", "scroll"),
            Map.entry("com.reddit.frontpage", "scroll"),
            Map.entry("com.twitter.android", "scroll"),
            Map.entry("com.instagram.barcelona", "scroll"),
            Map.entry("com.pinterest", "scroll"),
            Map.entry("com.snapchat.android", "scroll"),
            Map.entry("com.google.android.youtube", "scroll"),
            Map.entry("com.netflix.mediaclient", "scroll"),
            Map.entry("com.whatsapp", "connect"),
            Map.entry("org.telegram.messenger", "connect"),
            Map.entry("org.thoughtcrime.securesms", "connect"),
            Map.entry("com.google.android.apps.messaging", "connect"),
            Map.entry("com.samsung.android.messaging", "connect"),
            Map.entry("com.samsung.android.dialer", "connect"),
            Map.entry("com.samsung.android.incallui", "connect"),
            Map.entry("com.google.android.gm", "connect"),
            Map.entry("com.duolingo", "learn"),
            Map.entry("com.ichi2.anki", "learn"),
            Map.entry("com.amazon.kindle", "learn"),
            Map.entry("com.audible.application", "learn"),
            Map.entry("org.wikipedia", "learn"),
            Map.entry("org.khanacademy.android", "learn"),
            Map.entry("com.google.android.apps.docs.editors.docs", "create"),
            Map.entry("com.google.android.apps.docs.editors.sheets", "create"),
            Map.entry("com.google.android.keep", "create"),
            Map.entry("com.samsung.android.app.notes", "create"),
            Map.entry("notion.id", "create"));

    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static String group(Context c, String pkg) {
        return prefs(c).getString("group:" + pkg, DEFAULT_GROUPS.getOrDefault(pkg, "other"));
    }

    static String sleepSource(Context c) {
        return prefs(c).getString("sleepSource", GOOGLE_HEALTH);
    }

    static synchronized JSONObject days(Context c) {
        File f = file(c);
        if (!f.exists()) return new JSONObject();
        try {
            return new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            // Keep the unreadable file for a rescue instead of writing over it.
            f.renameTo(new File(c.getFilesDir(), "days-unreadable-" + System.currentTimeMillis() + ".json"));
            return new JSONObject();
        }
    }

    static JSONObject day(Context c, LocalDate date) {
        JSONObject d = days(c).optJSONObject(date.toString());
        return d == null ? new JSONObject() : d;
    }

    static synchronized void update(Context c, LocalDate date, Change change) {
        try {
            JSONObject all = days(c);
            JSONObject d = all.optJSONObject(date.toString());
            if (d == null) d = new JSONObject();
            change.apply(d);
            all.put(date.toString(), d);
            File tmp = new File(c.getFilesDir(), "days.tmp");
            Files.write(tmp.toPath(), all.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), file(c).toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | JSONException e) {
            android.util.Log.e("Daylens", "Could not save " + date, e);
        }
    }

    /** Active time in ms: moderate and vigorous minutes if the watch shares them, else workouts. -1 with neither. */
    static long active(JSONObject day) {
        return day.has("intensity") ? day.optLong("intensity") : day.optLong("exercise", -1);
    }

    /** Which of the two calorie counts to show. The same one for all days, so that they can be compared. */
    static String calorieKey(JSONObject days) {
        for (java.util.Iterator<String> it = days.keys(); it.hasNext(); ) {
            JSONObject d = days.optJSONObject(it.next());
            if (d != null && d.has("calories")) return "calories";
        }
        return "activeCalories";
    }

    /** Milliseconds in one group of apps. Worked out on demand, so sorting an app also corrects past days. */
    static long groupMs(Context c, JSONObject day, String group) {
        JSONObject apps = day.optJSONObject("apps");
        if (apps == null) return 0;
        long sum = 0;
        for (Iterator<String> it = apps.keys(); it.hasNext(); ) {
            String pkg = it.next();
            if (group.equals(group(c, pkg))) sum += apps.optLong(pkg);
        }
        return sum;
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "days.json");
    }
}
