package app.daylens;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import org.json.JSONArray;
import org.json.JSONObject;

/** The drawn parts: the day band, the split bar and the night. */
final class Art {
    static final int[] GROUP_COLORS = {R.color.learn, R.color.create, R.color.connect, R.color.scroll, R.color.other};

    private Art() {}

    /** Midnight to midnight, with a mark wherever the phone was in use. */
    static Bitmap dayBand(Context c, int wDp, int hDp, JSONArray sessions, long dayStart, long dayEnd, long now) {
        float px = density(c);
        Bitmap b = bitmap(wDp * px, hDp * px);
        Canvas cv = new Canvas(b);
        float w = b.getWidth(), h = b.getHeight(), text = 10 * px, band = h - text - 5 * px;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        cv.save();
        cv.clipPath(round(new RectF(0, 0, w, band), 6 * px));
        p.setColor(c.getColor(R.color.track));
        cv.drawRect(0, 0, w, band, p);
        float nowX = x(now, dayStart, dayEnd, w);
        p.setColor(c.getColor(R.color.track_past));
        cv.drawRect(0, 0, nowX, band, p);
        p.setColor(c.getColor(R.color.mark));
        for (int i = 0; sessions != null && i < sessions.length(); i++) {
            JSONArray s = sessions.optJSONArray(i);
            float a = x(s.optLong(0), dayStart, dayEnd, w), z = x(s.optLong(1), dayStart, dayEnd, w);
            cv.drawRect(a, 0, Math.max(z, a + 1.2f * px), band, p);
        }
        cv.restore();

        p.setColor(c.getColor(R.color.muted));
        p.setTextSize(text);
        for (int hour = 0; hour <= 24; hour += 6) {
            p.setTextAlign(hour == 0 ? Paint.Align.LEFT : hour == 24 ? Paint.Align.RIGHT : Paint.Align.CENTER);
            cv.drawText(String.valueOf(hour), w * hour / 24f, h - px, p);
        }
        return b;
    }

    /** The day band for the lock screen, where Samsung keeps one color: only strength carries meaning. */
    static Bitmap lockBand(Context c, int wDp, int hDp, JSONArray sessions, long dayStart, long dayEnd, long now) {
        float px = density(c);
        Bitmap b = bitmap(wDp * px, hDp * px);
        Canvas cv = new Canvas(b);
        float w = b.getWidth(), h = b.getHeight();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        cv.clipPath(round(new RectF(0, 0, w, h), h / 3));
        p.setColor(0x33FFFFFF);
        cv.drawRect(0, 0, w, h, p);
        cv.drawRect(0, 0, x(now, dayStart, dayEnd, w), h, p);
        p.setColor(0xFFFFFFFF);
        for (int i = 0; sessions != null && i < sessions.length(); i++) {
            JSONArray s = sessions.optJSONArray(i);
            float a = x(s.optLong(0), dayStart, dayEnd, w), z = x(s.optLong(1), dayStart, dayEnd, w);
            cv.drawRect(a, 0, Math.max(z, a + 1.3f * px), h, p);
        }
        return b;
    }

    /** Shares of the day's screen time, in the order of Store.GROUPS. */
    static Bitmap split(Context c, int wDp, int hDp, long[] ms) {
        float px = density(c);
        Bitmap b = bitmap(wDp * px, hDp * px);
        Canvas cv = new Canvas(b);
        float w = b.getWidth(), h = b.getHeight();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        cv.clipPath(round(new RectF(0, 0, w, h), h / 2));
        p.setColor(c.getColor(R.color.track));
        cv.drawRect(0, 0, w, h, p);
        long sum = 0;
        for (long v : ms) sum += v;
        float at = 0;
        for (int i = 0; i < ms.length && sum > 0; i++) {
            float len = w * ms[i] / sum;
            p.setColor(c.getColor(GROUP_COLORS[i]));
            if (len > 0) cv.drawRect(at, 0, at + Math.max(len - 1.5f * px, 0.5f * px), h, p);
            at += len;
        }
        return b;
    }

    /** From the last use of the phone to waking up. Taller means deeper sleep. */
    static Bitmap night(Context c, int wDp, int hDp, JSONObject day) {
        float px = density(c);
        Bitmap b = bitmap(wDp * px, hDp * px);
        Canvas cv = new Canvas(b);
        float w = b.getWidth(), text = 10 * px, base = b.getHeight() - text - 5 * px;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        long start = day.optLong("sleepStart"), end = day.optLong("sleepEnd"), last = day.optLong("lastUse");
        if (end <= start) {
            p.setColor(c.getColor(R.color.track));
            cv.drawPath(round(new RectF(0, base - 4 * px, w, base), 2 * px), p);
            return b;
        }
        // An evening without the phone is not drawn at full length.
        long from = last > 0 ? Math.max(last, start - 3 * 3_600_000L) : start;
        float left = 4 * px;
        if (from < start) {
            float z = left + (w - left) * (start - from) / (end - from);
            p.setColor(c.getColor(R.color.muted));
            p.setStrokeWidth(1.5f * px);
            cv.drawLine(left, base - 4 * px, z - 2 * px, base - 4 * px, p);
            if (last == from) {
                p.setColor(c.getColor(R.color.mark));
                cv.drawCircle(left, base - 4 * px, 4 * px, p);
            }
        } else {
            left = 0;
        }
        JSONArray stages = day.optJSONArray("stages");
        if (stages == null || stages.length() == 0) {
            float a = left + (w - left) * (start - from) / (end - from);
            p.setColor(c.getColor(R.color.sleep_light));
            cv.drawRect(a, base * 0.4f, w, base, p);
        } else {
            for (int i = 0; i < stages.length(); i++) {
                JSONArray s = stages.optJSONArray(i);
                int type = s.optInt(2);
                float a = left + (w - left) * (s.optLong(0) - from) / (end - from);
                float z = left + (w - left) * (s.optLong(1) - from) / (end - from);
                float tall = type == 5 ? 1f : type == 6 ? 0.72f : Health.asleep(type) ? 0.5f : 0.2f;
                p.setColor(c.getColor(stageColor(type)));
                cv.drawRect(a, base * (1 - tall), z, base, p);
            }
        }
        p.setColor(c.getColor(R.color.muted));
        p.setTextSize(text);
        cv.drawText(Fmt.clock(from), 0, b.getHeight() - px, p);
        p.setTextAlign(Paint.Align.RIGHT);
        cv.drawText(Fmt.clock(end), w, b.getHeight() - px, p);
        if (last > 0) {
            p.setTextAlign(Paint.Align.CENTER);
            cv.drawText(Fmt.duration(Math.max(0, start - last)) + " wind-down", w / 2, b.getHeight() - px, p);
        }
        return b;
    }

    static int stageColor(int type) {
        return type == 5 ? R.color.sleep_deep : type == 6 ? R.color.sleep_rem
                : Health.asleep(type) ? R.color.sleep_light : R.color.sleep_awake;
    }

    static float density(Context c) {
        return c.getResources().getDisplayMetrics().density;
    }

    private static float x(long t, long from, long to, float w) {
        return w * Math.min(1f, Math.max(0f, (t - from) / (float) (to - from)));
    }

    private static Bitmap bitmap(float w, float h) {
        return Bitmap.createBitmap(Math.max(1, Math.round(w)), Math.max(1, Math.round(h)), Bitmap.Config.ARGB_8888);
    }

    private static Path round(RectF r, float radius) {
        Path path = new Path();
        path.addRoundRect(r, radius, radius, Path.Direction.CW);
        return path;
    }
}
