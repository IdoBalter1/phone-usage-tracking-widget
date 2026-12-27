package app.daylens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the system's raw event log into one day's phone habits.
 * Has no Android imports, so it can be tested off the phone.
 */
final class PhoneDay {
    // Same values as android.app.usage.UsageEvents.Event.
    static final int RESUMED = 1, PAUSED = 2, SCREEN_ON = 15, SCREEN_OFF = 16,
            LOCKED = 17, UNLOCKED = 18, SHUTDOWN = 26;

    /** Going back to an app this soon after leaving it counts as an autopilot open. */
    static final long AUTOPILOT_MS = 5 * 60_000L;

    static final class Event {
        final long time;
        final int type;
        final String pkg;
        final String cls;

        Event(long time, int type, String pkg, String cls) {
            this.time = time;
            this.type = type;
            this.pkg = pkg;
            this.cls = cls;
        }
    }

    final Map<String, Long> appMs = new HashMap<>();
    final Map<String, Integer> appOpens = new HashMap<>();
    /** Start and end of each stretch in which the phone was on and unlocked. */
    final List<long[]> sessions = new ArrayList<>();
    long totalMs;
    int opens, quickChecks, autopilot;

    private final long from, to;
    private final Set<String> ignored;

    private boolean screenOn, locked = true, sessionOpen;
    private long sessionStart, appStart;
    private String app, appClass;
    private final Map<String, Long> leftAt = new HashMap<>();
    private final Map<String, Boolean> wentHome = new HashMap<>();

    private PhoneDay(long from, long to, Set<String> ignored) {
        this.from = from;
        this.to = to;
        this.ignored = ignored;
    }

    /**
     * @param events  in time order, starting some hours before {@code from} so that the
     *                screen and lock state at the start of the day is known
     * @param ignored launchers and system screens, which are not counted as app use
     */
    static PhoneDay of(List<Event> events, long from, long to, Set<String> ignored) {
        PhoneDay day = new PhoneDay(from, to, ignored);
        for (Event e : events) {
            if (e.time >= to) break;
            day.accept(e);
        }
        day.closeApp(to);
        day.closeSession(to);
        return day;
    }

    private void accept(Event e) {
        switch (e.type) {
            case SCREEN_ON:
                screenOn = true;
                // With a lock delay the phone can wake up still unlocked.
                if (!locked) openSession(e.time);
                break;
            case UNLOCKED:
                locked = false;
                screenOn = true;
                openSession(e.time);
                break;
            case LOCKED:
                locked = true;
                break;
            case SCREEN_OFF:
            case SHUTDOWN:
                // On, then off, and never unlocked: only a look at the screen.
                if (screenOn && !sessionOpen && e.type == SCREEN_OFF && e.time >= from) quickChecks++;
                closeApp(e.time);
                closeSession(e.time);
                markHome();
                screenOn = false;
                if (e.type == SHUTDOWN) locked = true;
                break;
            case RESUMED:
                resume(e);
                break;
            case PAUSED:
                if (e.pkg.equals(app) && (e.cls == null || e.cls.equals(appClass))) closeApp(e.time);
                break;
            default:
                break;
        }
    }

    private void resume(Event e) {
        if (ignored.contains(e.pkg)) {
            closeApp(e.time);
            markHome();
            return;
        }
        if (e.pkg.equals(app)) {
            appClass = e.cls;   // another screen of the same app
            return;
        }
        closeApp(e.time);
        app = e.pkg;
        appClass = e.cls;
        appStart = e.time;

        Long left = leftAt.get(app);
        boolean viaHome = Boolean.TRUE.equals(wentHome.get(app));
        // A move between two screens of one app is no new open.
        boolean isOpen = left == null || viaHome || e.time - left > 2_000;
        if (isOpen && e.time >= from) {
            appOpens.merge(app, 1, Integer::sum);
            // Only after home or screen off, so a share sheet or a login page does not count.
            if (left != null && viaHome && e.time - left <= AUTOPILOT_MS) autopilot++;
        }
        wentHome.put(app, false);
    }

    private void markHome() {
        wentHome.replaceAll((pkg, was) -> true);
    }

    private void closeApp(long time) {
        if (app == null) return;
        long ms = time - Math.max(appStart, from);
        if (ms > 0) {
            appMs.merge(app, ms, Long::sum);
            totalMs += ms;
        }
        leftAt.put(app, time);
        app = null;
        appClass = null;
    }

    private void openSession(long time) {
        if (sessionOpen) return;
        sessionOpen = true;
        sessionStart = time;
        if (time >= from) opens++;
    }

    private void closeSession(long time) {
        if (!sessionOpen) return;
        sessionOpen = false;
        if (time > from) sessions.add(new long[] {Math.max(sessionStart, from), time});
    }
}
