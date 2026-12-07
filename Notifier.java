package ir.zirnevisyar;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedList;
import java.util.Locale;

/** همه پیام‌های موفقیت، خطا، هشدار و اطلاع از اینجا رد می‌شوند. */
final class Notifier {
    static final String OK = "✅", ERROR = "❌", WARN = "⚠️", INFO = "ℹ️";

    private static final LinkedList<String> LOG = new LinkedList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    static Runnable onChange;
    private static String last = "";
    private static long lastAt;

    static void show(Context c, String type, String message) {
        Context app = c.getApplicationContext();
        MAIN.post(() -> {
            long now = System.currentTimeMillis();
            // از تکرار پشت سر هم یک پیام جلوگیری می‌کند
            if (message.equals(last) && now - lastAt < 8000) return;
            last = message;
            lastAt = now;
            String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
            LOG.addFirst(type + " " + time + "  " + message);
            while (LOG.size() > 50) LOG.removeLast();
            Toast.makeText(app, type + " " + message, Toast.LENGTH_SHORT).show();
            if (onChange != null) onChange.run();
        });
    }

    static String log() {
        return LOG.isEmpty() ? "هنوز پیامی ثبت نشده است." : String.join("\n\n", LOG);
    }

    static void clear() {
        LOG.clear();
        last = "";
        if (onChange != null) onChange.run();
    }
}
