package app.daylens;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.TextView;
import java.time.LocalDate;
import org.json.JSONObject;

/** The card that a tap on the lock screen widget shows, with no unlock. It names no apps and no mood. */
public class GlanceActivity extends Activity {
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
    }

    private void set(int id, String s) {
        ((TextView) findViewById(id)).setText(s);
    }
}
