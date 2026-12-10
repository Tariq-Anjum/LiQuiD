package local.foyer;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Presses rows in Amazon's own Settings for the user, because Amazon lets no other app open its Display pages.
 * It looks only at Amazon's Settings, only after a choice made in Foyer, and never presses Amazon's Confirm.
 * If a row is not found it stops there, so the user is already part of the way.
 */
final class Walk {
    static final int STEP_MS = 250, LIMIT_MS = 12_000;
    private static final int WIDEST = 400, SCROLLS = 6;
    private final List<String> steps;
    private int at;
    private int looks;
    private int scrolls;
    private Rect seen;

    private Walk(List<String> steps) { this.steps = steps; }
    static Walk displayAndSound() { return new Walk(Collections.singletonList("Display & Audio")); }
    static Walk picture(String option) { return new Walk(Arrays.asList("Display & Audio", "Display", "Dynamic Range Settings", option)); }

    static boolean isSettings(CharSequence pkg) {
        return pkg != null && (Switch.AMAZON.contentEquals(pkg) || "com.amazon.tv.settings.v2".contentEquals(pkg));
    }

    boolean done() { return at >= steps.size(); }
    String wanted() { return steps.get(at); }

    /** One look at the screen; returns whether a row was pressed. */
    boolean step(AccessibilityNodeInfo root, Predicate<AccessibilityNodeInfo> press) {
        if (done() || root == null || !isSettings(root.getPackageName())) return false;
        int[] budget = {WIDEST};
        AccessibilityNodeInfo row = find(root, wanted(), budget);
        if (row != null) {
            budget[0] = WIDEST;
            // A row can show its current choice under its name: the old page is then still there, so wait for the next one.
            if (at > 0 && row.equals(find(root, steps.get(at - 1), budget))) return false;
            Rect place = new Rect();
            row.getBoundsInScreen(place);
            if (!place.equals(seen)) { seen = place; return false; } // Still sliding in: a tap could hit the row beside it.
            if (!press.test(row)) return false;
            at++; looks = 0; scrolls = 0; seen = null;
            return true;
        }
        if (++looks % 3 == 0 && scrolls < SCROLLS) { // Gives a page time to fill before looking further down.
            budget[0] = WIDEST;
            AccessibilityNodeInfo list = scrollable(root, budget);
            if (list != null && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) scrolls++;
        }
        return false;
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, int[] budget) {
        if (node == null || budget[0]-- <= 0) return null;
        if (node.isVisibleToUser() && (matches(node.getText(), label) || matches(node.getContentDescription(), label))) {
            AccessibilityNodeInfo press = node;
            while (press != null && !press.isClickable()) press = press.getParent();
            if (press != null) return press;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = find(node.getChild(i), label, budget);
            if (found != null) return found;
        }
        return null;
    }

    private static AccessibilityNodeInfo scrollable(AccessibilityNodeInfo node, int[] budget) {
        if (node == null || budget[0]-- <= 0) return null;
        if (node.isScrollable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = scrollable(node.getChild(i), budget);
            if (found != null) return found;
        }
        return null;
    }

    /** "Display & Audio", "DISPLAY AND AUDIO", "Display & Audio, 5 of 13" and the American "Display & Sounds" are the same row; "Display" is not. */
    static boolean matches(CharSequence text, String label) {
        if (text == null) return false;
        String seen = plain(text.toString()), wanted = plain(label);
        return seen.equals(wanted) || seen.startsWith(wanted + ",");
    }
    private static String plain(String text) { return text.trim().toLowerCase(Locale.ROOT).replace("&", "and").replace("display and sounds", "display and audio"); }
}
