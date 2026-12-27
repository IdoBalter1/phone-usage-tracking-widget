package app.daylens;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.List;
import java.util.function.ToLongFunction;
import org.json.JSONObject;

/** The card that a tap on the lock screen widget shows, with no unlock: the whole day and the last week. No mood. */
public class GlanceActivity extends Activity {
    private static final int TOP_APPS = 5, DAYS = 7;
    private static final String[] PICKS = {"Screen time", "Opens", "Sleep", "Steps", "Calories", "Active"};
    /** When the card last came up, in time since the phone started. */
    static volatile long shownAt = -1;
    private int pick;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.glance);
        findViewById(R.id.glance_root).setOnClickListener(v -> finish());
        findViewById(R.id.glance_card).setOnClickListener(v -> { });   // a tap on the card keeps it open
        findViewById(R.id.glance_open).setOnClickListener(v -> open());
    }

    @Override protected void onResume() {
        super.onResume();
        MainActivity.visible = true;
        shownAt = android.os.SystemClock.elapsedRealtime();
        fill();
        Refresher.start(this, () -> runOnUiThread(() -> {
            if (!isDestroyed()) fill();
        }));
    }

    @Override protected void onPause() {
        MainActivity.visible = false;
        super.onPause();
    }

    private void open() {
        Intent app = new Intent(this, MainActivity.class).setAction(MainActivity.PHONE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        KeyguardManager k = getSystemService(KeyguardManager.class);
        if (!k.isKeyguardLocked()) {
            startActivity(app);
            finish();
            return;
        }
        k.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() {
                startActivity(app);
                finish();
            }
        });
    }

    private void fill() {
        LocalDate today = LocalDate.now();
        JSONObject d = Store.day(this, today);
        set(R.id.total, Fmt.duration(d.optLong("total")));
        set(R.id.opens, Widgets.number(d.optLong("opens")));
        int[] ids = {R.id.h_sleep, R.id.h_steps, R.id.h_calories, R.id.h_active};
        String[] numbers = Widgets.healthNumbers(this, d);
        for (int i = 0; i < ids.length; i++) set(ids[i], numbers[i]);
        ((ImageView) findViewById(R.id.band)).setImageBitmap(Art.dayBand(this, 304, 48, d.optJSONArray("sessions"),
                Refresher.start(today), Refresher.start(today.plusDays(1)), System.currentTimeMillis()));
        ((ImageView) findViewById(R.id.night)).setImageBitmap(Art.night(this, 304, 76, d));

        set(R.id.checks, Widgets.number(d.optLong("checks")));
        set(R.id.autopilot, Widgets.number(d.optLong("autopilot")));
        long[] groups = new long[Store.GROUPS.length];
        for (int i = 0; i < groups.length; i++) groups[i] = Store.groupMs(this, d, Store.GROUPS[i]);
        ((ImageView) findViewById(R.id.split)).setImageBitmap(Art.split(this, 304, 10, groups));
        set(R.id.growth, "Growth " + Fmt.duration(groups[0] + groups[1]));
        set(R.id.feed, "Feed " + Fmt.duration(groups[3]));
        apps(d);
        picks();
        chart();
    }

    private void apps(JSONObject d) {
        LinearLayout list = findViewById(R.id.apps);
        list.removeAllViews();
        List<String> top = Widgets.topApps(d);
        for (String pkg : top.subList(0, Math.min(TOP_APPS, top.size()))) {
            View row = getLayoutInflater().inflate(R.layout.app_row, list, false);
            row.getLayoutParams().height = dp(32);
            TextView name = row.findViewById(R.id.name), time = row.findViewById(R.id.time);
            name.setText(Phone.label(this, pkg));
            name.setTextSize(15);
            time.setText(Fmt.duration(Widgets.appMs(d, pkg)));
            time.setTextSize(15);
            int g = Math.max(0, List.of(Store.GROUPS).indexOf(Store.group(this, pkg)));
            ((ImageView) row.findViewById(R.id.dot)).setColorFilter(getColor(Art.GROUP_COLORS[g]));
            list.addView(row);
        }
    }

    /** Which number the chart shows. */
    private void picks() {
        GridLayout grid = findViewById(R.id.picks);
        grid.removeAllViews();
        for (int i = 0; i < PICKS.length; i++) {
            int index = i;
            boolean on = i == pick;
            TextView t = new TextView(this);
            t.setText(PICKS[i]);
            t.setTextSize(14);
            t.setSingleLine();
            t.setGravity(Gravity.CENTER);
            t.setTextColor(getColor(on ? R.color.surface : R.color.muted));
            t.setSelected(on);
            t.setContentDescription(PICKS[i] + (on ? ", selected" : ""));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(20));
            g.setColor(getColor(on ? R.color.ink : R.color.track));
            t.setBackground(g);
            t.setOnClickListener(v -> {
                pick = index;
                picks();
                chart();
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / 3), GridLayout.spec(i % 3, 1f));
            lp.width = 0;
            lp.height = dp(40);
            int gap = dp(9), column = i % 3;   // shared out so that all six are equally wide
            lp.setMargins(gap * column / 3, dp(8), gap * (2 - column) / 3, 0);
            grid.addView(t, lp);
        }
    }

    private void chart() {
        JSONObject days = Store.days(this);
        String kcal = Store.calorieKey(days);
        Chart chart = switch (pick) {
            case 1 -> chart(days, "opens", d -> d.optLong("opens"), Chart.Unit.COUNT, R.color.mark);
            case 2 -> chart(days, "asleep", d -> d.optLong("asleep"), Chart.Unit.TIME, R.color.create);
            case 3 -> chart(days, "steps", d -> d.optLong("steps"), Chart.Unit.COUNT, R.color.learn);
            case 4 -> chart(days, kcal, d -> d.optLong(kcal), Chart.Unit.COUNT, R.color.connect);
            case 5 -> chart(days, days.toString().contains("\"intensity\"") ? "intensity" : "exercise", Store::active,
                    Chart.Unit.TIME, R.color.learn);
            default -> chart(days, "total", d -> d.optLong("total"), Chart.Unit.TIME, R.color.mark);
        };
        FrameLayout box = findViewById(R.id.chart);
        box.removeAllViews();
        if (!chart.isEmpty()) {
            box.addView(chart);
            return;
        }
        TextView none = new TextView(this);
        none.setText("Nothing recorded yet");
        none.setTextSize(15);
        none.setTextColor(getColor(R.color.muted));
        box.addView(none);
    }

    private Chart chart(JSONObject days, String key, ToLongFunction<JSONObject> value, Chart.Unit unit, int color) {
        return new Chart(this, PICKS[pick], days, key, value, unit, color, DAYS);
    }

    private int dp(int v) {
        return Math.round(v * Art.density(this));
    }

    private void set(int id, String s) {
        ((TextView) findViewById(id)).setText(s);
    }
}
