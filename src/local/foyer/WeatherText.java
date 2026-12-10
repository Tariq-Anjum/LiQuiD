package local.foyer;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads Open-Meteo's answers. Pure Java, so it can be tested. */
final class WeatherText {
    private static final Pattern TEMPERATURE = Pattern.compile("\"temperature_2m\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern CODE = Pattern.compile("\"weather_code\"\\s*:\\s*(\\d+)");
    private WeatherText() { }

    /** "Partly cloudy  24°", or null when the answer has no current weather. */
    static String now(String json) {
        int at = json.indexOf("\"current\"");
        if (at < 0) return null;
        String part = json.substring(at);
        Matcher t = TEMPERATURE.matcher(part), c = CODE.matcher(part);
        if (!t.find() || !c.find()) return null;
        return words(Integer.parseInt(c.group(1))) + "  " + Math.round(Double.parseDouble(t.group(1))) + "\u00b0";
    }

    /** WMO weather codes, as Open-Meteo sends them. */
    static String words(int code) {
        if (code == 0) return "Clear";
        if (code <= 2) return "Partly cloudy";
        if (code == 3) return "Cloudy";
        if (code <= 48) return "Fog";
        if (code <= 57) return "Drizzle";
        if (code <= 67) return "Rain";
        if (code <= 77) return "Snow";
        if (code <= 82) return "Showers";
        if (code <= 86) return "Snow showers";
        return "Thunderstorm";
    }

    /** Places found by name: {name shown, latitude, longitude}. */
    static List<String[]> places(String json) {
        List<String[]> found = new ArrayList<>();
        for (String item : json.split("\\{\"id\"")) {
            String name = text(item, "name"), lat = number(item, "latitude"), lon = number(item, "longitude");
            if (name == null || lat == null || lon == null) continue;
            String region = text(item, "admin1"), country = text(item, "country");
            String shown = name + (region != null && !region.equals(name) ? ", " + region : "") + (country != null ? ", " + country : "");
            found.add(new String[]{shown, lat, lon});
            if (found.size() == 6) break;
        }
        return found;
    }

    private static String number(String item, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d{1,3}(?:\\.\\d+)?)[,}]").matcher(item);
        return m.find() ? m.group(1) : null;
    }

    private static String text(String item, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){1,80})\"").matcher(item);
        if (!m.find()) return null;
        StringBuilder out = new StringBuilder();
        String raw = m.group(1);
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch != '\\' || i + 1 >= raw.length()) { out.append(ch); continue; }
            char next = raw.charAt(++i);
            if (next == 'u' && i + 4 < raw.length()) {
                try { out.append((char) Integer.parseInt(raw.substring(i + 1, i + 5), 16)); i += 4; }
                catch (NumberFormatException e) { return null; }
            } else out.append(next);
        }
        return out.toString();
    }
}
