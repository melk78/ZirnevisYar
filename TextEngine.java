package ir.zirnevisyar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Display;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** حالت متن: از صفحه عکس می‌گیرد و زیرنویس انگلیسی را با OCR می‌خواند. */
final class TextEngine {
    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextRecognizer recognizer =
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final Supplier<Rect> exclude;
    private final Consumer<String> onText;
    private VirtualDisplay display;
    private ImageReader reader;
    private int width, height;
    private boolean busy, stopped;
    private String last = "";

    TextEngine(Context c, Supplier<Rect> exclude, Consumer<String> onText) {
        context = c;
        this.exclude = exclude;
        this.onText = onText;
    }

    private DisplayMetrics metrics() {
        DisplayMetrics m = new DisplayMetrics();
        context.getSystemService(DisplayManager.class)
                .getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        return m;
    }

    void start(MediaProjection projection) {
        DisplayMetrics m = metrics();
        width = m.widthPixels;
        height = m.heightPixels;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        display = projection.createVirtualDisplay("zirnevis", width, height, m.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
        handler.post(loop);
    }

    /** هنگام چرخش صفحه */
    void resize() {
        if (display == null) return;
        DisplayMetrics m = metrics();
        if (m.widthPixels == width && m.heightPixels == height) return;
        width = m.widthPixels;
        height = m.heightPixels;
        ImageReader old = reader;
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        display.resize(width, height, m.densityDpi);
        display.setSurface(reader.getSurface());
        old.close();
    }

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            if (stopped) return;
            if (!busy) scan();
            handler.postDelayed(this, Prefs.num(context, Prefs.SCAN_MS));
        }
    };

    private void scan() {
        Bitmap area = null;
        try (Image image = reader.acquireLatestImage()) {
            if (image == null) return; // صفحه تغییری نکرده
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            Bitmap full = Bitmap.createBitmap(plane.getRowStride() / plane.getPixelStride(),
                    image.getHeight(), Bitmap.Config.ARGB_8888);
            full.copyPixelsFromBuffer(buffer);
            Rect hide = exclude.get();
            Paint black = new Paint();
            black.setColor(0xFF000000);
            new Canvas(full).drawRect(hide, black);
            int top = height * Prefs.num(context, Prefs.TOP) / 100;
            int bottom = height * Prefs.num(context, Prefs.BOTTOM) / 100;
            area = Bitmap.createBitmap(full, 0, top, width, Math.max(32, Math.min(height, bottom) - top));
            if (area != full) full.recycle();
        } catch (Exception e) {
            Notifier.show(context, Notifier.ERROR, "خواندن صفحه ناموفق بود: " + e.getMessage());
            return;
        }
        busy = true;
        final Bitmap crop = area;
        recognizer.process(InputImage.fromBitmap(crop, 0))
                .addOnSuccessListener(result -> {
                    String s = result.getText().replace('\n', ' ').trim();
                    if (!stopped && s.length() > 2 && s.matches(".*[A-Za-z]{2,}.*") && !s.equals(last)) {
                        last = s;
                        onText.accept(s);
                    }
                })
                .addOnFailureListener(e ->
                        Notifier.show(context, Notifier.ERROR, "تشخیص متن ناموفق بود: " + e.getMessage()))
                .addOnCompleteListener(t -> {
                    busy = false;
                    crop.recycle();
                });
    }

    void stop() {
        stopped = true;
        handler.removeCallbacks(loop);
        if (display != null) display.release();
        if (reader != null) reader.close();
        recognizer.close();
    }
}
