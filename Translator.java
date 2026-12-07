package ir.zirnevisyar;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ترجمه آنلاین انگلیسی به فارسی؛ سرویس اصلی گوگل (رایگان و غیررسمی) و پشتیبان MyMemory. */
final class Translator {
    interface Callback {
        void done(String persian);
        void failed(String reason);
    }

    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, String> cache = new LinkedHashMap<String, String>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) {
            return size() > 200;
        }
    };

    void translate(String english, Callback cb) {
        if (pool.isShutdown()) return;
        pool.execute(() -> {
            try {
                String result;
                synchronized (cache) { result = cache.get(english); }
                if (result == null) {
                    String q = URLEncoder.encode(english, "UTF-8");
                    try {
                        result = google(q);
                    } catch (Exception first) {
                        result = myMemory(q);
                    }
                    synchronized (cache) { cache.put(english, result); }
                }
                String out = result;
                main.post(() -> cb.done(out));
            } catch (Exception e) {
                main.post(() -> cb.failed("ترجمه انجام نشد. اینترنت یا فیلترشکن را بررسی کنید. ("
                        + e.getClass().getSimpleName() + ")"));
            }
        });
    }

    private String google(String q) throws Exception {
        JSONArray parts = new JSONArray(fetch(
                "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=fa&dt=t&q=" + q))
                .getJSONArray(0);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) b.append(parts.getJSONArray(i).getString(0));
        return b.toString();
    }

    private String myMemory(String q) throws Exception {
        JSONObject o = new JSONObject(fetch(
                "https://api.mymemory.translated.net/get?langpair=en%7Cfa&q=" + q));
        if (o.getInt("responseStatus") != 200) throw new IOException("MyMemory limit");
        return o.getJSONObject("responseData").getString("translatedText");
    }

    private String fetch(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    void close() {
        pool.shutdownNow();
    }
}
