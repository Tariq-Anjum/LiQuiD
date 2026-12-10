package local.foyer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Checks the icon pack list reader. With a path argument it also reads a real pack's list (tab separated). */
public final class IconMapTest {
    public static void main(String[] args) throws Exception {
        IconMap map = new IconMap();
        map.add("ComponentInfo{com.netflix.ninja/com.netflix.ninja.MainActivity}", "netflix");
        map.add("ComponentInfo{com.netflix.ninja/com.netflix.ninja.Other}", "netflix_other");
        map.add("ComponentInfo{org.example/.Main}", "example");
        map.add("ComponentInfo{org.bad/x}", "../evil");
        map.add("ComponentInfo{/only.Activity}", "nothing");
        map.add("not a component", "nothing");
        map.add(null, "nothing");
        Checks.that("netflix".equals(map.find("com.netflix.ninja", "com.netflix.ninja.MainActivity")), "exact activity");
        Checks.that("netflix_other".equals(map.find("com.netflix.ninja", "com.netflix.ninja.Other")), "second activity");
        Checks.that("netflix".equals(map.find("com.netflix.ninja", "com.netflix.ninja.Unknown")), "falls back to the package");
        Checks.that("example".equals(map.find("org.example", "org.example.Main")), "short activity name");
        Checks.that(map.find("org.bad", "x") == null, "unsafe picture name refused");
        Checks.that(map.find("missing.app", "a.B") == null, "unknown app");
        IconMap full = new IconMap();
        int added = 0;
        while (full.add("ComponentInfo{p" + added + ".x/p.A}", "d")) added++;
        Checks.that(added <= IconMap.MOST, "list size is limited: " + added);
        if (args.length == 1) {
            IconMap real = new IconMap();
            for (String line : Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8)) {
                String[] part = line.split("\t");
                if (part.length == 2) real.add(part[0], part[1]);
            }
            Checks.that(real.find("com.netflix.ninja", "com.netflix.ninja.MainActivity") != null, "real pack knows Netflix");
            Checks.that(real.find("org.smarttube.stable", "x.Y") != null, "real pack knows SmartTube");
        }
        System.out.println("IconMapTest PASS (" + Checks.count + " checks)");
    }
}
