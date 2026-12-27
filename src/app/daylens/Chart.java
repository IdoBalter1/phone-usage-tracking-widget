package app.daylens;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.ToLongFunction;
import org.json.JSONObject;

/** One value over time, with a scale, the mean as a dashed line, and the exact number of a tapped bar. */
@SuppressLint("ViewConstructor")
final class Chart extends View {
    enum Unit { TIME, COUNT, BPM, MOOD }

    private static final long MINUTE = 60_000;
    private static final long[] TIME_STEPS = {5, 10, 15, 30, 60, 120, 180, 240, 360, 480};

    private final String title;
    private final Unit unit;
    private final int color;
    /** One per bar: the mean of its days, or -1 with no data. */
    private final double[] values;
    private final int daysPerBar;
    private double mean = -1;
    private double low, high, step;

    private int selected = -1;
    private float downX, downY;
    private boolean dragging;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** @param range 7 or 30 days as they are, or 91 as weeks */
    Chart(Context c, String title, JSONObject days, String key, ToLongFunction<JSONObject> value,
            Unit unit, int color, int range) {
        super(c);
        this.title = title;
        this.unit = unit;
        this.color = c.getColor(color);
        daysPerBar = range > 31 ? 7 : 1;
        values = new double[range / daysPerBar];
        LocalDate today = LocalDate.now();
        double all = 0;
        int n = 0;
        for (int bar = 0; bar < values.length; bar++) {
            double sum = 0;
            int m = 0;
            for (int i = 0; i < daysPerBar; i++) {
                int ago = (values.length - 1 - bar) * daysPerBar + daysPerBar - 1 - i;
                JSONObject d = days.optJSONObject(today.minusDays(ago).toString());
                if (d == null || !d.has(key)) continue;
                // Today is not over: it has its own bar, but would pull a mean down.
                if (ago == 0 && (n > 0 && daysPerBar == 1 || m > 0)) {
                    if (daysPerBar == 1) { sum = value.applyAsLong(d); m = 1; }
                    continue;
                }
                long v = value.applyAsLong(d);
                sum += v;
                m++;
                all += v;
                n++;
            }
            values[bar] = m == 0 ? -1 : sum / m;
        }
        if (n > 0) mean = all / n;
        scale();
        describe();
        setClickable(true);
    }

    boolean isEmpty() {
        return mean < 0;
    }

    private void scale() {
        double max = 0, min = Double.MAX_VALUE;
        for (double v : values) {
            if (v < 0) continue;
            max = Math.max(max, v);
            min = Math.min(min, v);
        }
        switch (unit) {
            case MOOD:
                low = 0;
                high = 5;
                step = 1;
                return;
            case BPM:
                // A line, so the scale need not start at 0. It would hide every change.
                step = nice(Math.max(8, max - min) / 3);
                low = Math.max(0, Math.floor((min - 1) / step) * step);
                high = Math.ceil((max + 1) / step) * step;
                return;
            case TIME:
                step = TIME_STEPS[TIME_STEPS.length - 1] * MINUTE;
                for (long s : TIME_STEPS) {
                    if (max <= 4 * s * MINUTE) {
                        step = s * MINUTE;
                        break;
                    }
                }
                break;
            default:
                step = Math.max(1, nice(max / 4));
        }
        high = Math.max(step, Math.ceil(max / step) * step);
    }

    private static double nice(double raw) {
        if (raw <= 0) return 1;
        double ten = Math.pow(10, Math.floor(Math.log10(raw))), f = raw / ten;
        return (f <= 1 ? 1 : f <= 2 ? 2 : f <= 5 ? 5 : 10) * ten;
    }

    private String format(double v) {
        if (unit == Unit.TIME) return Fmt.duration(Math.round(v));
        if (unit == Unit.BPM) return Math.round(v) + " bpm";
        if (unit == Unit.MOOD && v != Math.rint(v)) return String.format(Locale.getDefault(), "%.1f", v);
        return Widgets.number(Math.round(v));
    }

    private String tick(double v) {
        if (unit == Unit.TIME) {
            long min = Math.round(v / MINUTE);
            return min == 0 ? "0" : min % 60 == 0 ? min / 60 + "h" : min < 60 ? min + "m" : min / 60 + "h " + min % 60 + "m";
        }
        if (high >= 10_000 && v > 0) {
            double k = v / 1000;
            return (k == Math.rint(k) ? String.valueOf((long) k) : String.valueOf(k)) + "K";
        }
        return Widgets.number(Math.round(v));
    }

    private String when(int bar) {
        LocalDate last = LocalDate.now().minusDays((long) (values.length - 1 - bar) * daysPerBar);
        if (daysPerBar == 1) return bar == values.length - 1 ? "Today" : date(last, "EEEdMMM");
        return date(last.minusDays(daysPerBar - 1), "dMMM") + " to " + date(last, "dMMM");
    }

    private static String date(LocalDate d, String skeleton) {
        Locale l = Locale.getDefault();
        return d.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(l, skeleton), l));
    }

    private void describe() {
        StringBuilder s = new StringBuilder(title).append(", mean ").append(format(Math.max(mean, 0))).append(". ");
        for (int i = 0; i < values.length; i++) {
            if (values[i] >= 0) s.append(when(i)).append(": ").append(format(values[i])).append(". ");
        }
        setContentDescription(s);
    }

    // ---- Drawing

    private float dp(float v) {
        return v * Art.density(getContext());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }

    private float titleHeight() { return sp(15) + dp(8); }
    private float plotTop() { return titleHeight() + sp(13) + dp(18); }
    private float plotBottom() { return getHeight() - sp(11) - dp(10); }
    private float plotLeft() {
        p.setTextSize(sp(11));
        p.setTypeface(Typeface.DEFAULT);
        float w = 0;
        for (double t = low; t <= high + step / 2; t += step) w = Math.max(w, p.measureText(tick(t)));
        return w + dp(8);
    }

    private float y(double v) {
        return (float) (plotBottom() - (plotBottom() - plotTop()) * (v - low) / (high - low));
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(plotTop() + dp(116) + sp(11) + dp(10)));
    }

    @Override protected void onDraw(Canvas cv) {
        Context c = getContext();
        int ink = c.getColor(R.color.ink), muted = c.getColor(R.color.muted);
        float left = plotLeft(), right = getWidth(), bottom = plotBottom();
        float slot = (right - left) / values.length, bar = Math.min(dp(24), slot * 0.68f);

        // Title, and the key to the dashed line.
        text(ink, 15, true, Paint.Align.LEFT);
        cv.drawText(title, 0, sp(15), p);
        text(muted, 13, false, Paint.Align.RIGHT);
        String m = "mean " + format(mean);
        cv.drawText(m, right, sp(15), p);
        float key = right - p.measureText(m) - dp(6);
        dashed(cv, muted, key - dp(20), key, sp(15) - sp(4));

        // Scale.
        for (double t = low; t <= high + step / 2; t += step) {
            p.setColor(c.getColor(t == low ? R.color.track_past : R.color.track));
            p.setStrokeWidth(Math.max(1, dp(1)));
            cv.drawLine(left, y(t), right, y(t), p);
            text(muted, 11, false, Paint.Align.RIGHT);
            cv.drawText(tick(t), left - dp(8), y(t) + sp(4), p);
        }

        if (unit == Unit.BPM) line(cv, left, slot); else bars(cv, left, slot, bar, bottom);
        dashed(cv, muted, left, right, y(mean));

        text(muted, 11, false, Paint.Align.CENTER);
        int every = daysPerBar == 7 ? 4 : values.length > 7 ? 7 : 1;
        for (int i = values.length - 1; i >= 0; i -= every) {
            LocalDate d = LocalDate.now().minusDays((long) (values.length - 1 - i) * daysPerBar);
            String s = values.length == 7 ? i == 6 ? "Today" : date(d, "EEE") : date(d, "dMMM");
            float half = p.measureText(s) / 2, x = left + slot * (i + 0.5f);
            cv.drawText(s, Math.max(left + half, Math.min(right - half, x)), getHeight() - dp(3), p);
        }
        if (selected >= 0) bubble(cv, left, slot);
    }

    private void bars(Canvas cv, float left, float slot, float bar, float bottom) {
        for (int i = 0; i < values.length; i++) {
            float mid = left + slot * (i + 0.5f);
            if (values[i] < 0) {
                p.setColor(getContext().getColor(R.color.track_past));
                cv.drawCircle(mid, bottom - dp(3), dp(1.5f), p);
                continue;
            }
            p.setColor(color);
            p.setAlpha(selected < 0 || selected == i ? 255 : 95);
            float top = Math.min(y(values[i]), bottom - dp(2)), r = Math.min(dp(4), bar / 2);
            Path shape = new Path();
            shape.addRoundRect(new RectF(mid - bar / 2, top, mid + bar / 2, bottom),
                    new float[] {r, r, r, r, 0, 0, 0, 0}, Path.Direction.CW);
            cv.drawPath(shape, p);
        }
    }

    private void line(Canvas cv, float left, float slot) {
        p.setColor(color);
        p.setStrokeWidth(dp(2));
        for (int i = 1; i < values.length; i++) {
            if (values[i] < 0 || values[i - 1] < 0) continue;
            cv.drawLine(left + slot * (i - 0.5f), y(values[i - 1]), left + slot * (i + 0.5f), y(values[i]), p);
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i] < 0) continue;
            p.setColor(color);
            cv.drawCircle(left + slot * (i + 0.5f), y(values[i]),
                    dp(selected == i ? 6 : values.length > 13 ? 2.5f : 4), p);
        }
    }

    private void bubble(Canvas cv, float left, float slot) {
        String value = values[selected] < 0 ? "No data" : format(values[selected]) + (daysPerBar == 7 ? " a day" : "");
        String day = when(selected);
        text(0, 13, true, Paint.Align.LEFT);
        float gap = dp(6), a = p.measureText(value);
        text(0, 13, false, Paint.Align.LEFT);
        float w = a + gap + p.measureText(day) + dp(20), h = sp(13) + dp(11), top = titleHeight();
        float mid = left + slot * (selected + 0.5f);
        float x = Math.max(0, Math.min(getWidth() - w, mid - w / 2));
        p.setColor(getContext().getColor(R.color.ink));
        cv.drawRoundRect(x, top, x + w, top + h, dp(8), dp(8), p);
        p.setStrokeWidth(dp(1));
        float to = values[selected] < 0 ? plotBottom() - dp(6) : y(values[selected]);
        if (to > top + h) cv.drawLine(mid, top + h, mid, to, p);
        int on = getContext().getColor(R.color.surface);
        text(on, 13, true, Paint.Align.LEFT);
        cv.drawText(value, x + dp(10), top + sp(13) + dp(3.5f), p);
        text(on, 13, false, Paint.Align.LEFT);
        cv.drawText(day, x + dp(10) + a + gap, top + sp(13) + dp(3.5f), p);
    }

    private void dashed(Canvas cv, int ink, float from, float to, float y) {
        p.setColor(ink);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.5f));
        p.setPathEffect(new DashPathEffect(new float[] {dp(6), dp(4)}, 0));
        cv.drawLine(from, y, to, y, p);
        p.setPathEffect(null);
        p.setStyle(Paint.Style.FILL);
    }

    private void text(int ink, float size, boolean bold, Paint.Align align) {
        p.setColor(ink);
        p.setTextSize(sp(size));
        p.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
        p.setTextAlign(align);
    }

    // ---- Touch: tap a bar, or slide along the chart. Up and down still scrolls the page.

    @Override public boolean onTouchEvent(MotionEvent e) {
        float slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getX() - downX) > slop
                        && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY)) {
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) select(barAt(e.getX()));
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) {
                    int bar = barAt(e.getX());
                    select(bar == selected ? -1 : bar);
                    performClick();
                }
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private int barAt(float x) {
        float left = plotLeft();
        int i = (int) ((x - left) / ((getWidth() - left) / values.length));
        return Math.max(0, Math.min(values.length - 1, i));
    }

    void select(int bar) {
        selected = bar;
        invalidate();
    }
}
