package app.daylens;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class PhoneDayTest {
    static final long DAY = 1_000_000_000L;
    static final List<PhoneDay.Event> log = new ArrayList<>();
    static int failed;

    static void at(double minute, int type, String pkg) {
        log.add(new PhoneDay.Event(DAY + Math.round(minute * 60_000), type, pkg, pkg + ".Main"));
    }

    static void check(String what, long expected, long actual) {
        boolean ok = expected == actual;
        if (!ok) failed++;
        System.out.println((ok ? "ok    " : "FAIL  ") + what + ": " + actual + (ok ? "" : ", expected " + expected));
    }

    public static void main(String[] a) {
        // Phone already in use when the day starts.
        at(-30, PhoneDay.SCREEN_ON, "android");
        at(-30, PhoneDay.UNLOCKED, "android");
        at(-20, PhoneDay.RESUMED, "video");
        at(10, PhoneDay.SCREEN_OFF, "android");
        at(10, PhoneDay.LOCKED, "android");
        // A look at the screen, no unlock.
        at(20, PhoneDay.SCREEN_ON, "android");
        at(20.2, PhoneDay.SCREEN_OFF, "android");
        // Unlock, social, home, social again after 2 minutes: autopilot.
        at(30, PhoneDay.SCREEN_ON, "android");
        at(30.1, PhoneDay.UNLOCKED, "android");
        at(30.1, PhoneDay.RESUMED, "home");
        at(31, PhoneDay.RESUMED, "social");
        at(36, PhoneDay.PAUSED, "social");
        at(36, PhoneDay.RESUMED, "home");
        at(38, PhoneDay.RESUMED, "social");
        at(41, PhoneDay.SCREEN_OFF, "android");
        at(41, PhoneDay.LOCKED, "android");
        // Later: social, straight to chat and back. No autopilot.
        at(60, PhoneDay.SCREEN_ON, "android");
        at(60, PhoneDay.UNLOCKED, "android");
        at(60, PhoneDay.RESUMED, "social");
        at(61, PhoneDay.RESUMED, "chat");
        at(62, PhoneDay.RESUMED, "social");
        at(63, PhoneDay.SCREEN_OFF, "android");
        // Woken within the lock delay: an open, not a quick check.
        at(63.1, PhoneDay.SCREEN_ON, "android");
        at(64, PhoneDay.SCREEN_OFF, "android");
        at(64, PhoneDay.LOCKED, "android");

        PhoneDay d = PhoneDay.of(log, DAY, DAY + 24 * 3_600_000L, Set.of("home"));
        check("opens", 3, d.opens);
        check("quick checks", 1, d.quickChecks);
        check("autopilot opens", 1, d.autopilot);
        check("video minutes, only since midnight", 10, d.appMs.get("video") / 60_000);
        check("social minutes", 10, d.appMs.get("social") / 60_000);
        check("chat minutes", 1, d.appMs.get("chat") / 60_000);
        check("total minutes", 21, d.totalMs / 60_000);
        check("sessions", 4, d.sessions.size());
        check("first session starts at midnight", DAY, d.sessions.get(0)[0]);
        System.exit(failed == 0 ? 0 : 1);
    }
}
