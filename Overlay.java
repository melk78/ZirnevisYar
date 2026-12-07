package ir.zirnevisyar;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** پنجره شناور ترجمه: قابل جابجایی، با دکمه تنظیم تأخیر و بستن. */
final class Overlay {
    private final Context context;
    private final WindowManager wm;
    private final WindowManager.LayoutParams params;
    private final LinearLayout root;
    private final TextView text, delay;
    private boolean attached;

    Overlay(Context c, Runnable onClose) {
        context = c;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);

        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Neu.dp(c, 10);
        root.setPadding(p, p / 2, p, p);

        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.addView(control("✕", v -> onClose.run()));
        bar.addView(control("−", v -> changeDelay(-250)));
        delay = control("", null);
        bar.addView(delay);
        bar.addView(control("+", v -> changeDelay(250)));
        bar.addView(control("⠿", null));
        root.addView(bar);

        text = new TextView(c);
        text.setGravity(Gravity.CENTER);
        text.setTextDirection(View.TEXT_DIRECTION_RTL);
        text.setMaxLines(5);
        text.setText("در انتظار زیرنویس…");
        root.addView(text, new LinearLayout.LayoutParams(-1, -2));

        int width = (int) (c.getResources().getDisplayMetrics().widthPixels * .9f);
        params = new WindowManager.LayoutParams(width, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = Prefs.num(c, Prefs.X);
        params.y = Prefs.num(c, Prefs.Y);

        root.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = params.x;
                    startY = params.y;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE && attached) {
                    params.x = startX + (int) (e.getRawX() - downX);
                    params.y = startY + (int) (e.getRawY() - downY);
                    wm.updateViewLayout(root, params);
                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                    Prefs.put(context, Prefs.X, params.x);
                    Prefs.put(context, Prefs.Y, params.y);
                }
                return true;
            }
        });
        applyStyle();
    }

    private TextView control(String label, View.OnClickListener click) {
        TextView t = new TextView(context);
        t.setText(label);
        t.setTextSize(14);
        t.setPadding(Neu.dp(context, 12), Neu.dp(context, 4), Neu.dp(context, 12), Neu.dp(context, 4));
        if (click != null) t.setOnClickListener(click);
        return t;
    }

    private void changeDelay(int step) {
        int v = Math.max(0, Math.min(4000, Prefs.num(context, Prefs.DELAY_MS) + step));
        Prefs.put(context, Prefs.DELAY_MS, v);
        applyStyle();
    }

    void applyStyle() {
        int color = Prefs.num(context, Prefs.TEXT_COLOR);
        int alpha = Prefs.num(context, Prefs.BG_ALPHA) * 255 / 100;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Neu.dp(context, 18));
        bg.setColor((Prefs.num(context, Prefs.BG_COLOR) & 0x00FFFFFF) | (alpha << 24));
        root.setBackground(bg);
        text.setTextColor(color);
        text.setTextSize(Prefs.num(context, Prefs.TEXT_SIZE));
        LinearLayout bar = (LinearLayout) root.getChildAt(0);
        for (int i = 0; i < bar.getChildCount(); i++) ((TextView) bar.getChildAt(i)).setTextColor(color);
        delay.setText(Prefs.num(context, Prefs.DELAY_MS) + " ms");
    }

    boolean show() {
        try {
            wm.addView(root, params);
            attached = true;
        } catch (RuntimeException e) {
            Notifier.show(context, Notifier.ERROR, "پنجره شناور باز نشد. مجوز نمایش روی برنامه‌ها را بدهید.");
        }
        return attached;
    }

    void setText(String s) {
        text.setText(s);
    }

    /** محدوده پنجره روی صفحه، تا متن خودش دوباره خوانده نشود */
    Rect bounds() {
        int[] at = new int[2];
        root.getLocationOnScreen(at);
        return new Rect(at[0], at[1], at[0] + root.getWidth(), at[1] + root.getHeight());
    }

    void remove() {
        if (attached) wm.removeView(root);
        attached = false;
    }
}
