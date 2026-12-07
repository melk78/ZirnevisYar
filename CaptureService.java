package ir.zirnevisyar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.service.quicksettings.TileService;

/** سرویس اصلی که هنگام استفاده از برنامه‌های دیگر فعال می‌ماند. */
public class CaptureService extends Service {
    static final String MODE_TEXT = "text", MODE_AUDIO = "audio";
    static final String ACTION_STOP = "ir.zirnevisyar.STOP";
    static volatile boolean running;
    static Runnable onState;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Overlay overlay;
    private TextEngine textEngine;
    private SpeechEngine speechEngine;
    private MediaProjection projection;
    private Translator translator;
    private int sequence, shown;
    // نگه داشتن ارجاع لازم است تا شنونده حذف نشود
    private SharedPreferences.OnSharedPreferenceChangeListener styleListener;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        String mode = intent.getStringExtra("mode");
        Intent data = intent.getParcelableExtra("data");
        int code = intent.getIntExtra("code", 0);
        boolean audio = MODE_AUDIO.equals(mode);
        try {
            int type = 0;
            if (data != null) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            if (audio && android.os.Build.VERSION.SDK_INT >= 30) {
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            }
            startForeground(1, notification(), type);
            running = true;

            translator = new Translator();
            overlay = new Overlay(this, this::stopSelf);
            if (!overlay.show()) {
                stopSelf();
                return START_NOT_STICKY;
            }
            styleListener = (p, key) -> overlay.applyStyle();
            Prefs.get(this).registerOnSharedPreferenceChangeListener(styleListener);

            if (data != null) {
                projection = getSystemService(MediaProjectionManager.class).getMediaProjection(code, data);
                projection.registerCallback(new MediaProjection.Callback() {
                    @Override public void onStop() {
                        if (running) Notifier.show(CaptureService.this, Notifier.WARN, "دسترسی ضبط صفحه قطع شد.");
                        stopSelf();
                    }
                }, handler);
            }
            if (audio) {
                speechEngine = new SpeechEngine(this, this::onEnglish);
                if (!speechEngine.start(projection)) {
                    stopSelf();
                    return START_NOT_STICKY;
                }
            } else {
                textEngine = new TextEngine(this, overlay::bounds, this::onEnglish);
                textEngine.start(projection);
            }
            Notifier.show(this, Notifier.OK, audio ? "ترجمه صدا روشن شد" : "ترجمه متن روشن شد");
        } catch (Exception e) {
            Notifier.show(this, Notifier.ERROR, "شروع ترجمه ناموفق بود: " + e.getMessage());
            stopSelf();
        }
        refresh();
        return START_NOT_STICKY;
    }

    private void onEnglish(String english) {
        int id = ++sequence;
        translator.translate(english, new Translator.Callback() {
            @Override public void done(String persian) {
                handler.postDelayed(() -> {
                    if (id > shown && overlay != null) {
                        shown = id;
                        overlay.setText(persian);
                    }
                }, Prefs.num(CaptureService.this, Prefs.DELAY_MS));
            }

            @Override public void failed(String reason) {
                if (running) Notifier.show(CaptureService.this, Notifier.ERROR, reason);
            }
        });
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("run", "وضعیت ترجمه", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, CaptureService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "run")
                .setSmallIcon(R.drawable.ic_sub)
                .setContentTitle("زیرنویس‌یار روشن است")
                .setContentText("برای خاموش کردن دکمه توقف را بزنید")
                .addAction(new Notification.Action.Builder(null, "توقف", stop).build())
                .setOngoing(true)
                .build();
    }

    private void refresh() {
        TileService.requestListeningState(this, new ComponentName(this, QsTile.class));
        if (onState != null) onState.run();
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, CaptureService.class));
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (textEngine != null) textEngine.resize();
    }

    @Override
    public void onDestroy() {
        boolean was = running;
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (styleListener != null) Prefs.get(this).unregisterOnSharedPreferenceChangeListener(styleListener);
        if (textEngine != null) textEngine.stop();
        if (speechEngine != null) speechEngine.stop();
        if (projection != null) projection.stop();
        if (translator != null) translator.close();
        if (overlay != null) overlay.remove();
        overlay = null;
        if (was) Notifier.show(this, Notifier.INFO, "ترجمه خاموش شد");
        refresh();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
