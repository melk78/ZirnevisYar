package ir.zirnevisyar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;

/** پس‌زمینه نئومورفیسم: برجسته (raised) یا فرورفته (inset). */
final class Neu extends Drawable {
    static final int BASE = 0xFFE6EBF2, TEXT = 0xFF3A4158, ACCENT = 0xFF5B6CFF;
    private static final int LIGHT = 0xFFFFFFFF, DARK = 0xFFB5BFD0;

    private final boolean inset;
    private final float radius, depth;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Neu(Context c, boolean inset) {
        float d = c.getResources().getDisplayMetrics().density;
        this.inset = inset;
        radius = 18 * d;
        depth = 5 * d;
    }

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static void raised(View v) {
        v.setBackground(new Neu(v.getContext(), false));
    }

    static void inset(View v) {
        v.setBackground(new Neu(v.getContext(), true));
    }

    /** دکمه‌ای که هنگام لمس فرو می‌رود */
    static void button(View v) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, new Neu(v.getContext(), true));
        s.addState(new int[]{}, new Neu(v.getContext(), false));
        v.setBackground(s);
        v.setStateListAnimator(null);
        int h = dp(v.getContext(), 20), t = dp(v.getContext(), 16);
        v.setPadding(h, t, h, t);
    }

    @Override
    public void draw(Canvas canvas) {
        RectF r = new RectF(getBounds());
        r.inset(depth * 1.6f, depth * 1.6f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(BASE);
        if (!inset) {
            paint.setShadowLayer(depth * 1.5f, -depth * .7f, -depth * .7f, LIGHT);
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.setShadowLayer(depth * 1.5f, depth * .8f, depth * .8f, DARK);
            canvas.drawRoundRect(r, radius, radius, paint);
            paint.clearShadowLayer();
            canvas.drawRoundRect(r, radius, radius, paint);
            return;
        }
        canvas.drawRoundRect(r, radius, radius, paint);
        Path clip = new Path();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(depth * 2);
        RectF o = new RectF(r);
        o.inset(-depth, -depth);
        o.offset(depth * .6f, depth * .6f);
        paint.setShadowLayer(depth, 0, 0, DARK);
        canvas.drawRoundRect(o, radius, radius, paint);
        o.offset(-depth * 1.2f, -depth * 1.2f);
        paint.setShadowLayer(depth, 0, 0, LIGHT);
        canvas.drawRoundRect(o, radius, radius, paint);
        paint.clearShadowLayer();
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
