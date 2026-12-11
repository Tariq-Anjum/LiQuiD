package local.foyer;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;

public final class LayoutTest {
    public static void main(String[] args) throws Exception {
        Layout l = new Layout();
        for (String pkg : Layout.FIRST) l.discover(pkg, false);
        l.firstRun(new HashSet<>(Layout.FIRST));
        Checks.that(l.favourites.equals(Layout.FIRST.subList(0, 6)), "seed order, at most six");
        Layout atv = new Layout();
        atv.firstRun(new HashSet<>(java.util.Arrays.asList("com.netflix.ninja", "com.amazon.amazonvideo.livingroom", "com.sonyliv")));
        Checks.that(atv.favourites.equals(java.util.Arrays.asList("com.netflix.ninja", "com.amazon.amazonvideo.livingroom", "com.sonyliv")), "Android TV names seed too");
        l.discover("org.example.app", true);
        Checks.that(!l.favourite("org.example.app", new HashSet<>(Layout.FIRST)), "six is the limit");
        Layout gone = l.copy();
        HashSet<String> installed = new HashSet<>(Layout.FIRST); installed.remove(Layout.FIRST.get(2));
        Checks.that(gone.favourite("org.example.app", installed) && gone.favourites.size() == 6
                && !gone.favourites.contains(Layout.FIRST.get(2)) && !gone.hidden.contains("org.example.app"), "absent favourite gives way");
        gone.hide("org.example.app");
        Checks.that(gone.favourites.size() == 5 && gone.hidden.contains("org.example.app"), "hiding frees the place");
        String odd = "a,b=c\nहिन्दी اردو";
        l.rename(Layout.FIRST.get(0), odd);
        Layout restored = LayoutStore.decode(new ByteArrayInputStream(LayoutStore.encode(l)));
        Checks.that(restored.names.get(Layout.FIRST.get(0)).equals(odd), "odd names round trip");
        Checks.that(restored.hidden.contains("org.example.app"), "hide persists");
        restored.rename(Layout.FIRST.get(0), "");
        Checks.that(!restored.names.containsKey(Layout.FIRST.get(0)), "empty restores name");
        List<String> visible = Arrays.asList(Layout.FIRST.get(0), Layout.FIRST.get(2), Layout.FIRST.get(3));
        Layout.move(restored.order, visible, 0, 2);
        Checks.that(restored.order.indexOf(visible.get(0)) > restored.order.indexOf(visible.get(2)), "grid move");
        Checks.that(restored.order.contains(Layout.FIRST.get(1)), "absent app position retained");
        Layout.move(restored.favourites, restored.favourites.subList(0, 6), 0, 5);
        Checks.that(restored.favourites.get(5).equals(Layout.FIRST.get(0)), "favourite move");
        Checks.that(Layout.navigate(5, 8, 6, 0, 1) == 7, "down to short row last tile");
        Checks.that(Layout.navigate(6, 8, 6, -1, 0) == 6, "left boundary");
        Checks.that(Layout.navigate(5, 8, 6, 1, 0) == 5, "right boundary");
        Checks.that(Layout.navigate(7, 8, 6, 0, -1) == 1, "up column");
        Checks.that(Layout.navigate(3, 8, 6, 0, -1) == 3, "top boundary");
        Path directory = Files.createTempDirectory(Path.of("build"), "layout-test-");
        LayoutStore store = new LayoutStore(directory.toFile());
        Checks.that(!store.load().initialized, "defaults");
        store.save(l);
        Layout edited = l.copy(); edited.wallpaper = "black"; store.save(edited);
        Files.writeString(directory.resolve("layout.properties"), "damaged");
        Checks.that(store.load().wallpaper.equals("nature") && store.state().contains("Recovered"), "last good recovery");
        Checks.that(store.load().wallpaper.equals("nature") && store.state().contains("healthy"), "damaged file was healed");
        Files.writeString(directory.resolve("layout.properties"), "damaged");
        Files.writeString(directory.resolve("layout.last-good.properties"), "damaged");
        Checks.that(!store.load().initialized && store.state().contains("defaults"), "both bad use defaults");
        store.save(l);
        Checks.that(store.load().names.get(Layout.FIRST.get(0)).equals(odd), "damaged files can be repaired");
        rejectMutations(l);
        LayoutStore clean = new LayoutStore(Files.createTempDirectory(Path.of("build"), "reject-test-").toFile());
        clean.save(l);
        Properties invalid = l.properties(); invalid.setProperty("version", "2");
        Checks.rejects(() -> Layout.parse(invalid), "bad restore before commit");
        Checks.that(clean.load().names.get(Layout.FIRST.get(0)).equals(odd), "rejected restore preserves file");
        Checks.rejects(() -> LayoutStore.decode(new ByteArrayInputStream(new byte[LayoutStore.MAX_BYTES + 1])), "size cap");
        byte[] bytes = "version=1\nversion=1".getBytes(StandardCharsets.US_ASCII);
        Checks.rejects(() -> LayoutStore.decode(new ByteArrayInputStream(bytes)), "duplicate fields");
        Layout blank = new Layout(); blank.firstRun(new HashSet<>());
        blank.discover("org.example.app", false); blank.firstRun(new HashSet<>(Layout.FIRST));
        Checks.that(blank.favourites.isEmpty(), "no filling later");
        Properties old = l.properties(); old.remove("every"); old.remove("icons"); old.remove("pack"); old.setProperty("wallpaper", "hills"); // As saved by 1.0.
        Layout kept = Layout.parse(old);
        Checks.that(kept.wallpaper.equals("nature") && kept.every == 60 && kept.favourites.equals(l.favourites) && kept.names.equals(l.names), "1.0 layout is kept");
        Checks.that(kept.icons.equals("glass") && kept.pack.isEmpty(), "older layouts get glass icons");
        Layout styled = l.copy(); styled.icons = "banners"; styled.pack = "dev.projectivy.blueprint.app"; styled.wallpaper = "kids"; styled.look = "black"; styled.ring = "logo";
        Layout back = Layout.parse(styled.properties());
        styled.iconChoice.put("com.netflix.ninja", "dev.projectivy.blueprint.app/netflix"); styled.iconChoice.put("org.example.app", "file");
        Checks.that(Layout.parse(styled.properties()).iconChoice.equals(styled.iconChoice), "chosen icons kept");
        Checks.that(back.icons.equals("banners") && back.pack.equals(styled.pack) && back.wallpaper.equals("kids") && back.look.equals("black") && back.ring.equals("logo"), "icon style, pack and kids kept");
        Layout fresh = new Layout();
        fresh.discover("com.amazon.ssm", false); fresh.discover("org.videolan.vlc", false);
        Checks.that(fresh.hidden.contains("com.amazon.ssm") && !fresh.hidden.contains("org.videolan.vlc"), "helpers start hidden, real apps do not");
        fresh.favourite("com.amazon.ssm", new java.util.HashSet<>(fresh.order)); fresh.discover("com.amazon.ssm", false);
        Checks.that(!fresh.hidden.contains("com.amazon.ssm"), "an app the user brought back stays visible");
        System.out.println("LayoutTest PASS (" + Checks.count + " checks)");
    }

    private static void rejectMutations(Layout l) throws Exception {
        String[][] mutations = {{"version", "9"}, {"wallpaper", "../file"}, {"every", "7"}, {"hidden", "com.unknown.app"},
                {"order", "org.example.app,org.example.app"}, {"extra", "value"},
                {"favourites", String.join(",", Layout.FIRST) + ",org.example.app"},
                {"name.com.unknown.app", "bad"}, {"order", "../escape"},
                {"name.com.netflix.ninja", "bad\u0000name"}, {"initialized", "maybe"}, {"icons", "big"}, {"pack", "../x"}, {"look", "neon"}, {"ring", "red"}, {"icon.com.netflix.ninja", "../evil"}, {"icon.com.unknown.app", "app"}};
        for (String[] change : mutations) {
            Properties p = l.properties(); p.setProperty(change[0], change[1]);
            Checks.rejects(() -> Layout.parse(p), "reject " + change[0]);
        }
    }
}
