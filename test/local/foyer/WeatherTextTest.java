package local.foyer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Checks the weather answer reader. With two paths it also reads real saved answers (forecast, then place search). */
public final class WeatherTextTest {
    public static void main(String[] args) throws Exception {
        String answer = "{\"current_units\":{\"temperature_2m\":\"\u00b0C\",\"weather_code\":\"wmo code\"},"
                + "\"current\":{\"time\":\"2026-12-10T21:45\",\"temperature_2m\":-3.6,\"weather_code\":71}}";
        Checks.that("Snow  -4\u00b0".equals(WeatherText.now(answer)), "snow below zero: " + WeatherText.now(answer));
        Checks.that(WeatherText.now("{\"error\":true}") == null, "no current weather");
        Checks.that(WeatherText.words(0).equals("Clear") && WeatherText.words(95).equals("Thunderstorm"), "codes");
        String search = "{\"results\":[{\"id\":1,\"name\":\"S\\u00e3o Paulo\",\"latitude\":-23.5475,\"longitude\":-46.63611,"
                + "\"postcodes\":[\"1\"],\"country\":\"Brazil\",\"admin1\":\"S\u00e3o Paulo\"},{\"id\":2,\"name\":\"Nowhere\"}]}";
        List<String[]> places = WeatherText.places(search);
        Checks.that(places.size() == 1, "only complete places: " + places.size());
        Checks.that(places.get(0)[0].equals("S\u00e3o Paulo, Brazil") && places.get(0)[1].equals("-23.5475")
                && places.get(0)[2].equals("-46.63611"), "name and position: " + places.get(0)[0]);
        Checks.that(WeatherText.places("{\"generationtime_ms\":0.1}").isEmpty(), "nothing found");
        if (args.length == 2) {
            Checks.that(WeatherText.now(Files.readString(Path.of(args[0]), StandardCharsets.UTF_8)) != null, "real forecast");
            Checks.that(!WeatherText.places(Files.readString(Path.of(args[1]), StandardCharsets.UTF_8)).isEmpty(), "real place search");
        }
        System.out.println("WeatherTextTest PASS (" + Checks.count + " checks)");
    }
}
