import android.app.UiAutomation;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Looks at the screen of the test phone and measures every text on it, letter by letter (picked 2026-12-23, 8B).
 * Runs as a shell program like „uiautomator dump“ does: app_process / Words [how often to scroll on]
 * Prints one line per finding: SPLIT or CUT, a tab, the text, a tab, the word or what is left of the text.
 */
public class Words {
    static final String KEY = AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY;
    static final String PKG = "com.multiapp";
    static final Set<String> found = new LinkedHashSet<>();
    static int texts = 0;

    public static void main(String[] a) throws Exception {
        int scrolls = a.length > 0 ? Integer.parseInt(a[0]) : 0;
        Class<?> c = Class.forName("com.android.uiautomator.core.UiAutomationShellWrapper");
        Object w = c.getConstructor().newInstance();
        c.getMethod("connect").invoke(w);
        try {
            UiAutomation ui = (UiAutomation) c.getMethod("getUiAutomation").invoke(w);
            AccessibilityServiceInfo info = ui.getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
            ui.setServiceInfo(info);
            for (int i = 0; ; i++) {
                try { ui.waitForIdle(300, 3000); } catch (Exception e) { /* something moves all the time: measure anyway */ }
                AccessibilityNodeInfo root = ui.getRootInActiveWindow();
                if (root == null) break;
                walk(root, new ArrayList<>());
                AccessibilityNodeInfo s = i < scrolls ? list(root) : null;
                if (s == null || !s.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break;
                Thread.sleep(500);
            }
        } finally {
            c.getMethod("disconnect").invoke(w);
        }
        for (String f : found) System.out.println(f);
        System.out.println("TEXTS\t" + texts);
        System.exit(0);
    }

    static Rect place(AccessibilityNodeInfo n) { Rect r = new Rect(); n.getBoundsInScreen(r); return r; }

    /** the tallest thing on the screen that can scroll on */
    static AccessibilityNodeInfo list(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo best = n.isScrollable() && n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
            && !n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT) ? n : null;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo k = n.getChild(i);
            if (k == null) continue;
            AccessibilityNodeInfo b = list(k);
            if (b != null && (best == null || place(b).height() > place(best).height())) best = b;
        }
        return best;
    }

    /** [around]: the places of the screen and of everything that scrolls around this node; a text at their edge is only half in view */
    static void walk(AccessibilityNodeInfo n, List<Rect> around) {
        List<Rect> in = around;
        if (around.isEmpty() || n.isScrollable()) { in = new ArrayList<>(around); in.add(place(n)); }
        if (n.isVisibleToUser() && PKG.contentEquals(String.valueOf(n.getPackageName())) && n.getText() != null && !n.isEditable()
            && n.getAvailableExtraData().contains(KEY)) measure(n, in);
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo k = n.getChild(i);
            if (k != null) walk(k, in);
        }
    }

    static void measure(AccessibilityNodeInfo n, List<Rect> around) {
        String t = n.getText().toString();
        int len = Math.min(t.length(), 1500);
        if (len == 0) return;
        Bundle b = new Bundle();
        b.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0);
        b.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, len);
        if (!n.refreshWithExtraData(KEY, b)) return;
        Parcelable[] p = n.getExtras().getParcelableArray(KEY);
        if (p == null) return;
        texts++;
        String line = t.replace('\n', ' ').replace('\t', ' ');
        int last = -1;
        float left = Float.MAX_VALUE;
        boolean gone = false;
        for (int i = 0; i < p.length && i < len; i++) {
            RectF r = (RectF) p[i];
            if (r == null) { if (Character.isLetterOrDigit(t.charAt(i))) gone = true; continue; }
            if (i > 0 && p[i - 1] != null && Character.isLetter(t.charAt(i)) && Character.isLetter(t.charAt(i - 1))) {
                RectF q = (RectF) p[i - 1];
                if (r.top > q.top + q.height() / 2) {
                    int from = i, to = i;
                    while (from > 0 && Character.isLetterOrDigit(t.charAt(from - 1))) from--;
                    while (to < t.length() && Character.isLetterOrDigit(t.charAt(to))) to++;
                    // longer ones are no words but checksums, keys and the like
                    if (to - from <= 30) found.add("SPLIT\t" + line + "\t" + t.substring(from, i) + "|" + t.substring(i, to));
                }
            }
            last = i;
            left = Math.min(left, r.left);
        }
        if (!gone) return;
        Rect at = place(n);
        // Compose gives the letters of a centred text as if the text were as wide as its room, not as its label: they lie
        // too far right and seem to be missing at the end. A text that is really cut off starts at the left edge.
        if (last < 0 ? at.width() > 16 : left > at.left + 3) return;
        for (Rect s : around) if (at.left <= s.left + 2 || at.right >= s.right - 2 || at.top <= s.top + 2 || at.bottom >= s.bottom - 2) return;
        found.add("CUT\t" + line + "\t" + (last < 0 ? "" : t.substring(0, last + 1).replace('\n', ' ')));
    }
}
