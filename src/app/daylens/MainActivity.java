package app.daylens;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToLongFunction;
import org.json.JSONObject;

/** Three tabs: phone habits, health, and settings. */
public class MainActivity extends Activity {
    static final String PHONE = "app.daylens.PHONE", HEALTH = "app.daylens.HEALTH";
    static volatile boolean visible;
    private static final String[] TABS = {"Phone", "Health", "Settings"}, RANGE_NAMES = {"7 days", "30 days", "3 months"};
    private static final int[] RANGES = {7, 30, 91};
    private static final int TOP_APPS = 5;
    private int tab;
    private LinearLayout page;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(40));
        scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        setContentView(scroll);
        RefreshJob.schedule(this);
        if (state == null) go(getIntent()); else tab = state.getInt("tab");
    }

    /** The app is open already, and the widget was tapped again. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        go(i);
        scroll.scrollTo(0, 0);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    private void go(Intent i) {
        String action = i == null ? null : i.getAction();
        if (PHONE.equals(action)) tab = 0;
        if (HEALTH.equals(action)) tab = 1;
        if (Intent.ACTION_VIEW_PERMISSION_USAGE.equals(action)) tab = 2;   // it asks for the privacy text
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        build();
        refresh();
    }

    @Override protected void onPause() {
        visible = false;
        super.onPause();
    }

    private void refresh() {
        Refresher.start(this, () -> runOnUiThread(() -> {
            if (!isDestroyed()) build();
        }));
    }

    void build() {
        int at = scroll.getScrollY();
        page.removeAllViews();
        setup();
        choice(TABS, tab, true, i -> {
            tab = i;
            scroll.scrollTo(0, 0);
            build();
        });
        JSONObject days = Store.days(this);
        if (tab == 0) phone(days);
        else if (tab == 1) health(days);
        else settings();
        scroll.post(() -> scroll.scrollTo(0, at));
    }

    void show(int tab) {
        this.tab = tab;
        build();
    }

    private void phone(JSONObject days) {
        range();
        chart(days, "Screen time", "total", d -> d.optLong("total"), Chart.Unit.TIME, R.color.mark);
        apps(days);
        chart(days, "Feed time", "apps", d -> Store.groupMs(this, d, "scroll"), Chart.Unit.TIME, R.color.scroll);
        chart(days, "Growth time", "apps",
                d -> Store.groupMs(this, d, "learn") + Store.groupMs(this, d, "create"),
                Chart.Unit.TIME, R.color.learn);
        note("Feed is Scroll apps. Growth is Learn and Create apps.");
        chart(days, "Opens", "opens", d -> d.optLong("opens"), Chart.Unit.COUNT, R.color.mark);
        chart(days, "Quick checks", "checks", d -> d.optLong("checks"), Chart.Unit.COUNT, R.color.mark);
        note("The screen came on and went off with no unlock.");
        chart(days, "Autopilot opens", "autopilot", d -> d.optLong("autopilot"), Chart.Unit.COUNT, R.color.mark);
        note("You went back to an app within 5 minutes of leaving it.");
    }

    private void health(JSONObject days) {
        range();
        chart(days, "Sleep", "asleep", d -> d.optLong("asleep"), Chart.Unit.TIME, R.color.create);
        chart(days, "Wind-down gap", "lastUse",
                d -> Math.max(0, d.optLong("sleepStart") - d.optLong("lastUse")), Chart.Unit.TIME, R.color.create);
        note("From putting your phone down to falling asleep.");
        chart(days, "Steps", "steps", d -> d.optLong("steps"), Chart.Unit.COUNT, R.color.learn);
        String kcal = Store.calorieKey(days);
        chart(days, kcal.equals("calories") ? "Calories burned" : "Active calories burned", kcal,
                d -> d.optLong(kcal), Chart.Unit.COUNT, R.color.connect);
        boolean intensity = days.toString().contains("\"intensity\"");
        chart(days, "Active minutes", intensity ? "intensity" : "exercise", Store::active,
                Chart.Unit.TIME, R.color.learn);
        if (intensity || days.toString().contains("\"exercise\"")) {
            note(intensity ? "Moderate and vigorous activity." : "Time in workouts. Your watch shares no other active time.");
        }
        chart(days, "Resting heart rate", "resting", d -> d.optLong("resting"), Chart.Unit.BPM, R.color.scroll);
        chart(days, "Mood", "mood", d -> d.optLong("mood"), Chart.Unit.MOOD, R.color.connect);
    }

    private void settings() {
        heading("Lock screen");
        text("Touch and hold your lock screen, unlock it, and tap the widget area under the clock. Find Daylens in "
                + "the list and add it. The bar is your day from midnight to midnight, with a mark wherever you used the phone.",
                15, R.color.ink);
        boolean glance = Store.prefs(this).getBoolean("glance", true);
        android.widget.Switch s = new android.widget.Switch(this);
        s.setText("A tap shows details without unlocking");
        s.setTextSize(15);
        s.setTextColor(getColor(R.color.ink));
        s.setMinHeight(dp(48));
        s.setChecked(glance);
        s.setOnCheckedChangeListener((v, on) -> {
            Store.prefs(this).edit().putBoolean("glance", on).apply();
            Widgets.draw(this);
            build();
        });
        page.addView(s, new LinearLayout.LayoutParams(-1, -2));
        note("Anyone holding your phone can then see your screen time, top apps and health numbers. "
                + "Mood never shows there.");
        if (glance) note(lastTap());
        heading("Home screen");
        text("Touch and hold the home screen and tap Widgets, or use this button.", 15, R.color.ink);
        addWidget(PhoneWidget.class, "Add widget");
        heading("Sleep source");
        text(sourceName(Store.sleepSource(this)), 15, R.color.ink);
        button("Change sleep source", v -> pickSource());
        heading("Privacy");
        text("Daylens reads your app activity, steps, sleep, calories, workouts and heart rate to show them to you here and in its "
                + "widgets. It has no internet access, so nothing leaves this phone. Uninstalling it deletes "
                + "its history.", 15, R.color.muted);
    }

    /** What came of the last tap on the lock screen widget, since that depends on the phone. */
    private String lastTap() {
        long at = Store.prefs(this).getLong("tapAt", 0);
        if (at == 0) return "Last tap: none has reached Daylens yet.";
        String when = "Last tap: " + android.text.format.DateUtils.formatDateTime(this, at,
                android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_TIME
                        | android.text.format.DateUtils.FORMAT_ABBREV_ALL) + ". ";
        return when + switch (Store.prefs(this).getString("tapResult", "")) {
            case LockTap.CARD -> "The card opened over the lock screen.";
            case LockTap.PAGE -> "The phone blocked the card, so the widget turned a page.";
            default -> "The phone was already unlocked when the tap arrived.";
        };
    }

    private int days() {
        return RANGES[Math.min(RANGES.length - 1, Math.max(0, Store.prefs(this).getInt("range", 0)))];
    }

    private void range() {
        choice(RANGE_NAMES, Store.prefs(this).getInt("range", 0), false, i -> {
            Store.prefs(this).edit().putInt("range", i).apply();
            build();
        });
        note(days() > 31 ? "Each bar is a week, as a mean per day. Tap one for its number."
                : "Tap a bar for its number. The mean leaves out today, which is not over.");
    }

    /** A row of choices with one chosen: the tabs, and the time range. */
    private void choice(String[] names, int chosen, boolean big, java.util.function.IntConsumer pick) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            boolean on = i == chosen;
            TextView t = label(names[i], big ? 16 : 14, on ? big ? R.color.ink : R.color.surface : R.color.muted);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(big ? 48 : 40));
            t.setSelected(on);
            t.setContentDescription(names[i] + (on ? ", selected" : ""));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            if (big) {
                t.setTypeface(android.graphics.Typeface.create(on ? "sans-serif-medium" : "sans-serif", 0));
                t.setPaintFlags(on ? t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG : t.getPaintFlags());
            } else {
                g.setCornerRadius(dp(20));
                g.setColor(getColor(on ? R.color.ink : R.color.track));
                t.setBackground(g);
            }
            t.setOnClickListener(v -> pick.accept(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (!big && i > 0) lp.setMarginStart(dp(8));
            row.addView(t, lp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        page.addView(row, lp);
    }

    private void setup() {
        TextView title = text("Daylens", 28, R.color.ink);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        if (!Phone.allowed(this)) {
            text("To count screen time and opens, turn on usage access for Daylens.", 15, R.color.ink);
            button("Allow usage access", v -> {
                Intent i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + getPackageName()));
                if (i.resolveActivity(getPackageManager()) == null) i.setData(null);
                startActivity(i);
            });
        }
        if (Store.prefs(this).getBoolean("glance", true) && !Settings.canDrawOverlays(this)) {
            text("To open the breakdown on your lock screen with no PIN, let Daylens appear on top.", 15, R.color.ink);
            button("Allow on lock screen", v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()))));
        }
        List<String> missing = new ArrayList<>();
        for (String p : Health.ALL) {
            boolean skip = Health.optional(p) && Store.prefs(this).getBoolean("asked:" + p, false);
            if (!Health.has(this, p) && !skip) missing.add(p);
        }
        if (!missing.isEmpty()) {
            text("To show sleep, steps, calories, active minutes and heart rate, allow Daylens to read them from Health Connect.",
                    15, R.color.ink);
            button("Allow health data", v -> requestPermissions(missing.toArray(new String[0]), 1));
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (results.length == 0) return;
        for (String p : permissions) {
            if (Health.optional(p)) Store.prefs(this).edit().putBoolean("asked:" + p, true).apply();
        }
        for (String p : Health.ALL) if (Health.has(this, p)) return;
        // Android stops asking after two refusals. Then only the settings page is left.
        startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"));
    }

    /** Asks the home screen to place the widget, for when its own widget list does not show it. */
    private void addWidget(Class<?> type, String title) {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        ComponentName widget = new ComponentName(this, type);
        if (m.getAppWidgetIds(widget).length > 0) return;
        button(title, v -> {
            if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(widget, null, null)) {
                new AlertDialog.Builder(this).setTitle("Your home screen did not accept it")
                        .setMessage("Hold an empty spot on the home screen, tap Widgets, and search for Daylens. "
                                + "If it is not there, restart the phone and look again.")
                        .setPositiveButton("OK", null).show();
            }
        });
    }

    private void chart(JSONObject days, String name, String key, ToLongFunction<JSONObject> value,
            Chart.Unit unit, int color) {
        Chart chart = new Chart(this, name, days, key, value, unit, color, days());
        if (chart.isEmpty()) {
            text(name + ": nothing recorded yet", 15, R.color.muted).setPadding(0, dp(24), 0, 0);
            return;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(28);
        page.addView(chart, lp);
    }

    private void note(String s) {
        text(s, 13, R.color.muted).setPadding(0, dp(6), 0, 0);
    }

    /** The few apps that take the most time. What is used for a minute or two is left out. */
    private void apps(JSONObject days) {
        Map<String, Long> ms = new HashMap<>();
        int n = 0;
        // From yesterday back. Today is not over, so it counts only on the first day.
        for (int i = days() - 1; i >= 0; i--) {
            if (i == 0 && n > 0) break;
            JSONObject d = days.optJSONObject(LocalDate.now().minusDays(i).toString());
            JSONObject a = d == null ? null : d.optJSONObject("apps");
            if (a == null) continue;
            n++;
            for (Iterator<String> it = a.keys(); it.hasNext(); ) {
                String pkg = it.next();
                ms.merge(pkg, a.optLong(pkg), Long::sum);
            }
        }
        int counted = Math.max(1, n);
        List<String> top = new ArrayList<>(ms.keySet());
        top.removeIf(pkg -> ms.get(pkg) / counted < Widgets.MIN_APP_MS);
        top.sort((a, b) -> Long.compare(ms.get(b), ms.get(a)));
        if (top.isEmpty()) return;
        text("Top apps, time a day", 15, R.color.ink).setPadding(0, dp(28), 0, dp(4));
        long most = ms.get(top.get(0));
        for (String pkg : top.subList(0, Math.min(TOP_APPS, top.size()))) {
            int g = Math.max(0, List.of(Store.GROUPS).indexOf(Store.group(this, pkg)));
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinimumHeight(dp(52));
            LinearLayout line = new LinearLayout(this);
            TextView name = label(Phone.label(this, pkg), 15, R.color.ink);
            name.setSingleLine();
            line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            line.addView(label(Store.GROUP_NAMES[g], 13, R.color.muted));
            TextView time = label(Fmt.duration(ms.get(pkg) / counted), 15, R.color.ink);
            time.setGravity(Gravity.END);
            time.setMinWidth(dp(68));
            line.addView(time);
            item.addView(line);
            LinearLayout track = new LinearLayout(this);
            View bar = new View(this);
            android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
            fill.setColor(getColor(Art.GROUP_COLORS[g]));
            fill.setCornerRadius(dp(3));
            bar.setBackground(fill);
            float share = ms.get(pkg) / (float) most;
            track.addView(bar, new LinearLayout.LayoutParams(0, dp(6), share));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, dp(6), 1 - share));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(4);
            item.addView(track, lp);
            item.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(Phone.label(this, pkg))
                    .setSingleChoiceItems(Store.GROUP_NAMES, g, (dialog, which) -> {
                        Store.prefs(this).edit().putString("group:" + pkg, Store.GROUPS[which]).apply();
                        dialog.dismiss();
                        build();
                        Widgets.draw(this);
                    }).show());
            page.addView(item);
        }
        note("Tap an app to change its group.");
    }

    private void pickSource() {
        new Thread(() -> {
            Set<String> found = new LinkedHashSet<>(List.of(Store.GOOGLE_HEALTH));
            try {
                long now = System.currentTimeMillis();
                found.addAll(Health.sleepSources(this, now - 14 * 86_400_000L, now));
            } catch (Exception e) {
                android.util.Log.w("Daylens", "No sleep sources", e);
            }
            found.add(Store.ANY_SOURCE);
            List<String> ids = new ArrayList<>(found);
            String[] names = ids.stream().map(this::sourceName).toArray(String[]::new);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                new AlertDialog.Builder(this).setTitle("Sleep source")
                        .setSingleChoiceItems(names, ids.indexOf(Store.sleepSource(this)), (dialog, which) -> {
                            Store.prefs(this).edit().putString("sleepSource", ids.get(which))
                                    .putBoolean("healthFilled5", false).apply();
                            dialog.dismiss();
                            build();
                            refresh();
                        }).show();
            });
        }).start();
    }

    private String sourceName(String pkg) {
        if (Store.GOOGLE_HEALTH.equals(pkg)) return "Google Health (your watch)";
        return Store.ANY_SOURCE.equals(pkg) ? "Any app, longest sleep" : Phone.label(this, pkg);
    }

    private void heading(String s) {
        TextView t = text(s, 20, R.color.ink);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
        t.setPadding(0, dp(32), 0, dp(4));
        t.setAccessibilityHeading(true);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = label(s, sp, color);
        page.addView(t);
        return t;
    }

    private TextView label(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(getColor(color));
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private void button(String s, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(action);
        page.addView(b, new LinearLayout.LayoutParams(-2, -2));
    }

    private int dp(int v) {
        return Math.round(v * Art.density(this));
    }
}
