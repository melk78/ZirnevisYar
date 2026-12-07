package ir.zirnevisyar;

import android.app.Activity;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.function.IntFunction;

public class MainActivity extends Activity {
    private LinearLayout page;
    private TextView status, preview, log;
    private Button textButton, audioButton;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Neu.BASE);
        scroll.setFitsSystemWindows(true);
        page = column();
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(12), dp(16), dp(12), dp(24));
        scroll.addView(page);
        setContentView(scroll);

        label(page, "زیرنویس‌یار", 28, true);
        status = label(page, "", 14, false);

        LinearLayout text = card("📝 ترجمه متن زیرنویس");
        label(text, "زیرنویس انگلیسی روی صفحه خوانده و ترجمه می‌شود.", 13, false);
        slider(text, Prefs.SCAN_MS, 200, 2000, 100, v -> "سرعت بررسی صفحه: هر " + v + " میلی‌ثانیه");
        slider(text, Prefs.TOP, 0, 80, 5, v -> "شروع محدوده زیرنویس: " + v + "٪ از بالا");
        slider(text, Prefs.BOTTOM, 20, 100, 5, v -> "پایان محدوده زیرنویس: " + v + "٪ از بالا");
        textButton = button(text, "", v -> toggle(CaptureService.MODE_TEXT));

        LinearLayout audio = card("🎧 ترجمه صدا");
        label(audio, "گفتار انگلیسی ویدیو شنیده و ترجمه می‌شود.", 13, false);
        Switch mic = new Switch(this);
        mic.setText("استفاده از میکروفون (صدا از بلندگو پخش شود)");
        mic.setTextColor(Neu.TEXT);
        mic.setPadding(dp(8), dp(10), dp(8), dp(10));
        mic.setChecked(Prefs.num(this, Prefs.MIC) == 1);
        mic.setOnCheckedChangeListener((b, on) -> {
            Prefs.put(this, Prefs.MIC, on ? 1 : 0);
            Notifier.show(this, Notifier.INFO, "منبع صدا با شروع بعدی اعمال می‌شود.");
        });
        audio.addView(mic);
        label(audio, "خاموش: صدای داخلی گوشی (اندروید ۱۳+، آزمایشی)", 12, false);
        audioButton = button(audio, "", v -> toggle(CaptureService.MODE_AUDIO));

        LinearLayout look = card("🎨 ظاهر و هماهنگی");
        preview = label(look, "نمونه زیرنویس فارسی", 18, false);
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(dp(12), dp(16), dp(12), dp(16));
        slider(look, Prefs.TEXT_SIZE, 12, 36, 1, v -> "اندازه فونت: " + v);
        label(look, "رنگ متن", 14, false);
        swatches(look, Prefs.TEXT_COLOR, 0xFFFFFFFF, 0xFFFFE45C, 0xFF6CF0A8, 0xFF6FD3FF, 0xFFFF8FB1, 0xFF111111);
        label(look, "رنگ پس‌زمینه", 14, false);
        swatches(look, Prefs.BG_COLOR, 0xFF1E2230, 0xFF000000, 0xFF263B80, 0xFF14493A, 0xFF5A1E3C, 0xFFE6EBF2);
        slider(look, Prefs.BG_ALPHA, 0, 100, 5, v -> "شفافیت پس‌زمینه: " + v + "٪");
        slider(look, Prefs.DELAY_MS, 0, 4000, 250, v -> "تأخیر نمایش برای هماهنگی با ویدیو: " + v + " میلی‌ثانیه");

        LinearLayout tile = card("⚡ Control Center");
        label(tile, "دکمه برنامه را به تنظیمات سریع اضافه کنید تا از هرجا روشن و خاموشش کنید.", 13, false);
        button(tile, "افزودن دکمه", v -> addTile());

        LinearLayout messages = card("🔔 پیام‌ها و خطاها");
        log = label(messages, "", 12, false);
        button(messages, "پاک کردن", v -> Notifier.clear());

        updatePreview();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Notifier.onChange = this::refresh;
        CaptureService.onState = this::refresh;
        refresh();
    }

    @Override
    protected void onPause() {
        Notifier.onChange = null;
        CaptureService.onState = null;
        super.onPause();
    }

    private void refresh() {
        boolean on = CaptureService.running;
        status.setText(on ? "● روشن" : "○ خاموش");
        status.setTextColor(on ? 0xFF1F9D66 : Neu.TEXT);
        textButton.setText(on ? "توقف" : "شروع ترجمه متن");
        audioButton.setText(on ? "توقف" : "شروع ترجمه صدا");
        log.setText(Notifier.log());
    }

    private void toggle(String mode) {
        if (CaptureService.running) CaptureService.stop(this);
        else startActivity(new Intent(this, StartActivity.class).putExtra("mode", mode));
    }

    private void addTile() {
        if (Build.VERSION.SDK_INT < 33) {
            Notifier.show(this, Notifier.INFO,
                    "پنل بالای صفحه را باز کنید، ویرایش (مداد) را بزنید و «زیرنویس‌یار» را بکشید.");
            return;
        }
        getSystemService(StatusBarManager.class).requestAddTileService(
                new ComponentName(this, QsTile.class), "زیرنویس‌یار",
                Icon.createWithResource(this, R.drawable.ic_sub), getMainExecutor(), result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                        Notifier.show(this, Notifier.OK, "دکمه اضافه شد.");
                    } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                        Notifier.show(this, Notifier.INFO, "دکمه از قبل اضافه شده است.");
                    } else {
                        Notifier.show(this, Notifier.WARN, "دکمه اضافه نشد. می‌توانید دستی اضافه کنید.");
                    }
                });
    }

    private int dp(int v) {
        return Neu.dp(this, v);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card(String title) {
        LinearLayout c = column();
        Neu.raised(c);
        c.setPadding(dp(20), dp(20), dp(20), dp(20));
        page.addView(c, new LinearLayout.LayoutParams(-1, -2));
        label(c, title, 18, true);
        return c;
    }

    private TextView label(LinearLayout parent, String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Neu.TEXT);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private Button button(LinearLayout parent, String s, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Neu.ACCENT);
        Neu.button(b);
        b.setOnClickListener(click);
        parent.addView(b, new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    private void slider(LinearLayout parent, String key, int min, int max, int step, IntFunction<String> text) {
        int now = Prefs.num(this, key);
        TextView title = label(parent, text.apply(now), 14, false);
        SeekBar bar = new SeekBar(this);
        bar.setMax((max - min) / step);
        bar.setProgress((now - min) / step);
        Neu.inset(bar);
        bar.setPadding(dp(24), dp(16), dp(24), dp(16));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                int v = min + p * step;
                Prefs.put(MainActivity.this, key, v);
                title.setText(text.apply(v));
                updatePreview();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        parent.addView(bar, new LinearLayout.LayoutParams(-1, -2));
    }

    private void swatches(LinearLayout parent, String key, int... colors) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(6), 0, dp(10));
        for (int color : colors) {
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(color);
            g.setStroke(dp(3), 0xFFB5BFD0);
            dot.setBackground(g);
            dot.setContentDescription(String.format("#%06X", color & 0xFFFFFF));
            dot.setOnClickListener(v -> {
                Prefs.put(this, key, color);
                updatePreview();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(34), dp(34));
            p.setMargins(dp(6), 0, dp(6), 0);
            row.addView(dot, p);
        }
        parent.addView(row);
    }

    private void updatePreview() {
        if (preview == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        int alpha = Prefs.num(this, Prefs.BG_ALPHA) * 255 / 100;
        g.setColor((Prefs.num(this, Prefs.BG_COLOR) & 0xFFFFFF) | (alpha << 24));
        preview.setBackground(g);
        preview.setTextColor(Prefs.num(this, Prefs.TEXT_COLOR));
        preview.setTextSize(Prefs.num(this, Prefs.TEXT_SIZE));
    }
}
