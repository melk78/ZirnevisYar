package ir.zirnevisyar;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/** صفحه نامرئی که به ترتیب مجوزها را می‌گیرد و سرویس را روشن می‌کند. */
public class StartActivity extends Activity {
    private static final int PERMISSIONS = 1, PROJECTION = 2;
    private String mode;
    private boolean useMic;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = CaptureService.MODE_TEXT;
        Prefs.get(this).edit().putString(Prefs.LAST_MODE, mode).apply();
        useMic = Prefs.num(this, Prefs.MIC) == 1;
        if (saved != null) return;

        if (!Settings.canDrawOverlays(this)) {
            Notifier.show(this, Notifier.WARN, "مجوز «نمایش روی برنامه‌ها» را روشن کنید و دوباره شروع کنید.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            finish();
            return;
        }
        List<String> need = new ArrayList<>();
        if (isAudio() && !granted(Manifest.permission.RECORD_AUDIO)) need.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (need.isEmpty()) proceed();
        else requestPermissions(need.toArray(new String[0]), PERMISSIONS);
    }

    private boolean isAudio() {
        return CaptureService.MODE_AUDIO.equals(mode);
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (isAudio() && !granted(Manifest.permission.RECORD_AUDIO)) {
            Notifier.show(this, Notifier.ERROR, "بدون مجوز صدا، ترجمه صوتی کار نمی‌کند.");
            finish();
        } else {
            proceed();
        }
    }

    private void proceed() {
        if (isAudio() && !useMic && Build.VERSION.SDK_INT < 33) {
            Notifier.show(this, Notifier.INFO, "صدای داخلی به اندروید ۱۳ نیاز دارد؛ از میکروفون استفاده می‌شود.");
            useMic = true;
        }
        if (isAudio() && useMic) {
            launch(0, null);
            return;
        }
        MediaProjectionManager m = getSystemService(MediaProjectionManager.class);
        Intent ask = Build.VERSION.SDK_INT >= 34
                ? m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : m.createScreenCaptureIntent();
        startActivityForResult(ask, PROJECTION);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != PROJECTION) return;
        if (result == RESULT_OK && data != null) {
            launch(result, data);
        } else {
            Notifier.show(this, Notifier.ERROR, "اجازه دسترسی به صفحه داده نشد.");
            finish();
        }
    }

    private void launch(int code, Intent data) {
        try {
            startForegroundService(new Intent(this, CaptureService.class)
                    .putExtra("mode", mode).putExtra("code", code).putExtra("data", data));
        } catch (Exception e) {
            Notifier.show(this, Notifier.ERROR, "سرویس اجرا نشد: " + e.getMessage());
        }
        finish();
    }
}
