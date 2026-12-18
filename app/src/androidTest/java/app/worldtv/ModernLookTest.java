package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;

/**
 * The highlight reads from across the room and moves a little: a lighter surface than the row in a ring, a card that
 * grows while highlighted (also one highlighted before its first layout) and settles back; the Change channel
 * pop-up's tabs all show; the globe's keys never break mid-hint.
 * Each check measures what the app really built and drew.
 */
@RunWith(AndroidJUnit4.class)
public class ModernLookTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** A highlighted Settings row is drawn clearly lighter than the same row without the highlight, inside a blue ring. */
    @Test
    public void theHighlightIsALighterSurfaceThanTheRow() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<int[]> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                @SuppressWarnings("unchecked")
                View row = ((List<View>) Reach.field(a, "settingsFocusRows")).get(0);
                Bitmap idle = Reach.drawn(row.getBackground());
                Bitmap lit = Reach.drawn(row.getBackground(), new int[]{android.R.attr.state_focused});
                seen.set(new int[]{Reach.middle(idle), Reach.middle(lit), Reach.ring(lit)});
            });
            int idle = seen.get()[0], lit = seen.get()[1], ring = seen.get()[2];
            assertTrue("highlighted " + Integer.toHexString(lit) + " should be well lighter than " + Integer.toHexString(idle),
                    Reach.luma(lit) - Reach.luma(idle) >= 20);
            assertTrue("the ring " + Integer.toHexString(ring) + " should be blue", Color.blue(ring) > 200 && Color.blue(ring) > Color.red(ring) + 100);
        }
    }

    /** A Settings row grows a little once it has the highlight, and is back to its size once the highlight leaves it. */
    @Test
    public void aHighlightedRowLiftsAndSettlesBack() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            assertTrue("Settings never laid out", Reach.waitFor(scenario, a -> row(a).getWidth() > 0));
            scenario.onActivity(a -> Reach.call(a, "focusSettingsRow", 0));
            assertTrue("the highlighted row never grew", Reach.waitFor(scenario, a -> row(a).isFocused() && row(a).getScaleX() > 1.005f, 2_000));
            AtomicReference<String> grown = new AtomicReference<>();
            SystemClock.sleep(400); // well past the 120 ms it takes
            scenario.onActivity(a -> grown.set(row(a).getScaleX() + " x " + row(a).getScaleY()));
            assertTrue("it grows a little, no more than 3 %: " + grown.get(), Float.parseFloat(grown.get().split(" x ")[0]) <= 1.03f);
            assertEquals("it grows evenly", grown.get().split(" x ")[0], grown.get().split(" x ")[1]);
            scenario.onActivity(a -> Reach.call(a, "focusSettingsNav"));
            assertTrue("the row didn't settle back", Reach.waitFor(scenario, a -> !row(a).isFocused() && row(a).getScaleX() == 1f
                    && row(a).getScaleY() == 1f, 2_000));
            scenario.onActivity(a -> Reach.call(a, "hideSettings"));
        }
    }

    /**
     * A button highlighted the moment its pop-up opens, before it was ever laid out (the companion website's Close),
     * lifts too, once it is laid out: until then it can't tell how much room it has.
     */
    @Test
    public void aButtonHighlightedBeforeItsFirstLayoutLiftsOnceLaidOut() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String> before = new AtomicReference<>();
            scenario.onActivity(a -> {
                View close = (View) Reach.field(a, "backupCloseButton");
                before.set(close.getWidth() + " px wide");
                Reach.call(a, "showBackup");
            });
            assertEquals("Close was laid out before its pop-up first opened", "0 px wide", before.get());
            boolean lifted = Reach.waitFor(scenario, a -> {
                View close = (View) Reach.field(a, "backupCloseButton");
                return close.isFocused() && close.getWidth() > 0 && close.getScaleX() > 1.005f;
            }, 3_000);
            scenario.onActivity(a -> Reach.call(a, "hideBackup"));
            assertTrue("Close, highlighted as its pop-up opened, never grew", lifted);
        }
    }

    /** The first row of the Settings section that is showing. */
    @SuppressWarnings("unchecked")
    private static View row(MainActivity a) {
        return ((List<View>) Reach.call(a, "sectionRows")).get(0);
    }

    /**
     * All four tabs of the Change channel pop-up (Search & browse, Groups, Recent, Random) show whole within its
     * column, whichever is open, in English and in German and Greek (the longest names), as laid out on this screen.
     */
    @Test
    public void allFourTabsFitInTheColumn() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            // Only laid out, not opened: the pop-up opens over a channel playing full screen.
            scenario.onActivity(a -> ((View) Reach.field(a, "splitPickerOverlay")).setVisibility(View.VISIBLE));
            assertTrue("the tabs never laid out", Reach.waitFor(scenario, a -> tabs(a).getChildAt(0).getWidth() > 0));
            int[] room = {0};
            int tabCount = Reach.read(scenario, a -> tabs(a).getChildCount());
            List<String> outside = new ArrayList<>();
            for (int open = -1; open < tabCount; open++) {
                final int chosen = open;
                scenario.onActivity(a -> {
                    for (int i = 0; i < tabCount; i++) Reach.call(a, "selectTab", tabs(a).getChildAt(i), i == chosen);
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> {
                    View scroll = (View) tabs(a).getParent();
                    room[0] = scroll.getWidth() - scroll.getPaddingLeft() - scroll.getPaddingRight();
                    for (int i = 0; i < tabCount; i++) {
                        View tab = tabs(a).getChildAt(i);
                        int right = tab.getRight() + ((ViewGroup.MarginLayoutParams) tab.getLayoutParams()).rightMargin;
                        if (right > room[0]) outside.add("English, tab " + chosen + " open: tab " + i + " ends at " + right + " of " + room[0]);
                    }
                });
            }
            scenario.onActivity(a -> {
                String lang = (String) Reach.call(a, "setting", "lang", "auto");
                try {
                    for (String longest : new String[]{"de", "el"}) {
                        I18n.set(longest);
                        LinearLayout parent = new LinearLayout(a);
                        LinearLayout row = (LinearLayout) Reach.call(a, "tabRow", parent, (IntConsumer) t -> { });
                        int n = row.getChildCount();
                        for (int open = -1; open < n; open++) {
                            for (int i = 0; i < n; i++) Reach.call(a, "selectTab", row.getChildAt(i), i == open);
                            row.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                            if (row.getMeasuredWidth() > room[0]) {
                                outside.add(longest + ", tab " + open + " open: the tabs take " + row.getMeasuredWidth() + " of " + room[0]);
                            }
                        }
                    }
                } finally {
                    I18n.set(lang);
                }
            });
            scenario.onActivity(a -> ((View) Reach.field(a, "splitPickerOverlay")).setVisibility(View.GONE));
            assertEquals("every tab shows whole", "[]", outside.toString());
        }
    }

    private static LinearLayout tabs(MainActivity a) {
        return (LinearLayout) Reach.field(a, "splitPickerTabs");
    }

    /**
     * The keys on the globe's list of countries you explored each get a line of their own and are never broken
     * inside: as laid out in the panel's width, every line starts with a key.
     */
    @Test
    public void theGlobesKeysNeverBreakMidHint() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                ViewGroup panel = (ViewGroup) Reach.field(a, "exploredPanel");
                TextView keys = (TextView) panel.getChildAt(panel.getChildCount() - 1);
                int width = panel.getLayoutParams().width - panel.getPaddingLeft() - panel.getPaddingRight();
                keys.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                Layout l = keys.getLayout();
                // What each line should start with: every key of the hints, in order (or a remark's words).
                List<String> starts = new ArrayList<>();
                for (String text : MainActivity.exploredKeys()) {
                    for (String[] item : KeyHints.parse(text)) starts.add(item[0] != null ? item[0] : item[1]);
                }
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < l.getLineCount(); i++) {
                    String line = keys.getText().subSequence(l.getLineStart(i), l.getLineEnd(i)).toString().trim();
                    lines.append(i < starts.size() && line.startsWith(starts.get(i)) ? "key" : "broken: " + line).append("; ");
                }
                seen.set(lines.toString());
            });
            assertEquals("key; key; key; key; ", seen.get());
        }
    }
}
