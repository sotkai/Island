package dev.sotkai.island;

import android.net.Uri;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.net.ssl.HttpsURLConnection;

/** Optional city forecast. Only the city string and public city coordinates leave the device. */
final class Weather {
    static final String CITY = "city", LABEL = "weatherLabel", TEMP = "temp", CODE = "code", STAMP = "forecastAt";
    private static final ExecutorService NETWORK = Executors.newSingleThreadExecutor();
    private static final long HOUR = 3_600_000;
    private static long lastAttempt;
    private static int generation;
    private static boolean pending;

    private Weather() {}

    static boolean fresh(Prefs p) {
        if (p.value(CITY).isEmpty()) return false;
        long age = System.currentTimeMillis() - p.data.getLong(STAMP, 0);
        return age >= 0 && age < 3 * HOUR;
    }

    static void refreshIfNeeded(Prefs p) {
        if (pending || p.value(CITY).isEmpty()) return;
        long age = System.currentTimeMillis() - p.data.getLong(STAMP, 0);
        if (age >= 0 && age < HOUR) return;
        if (lastAttempt != 0 && SystemClock.elapsedRealtime() - lastAttempt < 15 * 60_000) return;
        update(p, p.value(CITY), error -> {});
    }

    static void clear(Prefs p) {
        generation++;
        pending = false;
        p.data.edit().remove(CITY).remove(LABEL).remove(TEMP).remove(CODE).remove(STAMP).apply();
    }

    static void update(Prefs p, String city, Consumer<String> callback) {
        int request = ++generation;
        pending = true;
        lastAttempt = SystemClock.elapsedRealtime();
        NETWORK.execute(() -> {
            try {
                String search = "https://geocoding-api.open-meteo.com/v1/search?name="
                        + Uri.encode(city) + "&count=1&language=ru&format=json";
                JSONArray matches = load(search).optJSONArray("results");
                if (matches == null || matches.length() == 0) {
                    fail(request, callback, "Не удалось найти город. Проверьте написание.");
                    return;
                }
                JSONObject place = matches.getJSONObject(0);
                String label = place.getString("name");
                String url = "https://api.open-meteo.com/v1/forecast?latitude=" + place.getDouble("latitude")
                        + "&longitude=" + place.getDouble("longitude")
                        + "&current=temperature_2m,weather_code&timezone=auto";
                JSONObject weather = load(url).getJSONObject("current");
                int temp = (int) Math.round(weather.getDouble("temperature_2m"));
                int code = weather.getInt("weather_code");
                Apps.MAIN.post(() -> {
                    if (request != generation) return;
                    pending = false;
                    p.data.edit().putString(CITY, city).putString(LABEL, label)
                            .putInt(TEMP, temp).putInt(CODE, code)
                            .putLong(STAMP, System.currentTimeMillis()).apply();
                    callback.accept(null);
                });
            } catch (Exception failure) {
                fail(request, callback, "Нет свежих данных. Проверьте интернет и повторите.");
            }
        });
    }

    private static void fail(int request, Consumer<String> callback, String message) {
        Apps.MAIN.post(() -> {
            if (request == generation) {
                pending = false;
                callback.accept(message);
            }
        });
    }

    private static JSONObject load(String url) throws Exception {
        HttpsURLConnection client = (HttpsURLConnection) new URL(url).openConnection();
        client.setConnectTimeout(6000);
        client.setReadTimeout(8000);
        client.setInstanceFollowRedirects(false);
        try {
            if (client.getResponseCode() != 200) throw new java.io.IOException("Weather unavailable");
            try (InputStream source = client.getInputStream();
                 ByteArrayOutputStream result = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = source.read(buffer)) != -1) {
                    if (result.size() + count > 128 * 1024) throw new java.io.IOException("Weather too large");
                    result.write(buffer, 0, count);
                }
                return new JSONObject(new String(result.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            client.disconnect();
        }
    }

    static int icon(int code) {
        if (code == 0) return R.drawable.ic_sun;
        if (code <= 2) return R.drawable.ic_cloud_sun;
        if (code == 3) return R.drawable.ic_cloud;
        if (code <= 48) return R.drawable.ic_cloud_fog;
        if (code >= 95) return R.drawable.ic_cloud_lightning;
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return R.drawable.ic_cloud_snow;
        return R.drawable.ic_cloud_rain;
    }

    static String reading(Prefs prefs) {
        int value = prefs.number(TEMP, 0);
        return (value > 0 ? "+" : "") + value + "°";
    }
}
