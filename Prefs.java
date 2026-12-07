package ir.zirnevisyar;

import android.content.Context;
import android.content.SharedPreferences;

/** تنظیمات برنامه */
final class Prefs {
    static final String TEXT_SIZE = "textSize", TEXT_COLOR = "textColor", BG_COLOR = "bgColor",
            BG_ALPHA = "bgAlpha", SCAN_MS = "scanMs", DELAY_MS = "delayMs", TOP = "top",
            BOTTOM = "bottom", MIC = "useMic", LAST_MODE = "lastMode", X = "x", Y = "y";

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static int num(Context c, String key) {
        int def;
        switch (key) {
            case TEXT_SIZE: def = 18; break;
            case TEXT_COLOR: def = 0xFFFFFFFF; break;
            case BG_COLOR: def = 0xFF1E2230; break;
            case BG_ALPHA: def = 85; break;
            case SCAN_MS: def = 600; break;
            case BOTTOM: def = 95; break;
            case TOP: def = 55; break;
            case Y: def = 200; break;
            default: def = 0;
        }
        return get(c).getInt(key, def);
    }

    static void put(Context c, String key, int value) {
        get(c).edit().putInt(key, value).apply();
    }
}
