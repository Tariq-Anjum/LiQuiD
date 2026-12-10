package local.foyer;

public final class WalkTest {
    public static void main(String[] args) {
        Checks.that(Walk.matches("Display & Audio", Walk.displayAndSound().wanted()), "Indian and British name");
        Checks.that(Walk.matches("Display & Sounds", Walk.displayAndSound().wanted()), "American name");
        Checks.that(Walk.matches("DISPLAY AND AUDIO, 5 of 13", Walk.picture("Adaptive").wanted()), "capitals and position");
        Checks.that(!Walk.matches("Display", "Display & Audio"), "Display is another row");
        Checks.that(!Walk.matches("Display & Audio", "Display"), "Display & Audio is not Display");
        System.out.println("WalkTest PASS (" + Checks.count + " checks)");
    }
}
