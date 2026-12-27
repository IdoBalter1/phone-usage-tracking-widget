package app.daylens;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/**
 * For Samsung's lock screen row. The circle and the rectangle are two widgets, so that neither has to ask
 * the lock screen for its size. They must be exported, so they take no commands of their own.
 */
public abstract class LockWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Widgets.draw(c);   // what is saved, at once. A refresh can take some seconds
        RefreshJob.schedule(c);
        PendingResult result = goAsync();
        Refresher.start(c, result == null ? null : result::finish);
    }
}
