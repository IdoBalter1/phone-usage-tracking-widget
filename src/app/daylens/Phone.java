package app.daylens;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads the system's log of screen and app activity. Needs "Usage access". */
final class Phone {
    private static final long WARM_UP = 12 * 3_600_000L;

    private Phone() {}

    static boolean allowed(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /** Null if the system holds no events for that time. */
    static PhoneDay read(Context c, long from, long to) {
        UsageEvents log = c.getSystemService(UsageStatsManager.class).queryEvents(from - WARM_UP, to);
        if (log == null) return null;
        List<PhoneDay.Event> events = new ArrayList<>();
        boolean any = false;
        UsageEvents.Event e = new UsageEvents.Event();
        while (log.getNextEvent(e)) {
            events.add(new PhoneDay.Event(e.getTimeStamp(), e.getEventType(), e.getPackageName(), e.getClassName()));
            any |= e.getTimeStamp() >= from;
        }
        return any ? PhoneDay.of(events, from, to, ignored(c)) : null;
    }

    static String label(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException gone) {
            return pkg.substring(pkg.lastIndexOf('.') + 1);
        }
    }

    private static Set<String> ignored(Context c) {
        Set<String> out = new HashSet<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(home, 0)) {
            out.add(r.activityInfo.packageName);
        }
        out.remove("com.android.settings");   // it registers a stand-in home screen
        out.add("android");
        out.add("com.android.systemui");
        return out;
    }
}
