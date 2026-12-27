package app.daylens;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.json.JSONObject;

/** Fills the widgets from the saved day. Android picks the version that fits the size on screen. */
final class Widgets {
    private static final SizeF TINY = new SizeF(120, 90), SMALL = new SizeF(120, 130),
            SHORT = new SizeF(255, 90), WIDE = new SizeF(255, 130), FULL = new SizeF(255, 172),
            TALL = new SizeF(255, 290), HUGE = new SizeF(255, 380);
    static final SizeF[] HOME = {TINY, SMALL, SHORT, WIDE, FULL, TALL, HUGE};
    /** An app used for less than this is not worth a line. */
    static final long MIN_APP_MS = 5 * 60_000;
    private static final int[] MOODS = {R.id.mood1, R.id.mood2, R.id.mood3, R.id.mood4, R.id.mood5};

    private static final int[] LOCK_NAMES = {R.id.lock_name1, R.id.lock_name2, R.id.lock_name3},
            LOCK_VALUES = {R.id.lock_value1, R.id.lock_value2, R.id.lock_value3};

    private Widgets() {}

    static void draw(Context c) {
        send(c, PhoneWidget.class, HOME, size -> home(c, size));
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] rectangles = m.getAppWidgetIds(new ComponentName(c, PhoneLockWidget.class));
        if (rectangles.length > 0) m.updateAppWidget(rectangles, lock(c, false));
        int[] circles = m.getAppWidgetIds(new ComponentName(c, DialLockWidget.class));
        if (circles.length > 0) m.updateAppWidget(circles, lock(c, true));
    }

    private static void send(Context c, Class<? extends AppWidgetProvider> type, SizeF[] at,
            Function<SizeF, RemoteViews> make) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, type));
        if (ids.length == 0) return;
        Map<SizeF, RemoteViews> sizes = new LinkedHashMap<>();
        for (SizeF s : at) sizes.put(s, make.apply(s));
        m.updateAppWidget(ids, new RemoteViews(sizes));
    }

    static RemoteViews home(Context c, SizeF size) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        boolean wide = size.getWidth() >= WIDE.getWidth(), full = size.getHeight() >= FULL.getHeight();
        boolean tall = size.getHeight() >= TALL.getHeight(), huge = size.getHeight() >= HUGE.getHeight();
        LocalDate today = LocalDate.now();
        JSONObject d = Store.day(c, today);
        v.setOnClickPendingIntent(R.id.phone_part, open(c, MainActivity.PHONE));
        v.setOnClickPendingIntent(R.id.health_part, open(c, MainActivity.HEALTH));
        if (size.getHeight() < SMALL.getHeight()) {
            int side = Math.round(16 * Art.density(c)), edge = side / 4;
            v.setViewPadding(android.R.id.background, side, edge, side, edge);
            v.setViewLayoutHeight(R.id.total, 20, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutHeight(R.id.opens, 20, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutHeight(R.id.sleep, 20, TypedValue.COMPLEX_UNIT_DIP);
            v.setViewLayoutMargin(R.id.health_part, RemoteViews.MARGIN_TOP, 3, TypedValue.COMPLEX_UNIT_DIP);
        }
        phone(c, v, d, today, wide, full, tall, huge);
        health(c, v, d, wide, tall);
        return v;
    }

    private static void phone(Context c, RemoteViews v, JSONObject d, LocalDate today, boolean wide,
            boolean full, boolean tall, boolean huge) {
        String opens = number(d.optLong("opens"));
        v.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(c, 1,
                new Intent(c, PhoneWidget.class).setAction(PhoneWidget.REFRESH), PendingIntent.FLAG_IMMUTABLE));
        v.setTextViewText(R.id.total, Fmt.duration(d.optLong("total")));
        v.setTextViewText(R.id.total_label, !Phone.allowed(c) ? "Tap to set up"
                : wide ? "screen time" : "screen time, " + opens + " opens");
        v.setTextViewText(R.id.opens, opens);
        show(v, R.id.opens_part, wide);
        show(v, R.id.refresh, wide);
        show(v, R.id.band, full);
        v.setImageViewBitmap(R.id.band, Art.dayBand(c, 330, 34, d.optJSONArray("sessions"),
                Refresher.start(today), Refresher.start(today.plusDays(1)), System.currentTimeMillis()));

        show(v, R.id.split_group, tall);
        long[] groups = new long[Store.GROUPS.length];
        for (int i = 0; i < groups.length; i++) groups[i] = Store.groupMs(c, d, Store.GROUPS[i]);
        v.setImageViewBitmap(R.id.split, Art.split(c, 330, 8, groups));
        v.setTextViewText(R.id.growth, "Growth " + Fmt.duration(groups[0] + groups[1]));
        v.setTextViewText(R.id.feed, "Feed " + Fmt.duration(groups[3]));

        List<String> top = huge ? topApps(d) : List.of();
        show(v, R.id.apps, !top.isEmpty());
        v.removeAllViews(R.id.apps);
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            String pkg = top.get(i);
            RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.app_row);
            row.setTextViewText(R.id.name, Phone.label(c, pkg));
            row.setTextViewText(R.id.time, Fmt.duration(appMs(d, pkg)));
            int g = List.of(Store.GROUPS).indexOf(Store.group(c, pkg));
            row.setColorStateList(R.id.dot, "setImageTintList", Art.GROUP_COLORS[Math.max(g, 0)]);
            v.addView(R.id.apps, row);
        }
    }

    private static void health(Context c, RemoteViews v, JSONObject d, boolean wide, boolean tall) {
        fillHealth(c, v, d);
        String steps = d.has("steps") ? number(d.optLong("steps")) : "\u2013";
        v.setTextViewText(R.id.sleep, d.has("asleep") ? Fmt.duration(d.optLong("asleep")) : "\u2013");
        v.setTextViewText(R.id.sleep_label,
                Health.has(c, Health.SLEEP) || d.has("asleep") ? "sleep, " + steps + " steps" : "Tap to set up");
        show(v, R.id.sleep_part, !wide);
        show(v, R.id.health_stats, wide);
        show(v, R.id.night, tall);
        v.setImageViewBitmap(R.id.night, Art.night(c, 330, 44, d));

        show(v, R.id.mood_group, tall);
        int mood = d.optInt("mood");
        for (int i = 0; i < MOODS.length; i++) {
            boolean on = mood == i + 1;
            v.setInt(MOODS[i], "setBackgroundResource", on ? R.drawable.mood_on : R.drawable.mood_off);
            v.setTextColor(MOODS[i], c.getColor(on ? R.color.surface : R.color.ink));
            v.setContentDescription(MOODS[i], "Mood " + (i + 1) + " of 5" + (on ? ", chosen" : ""));
            v.setOnClickPendingIntent(MOODS[i], PendingIntent.getBroadcast(c, 10 + i,
                    new Intent(c, PhoneWidget.class).setAction(PhoneWidget.MOOD).putExtra("mood", i + 1),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }

    static RemoteViews lock(Context c, boolean small) {
        LocalDate today = LocalDate.now();
        JSONObject d = Store.day(c, today);
        boolean glance = Store.prefs(c).getBoolean("glance", true);
        int page = glance ? LockTap.page(c) : 0;
        RemoteViews v = new RemoteViews(c.getPackageName(), small ? R.layout.lock_circle
                : page == 0 ? R.layout.lock_rectangle : R.layout.lock_lines);
        if (page > 0) {
            String[][] lines = lockPage(c, d, page);
            for (int i = 0; i < (small ? 1 : LOCK_NAMES.length); i++) {
                v.setTextViewText(small ? R.id.lock_label : LOCK_NAMES[i], lines[i][0]);
                v.setTextViewText(small ? R.id.lock_value : LOCK_VALUES[i], lines[i][1]);
            }
        } else {
            v.setTextViewText(R.id.lock_value, Fmt.duration(d.optLong("total")));
            v.setTextViewText(R.id.lock_label, number(d.optLong("opens")) + " opens");
            if (!small) v.setTextViewText(R.id.lock_sleep, d.has("asleep")
                    ? Fmt.duration(d.optLong("asleep")) + " sleep" : "screen time today");
        }
        if (small || page == 0) v.setImageViewBitmap(R.id.lock_band, Art.lockBand(c, small ? 44 : 136, small ? 6 : 9,
                d.optJSONArray("sessions"), Refresher.start(today), Refresher.start(today.plusDays(1)),
                System.currentTimeMillis()));
        // A message, not a screen: Samsung asks for an unlock before a widget opens a screen.
        v.setOnClickPendingIntent(R.id.lock_root, glance
                ? PendingIntent.getBroadcast(c, 2, new Intent(c, LockTap.class)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE)
                : open(c, MainActivity.PHONE));
        return v;
    }

    /** Three lines, a name and a number each: top apps, health, habits. */
    private static String[][] lockPage(Context c, JSONObject d, int page) {
        String[] h = healthNumbers(c, d);
        if (page == 2) return new String[][] {{"sleep", h[0]}, {"steps", h[1]}, {"kcal", h[2]}};
        if (page == 3) return new String[][] {{"quick checks", number(d.optLong("checks"))},
                {"feed", Fmt.duration(Store.groupMs(c, d, "scroll"))}, {"active", h[3]}};
        String[][] out = {{"no top apps yet", ""}, {"", ""}, {"", ""}};
        List<String> top = topApps(d);
        for (int i = 0; i < Math.min(out.length, top.size()); i++) {
            out[i] = new String[] {Phone.label(c, top.get(i)), Fmt.duration(appMs(d, top.get(i)))};
        }
        return out;
    }

    /** Four numbers that the widget and the lock screen card share. */
    private static void fillHealth(Context c, RemoteViews v, JSONObject d) {
        String[] s = healthNumbers(c, d);
        v.setTextViewText(R.id.h_sleep, s[0]);
        v.setTextViewText(R.id.h_steps, s[1]);
        v.setTextViewText(R.id.h_calories, s[2]);
        v.setTextViewText(R.id.h_active, s[3]);
    }

    /** Sleep, steps, calories, active time. */
    static String[] healthNumbers(Context c, JSONObject d) {
        String key = Store.calorieKey(Store.days(c)), none = "\u2013";
        return new String[] {d.has("asleep") ? Fmt.duration(d.optLong("asleep")) : none,
                d.has("steps") ? number(d.optLong("steps")) : none,
                d.has(key) ? number(d.optLong(key)) : none,
                Store.active(d) >= 0 ? Fmt.duration(Store.active(d)) : none};
    }

    static List<String> topApps(JSONObject day) {
        JSONObject apps = day.optJSONObject("apps");
        List<String> out = new ArrayList<>();
        if (apps == null) return out;
        for (Iterator<String> it = apps.keys(); it.hasNext(); ) {
            String pkg = it.next();
            if (apps.optLong(pkg) >= MIN_APP_MS) out.add(pkg);
        }
        out.sort((a, b) -> Long.compare(apps.optLong(b), apps.optLong(a)));
        return out;
    }

    static long appMs(JSONObject day, String pkg) {
        return day.optJSONObject("apps").optLong(pkg);
    }

    static String number(long n) {
        return String.format(Locale.getDefault(), "%,d", n);
    }

    /** Each page has its own action: Android takes intents that differ only in extras for the same one. */
    private static PendingIntent open(Context c, String page) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).setAction(page),
                PendingIntent.FLAG_IMMUTABLE);
    }

    private static void show(RemoteViews v, int id, boolean visible) {
        v.setViewVisibility(id, visible ? View.VISIBLE : View.GONE);
    }
}
