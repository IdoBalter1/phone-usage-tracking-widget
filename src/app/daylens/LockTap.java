package app.daylens;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * A tap on the lock screen widget. Samsung asks for an unlock before a widget may open a screen, so the tap
 * only sends this message, and the app opens the card itself. If Android blocks that too, the widget turns
 * to its next page, for which nothing has to open.
 */
public class LockTap extends BroadcastReceiver {
    static final int PAGES = 4;
    static final String CARD = "card", PAGE = "page", UNLOCKED = "unlocked";
    private static final long WAIT = 1_000, PAGE_STAYS = 60_000;

    @Override public void onReceive(Context c, Intent i) {
        long tapped = SystemClock.elapsedRealtime();
        boolean locked = c.getSystemService(KeyguardManager.class).isKeyguardLocked();
        try {
            c.startActivity(new Intent(c, GlanceActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            android.util.Log.w("Daylens", "The card may not open", e);
        }
        PendingResult result = goAsync();
        Runnable finish = result == null ? null : result::finish;
        // Android blocks a screen without a word, so look whether the card came up.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            boolean shown = GlanceActivity.shownAt >= tapped;
            Store.prefs(c).edit().putLong("tapAt", System.currentTimeMillis())
                    .putString("tapResult", !locked ? UNLOCKED : shown ? CARD : PAGE).apply();
            if (shown) {
                if (finish != null) finish.run();
                return;
            }
            Store.prefs(c).edit().putInt("lockPage", (page(c) + 1) % PAGES)
                    .putLong("lockPageAt", System.currentTimeMillis()).apply();
            Widgets.draw(c);
            Refresher.start(c, finish);
        }, WAIT);
    }

    /** The page the widget is on. After a minute without a tap it is the first one again. */
    static int page(Context c) {
        long age = System.currentTimeMillis() - Store.prefs(c).getLong("lockPageAt", 0);
        return age >= 0 && age < PAGE_STAYS ? Store.prefs(c).getInt("lockPage", 0) : 0;
    }
}
