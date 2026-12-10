package local.foyer;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Today's weather beside the clock, from Open-Meteo (free, no account). Only the chosen place's position is sent. */
final class Weather {
    private static final long FRESH = 30 * 60_000, STALE = 3 * 3600_000, RETRY = 10 * 60_000;
    private Weather() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("weather", Context.MODE_PRIVATE); }

    static String place(Context c) { return prefs(c).getString("place", ""); }

    /** What to show now, or empty. */
    static String shown(Context c) {
        SharedPreferences p = prefs(c);
        long age = System.currentTimeMillis() - p.getLong("at", 0);
        return place(c).isEmpty() || age < 0 || age > STALE ? "" : p.getString("text", "");
    }

    static boolean due(Context c) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis(), age = now - p.getLong("at", 0), tried = now - p.getLong("tried", 0);
        return !place(c).isEmpty() && (age < 0 || age > FRESH) && (tried < 0 || tried > RETRY);
    }

    static void choose(Context c, String[] place) {
        prefs(c).edit().putString("place", place[0]).putString("lat", place[1]).putString("lon", place[2])
                .remove("at").remove("tried").remove("text").apply();
    }

    static void off(Context c) { prefs(c).edit().clear().apply(); }

    /** Slow: network. */
    static void refresh(Context c) throws IOException {
        SharedPreferences p = prefs(c);
        p.edit().putLong("tried", System.currentTimeMillis()).apply();
        String text = WeatherText.now(get("https://api.open-meteo.com/v1/forecast?latitude=" + p.getString("lat", "")
                + "&longitude=" + p.getString("lon", "") + "&current=temperature_2m,weather_code"));
        if (text == null) throw new IOException("No weather in the answer");
        p.edit().putString("text", text).putLong("at", System.currentTimeMillis()).apply();
    }

    /** Slow: network. */
    static List<String[]> search(String name) throws IOException {
        return WeatherText.places(get("https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name="
                + URLEncoder.encode(name, "UTF-8")));
    }

    private static String get(String url) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Feed.get(url, out, 200_000);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
