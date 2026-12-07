package ir.zirnevisyar;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** دکمه روشن/خاموش در Control Center (تنظیمات سریع). */
public class QsTile extends TileService {
    @Override
    public void onStartListening() {
        update(CaptureService.running);
    }

    private void update(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("زیرنویس‌یار");
        t.updateTile();
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Override
    public void onClick() {
        if (CaptureService.running) {
            CaptureService.stop(this);
            update(false);
            return;
        }
        Intent i = new Intent(this, StartActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("mode", Prefs.get(this).getString(Prefs.LAST_MODE, CaptureService.MODE_TEXT));
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
