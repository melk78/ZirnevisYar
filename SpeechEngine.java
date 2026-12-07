package ir.zirnevisyar;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * حالت صدا. دو منبع:
 *  - میکروفون: صدای بلندگو را می‌شنود.
 *  - صدای داخلی (اندروید ۱۳ به بالا، آزمایشی): صدای برنامه‌ها مستقیم به تشخیص گفتار داده می‌شود.
 */
final class SpeechEngine implements RecognitionListener {
    private static final int RATE = 16000;
    private final Context context;
    private final Consumer<String> onText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private AudioRecord record;
    private volatile OutputStream sink;
    private volatile boolean stopped;
    private ParcelFileDescriptor source;
    private int failures;

    SpeechEngine(Context c, Consumer<String> onText) {
        context = c;
        this.onText = onText;
    }

    /** projection برابر null یعنی استفاده از میکروفون */
    @SuppressLint({"MissingPermission", "NewApi"})
    boolean start(MediaProjection projection) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Notifier.show(context, Notifier.ERROR,
                    "سرویس تشخیص گفتار روی گوشی نیست. برنامه Google را نصب یا به‌روز کنید.");
            return false;
        }
        if (projection != null) {
            AudioPlaybackCaptureConfiguration config =
                    new AudioPlaybackCaptureConfiguration.Builder(projection)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                            .build();
            record = new AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(config)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build())
                    .setBufferSizeInBytes(RATE * 2)
                    .build();
            record.startRecording();
            new Thread(this::pump, "audio-pump").start();
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context);
        recognizer.setRecognitionListener(this);
        listen();
        return true;
    }

    private void pump() {
        byte[] buf = new byte[3200];
        int silent = 0;
        while (!stopped) {
            int n = record.read(buf, 0, buf.length);
            if (n <= 0) continue;
            boolean quiet = true;
            for (int i = 0; i < n; i++) if (buf[i] != 0) { quiet = false; break; }
            silent = quiet ? silent + 1 : 0;
            if (silent == 80) {
                Notifier.show(context, Notifier.WARN,
                        "صدایی دریافت نمی‌شود. شاید این برنامه ضبط صدا را بسته؛ حالت میکروفون را امتحان کنید.");
            }
            OutputStream out = sink;
            if (out != null) {
                try {
                    out.write(buf, 0, n);
                } catch (IOException ignored) {
                    sink = null; // نشست تمام شده
                }
            }
        }
        record.release();
    }

    @SuppressLint("InlinedApi")
    private void listen() {
        if (stopped) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        if (record != null) {
            closePipe();
            try {
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                source = pipe[0];
                sink = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
            } catch (IOException e) {
                Notifier.show(context, Notifier.ERROR, "ارسال صدای داخلی ناموفق بود.");
                return;
            }
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE);
        }
        recognizer.startListening(i);
    }

    private void closePipe() {
        OutputStream out = sink;
        sink = null;
        try {
            // اول سمت خواندن بسته می‌شود تا نوشتنِ معطل‌مانده آزاد شود
            if (source != null) source.close();
            if (out != null) out.close();
        } catch (IOException ignored) {
        }
    }

    private void restart(int wait) {
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::listen, wait);
    }

    private void emit(Bundle b) {
        ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (!stopped && list != null && !list.isEmpty() && !list.get(0).trim().isEmpty()) {
            onText.accept(list.get(0).trim());
        }
    }

    @Override public void onResults(Bundle results) {
        failures = 0;
        emit(results);
        restart(100);
    }

    private long lastPartial;

    @Override public void onPartialResults(Bundle partial) {
        long now = System.currentTimeMillis();
        if (now - lastPartial < 1200) return;
        lastPartial = now;
        emit(partial);
    }

    @Override public void onError(int error) {
        if (stopped) return;
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            Notifier.show(context, Notifier.ERROR, "مجوز میکروفون داده نشده است.");
            return;
        }
        boolean quiet = error == SpeechRecognizer.ERROR_NO_MATCH
                || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        if (!quiet) {
            failures++;
            Notifier.show(context, Notifier.WARN, "خطای تشخیص گفتار (کد " + error + ")");
        }
        if (failures >= 6) {
            Notifier.show(context, Notifier.ERROR, record != null
                    ? "این گوشی صدای داخلی را پشتیبانی نمی‌کند. حالت میکروفون را روشن کنید."
                    : "تشخیص گفتار متوقف شد. ترجمه را خاموش و روشن کنید.");
            return;
        }
        restart(300 + failures * 700);
    }

    @Override public void onReadyForSpeech(Bundle params) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float rms) { }
    @Override public void onBufferReceived(byte[] buffer) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onEvent(int type, Bundle params) { }

    void stop() {
        stopped = true;
        handler.removeCallbacksAndMessages(null);
        closePipe();
        if (recognizer != null) recognizer.destroy();
    }
}
