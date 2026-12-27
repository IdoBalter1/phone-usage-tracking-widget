package app.daylens;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import java.time.LocalDate;

/** The one home screen widget: phone and health together. Its name stays, or placed widgets would vanish. */
public class PhoneWidget extends AppWidgetProvider {
    static final String REFRESH = "app.daylens.REFRESH", MOOD = "app.daylens.MOOD";

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (REFRESH.equals(i.getAction())) refresh(c);
        int mood = i.getIntExtra("mood", 0);
        if (MOOD.equals(i.getAction()) && mood >= 1 && mood <= 5) {
            Store.update(c, LocalDate.now(), d -> {
                // A second tap on the same number takes it back.
                if (d.optInt("mood") == mood) d.remove("mood"); else d.put("mood", mood);
            });
            Widgets.draw(c);
        }
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Widgets.draw(c);   // what is saved, at once
        RefreshJob.schedule(c);
        refresh(c);
    }

    private void refresh(Context c) {
        PendingResult result = goAsync();
        Refresher.start(c, result == null ? null : result::finish);
    }
}
