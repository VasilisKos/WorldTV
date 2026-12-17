package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The Guide with the real catalog and guides, while they load: the rows say so themselves, so the
 * "Updating the guide…" pop-up stays off them, and each file that arrives doesn't build the filters again.
 */
@RunWith(AndroidJUnit4.class)
public class GuideLoadingTest {

    /**
     * Checked in one go on the UI thread: real downloads that end meanwhile would hide the note, rightly,
     * as they report there, so nothing may come in between.
     */
    @Test
    public void theUpdatingNoteStaysOffTheGuideAndComesBackAfterIt() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<String> onGuide = new AtomicReference<>(), after = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "guideUpdating", true); // a download starts
                    onGuide.set(note(a));
                    Reach.call(a, "hideGuide"); // still downloading
                    after.set(note(a));
                });
                assertEquals("the pop-up covered the Guide's rows", "hidden", onGuide.get());
                assertEquals("closing the Guide should show what is still being updated", "shown", after.get());
            } finally {
                scenario.onActivity(a -> Reach.call(a, "guideUpdating", false));
            }
        }
    }

    @Test
    public void anArrivingGuideKeepsTheFiltersButANewFilterRebuildsThem() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<View> first = new AtomicReference<>(), after = new AtomicReference<>();
            scenario.onActivity(a -> {
                first.set(filters(a).getChildAt(0));
                Reach.call(a, "fillGuide"); // what each arriving file does
                after.set(filters(a).getChildAt(0));
            });
            assertSame("the filters were built again for a guide file", first.get(), after.get());

            AtomicReference<String> country = new AtomicReference<>(), category = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    country.set((String) Reach.field(a, "guideCountry"));
                    category.set((String) Reach.field(a, "guideCategory"));
                    Reach.call(a, "setGuideFilters", "US".equals(country.get()) ? "GB" : "US", category.get());
                    Reach.call(a, "listGuide");
                    after.set(filters(a).getChildAt(0));
                });
                assertNotSame("a new country should show on its filter", first.get(), after.get());
            } finally {
                scenario.onActivity(a -> {
                    Reach.call(a, "setGuideFilters", country.get(), category.get());
                    Reach.call(a, "hideGuide");
                });
            }
        }
    }

    /**
     * Each guide file that arrives fills the Guide again. The rows' channel names and details scroll when they
     * are too long, and setting the same text again starts that over: it must be left as it is.
     */
    @Test
    public void anArrivingGuideLeavesTheRowsScrollingTextAlone() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            List<String> setAgain = new ArrayList<>();
            List<TextView> watched = new ArrayList<>();
            TextWatcher watcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { setAgain.add(s.toString()); }
                @Override public void afterTextChanged(Editable s) { }
            };
            try {
                scenario.onActivity(a -> {
                    rowTexts(a, watched);
                    for (TextView t : watched) t.addTextChangedListener(watcher);
                    Reach.call(a, "fillGuide"); // what each arriving file does
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync(); // the rows are bound again
                scenario.onActivity(a -> {
                    List<TextView> now = new ArrayList<>();
                    rowTexts(a, now);
                    assertEquals("the same rows should still be on screen", watched, now);
                });
                assertTrue("no rows to look at", watched.size() >= 4);
                assertEquals("rows whose text was set again", new ArrayList<String>(), setAgain);
            } finally {
                scenario.onActivity(a -> {
                    for (TextView t : watched) t.removeTextChangedListener(watcher);
                    Reach.call(a, "hideGuide");
                });
            }
        }
    }

    /** The channel name and details of every row on screen. */
    private static void rowTexts(MainActivity a, List<TextView> out) {
        ListView list = (ListView) Reach.field(a, "guideList");
        for (int i = 0; i < list.getChildCount(); i++) {
            Object h = list.getChildAt(i).getTag();
            out.add((TextView) Reach.field(h, "name"));
            out.add((TextView) Reach.field(h, "meta"));
        }
    }

    /**
     * Owner (2026-12-16): a bigger preview picture, large enough that one channel row drops off the list compared
     * with the old 108 dp one, and no progress bar beside it (the rows show how far along).
     */
    @Test
    public void thePreviewIsBiggerAndHasNoProgressBarBesideIt() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<String> size = new AtomicReference<>(), bars = new AtomicReference<>(), rows = new AtomicReference<>();
            scenario.onActivity(a -> {
                View slot = (View) Reach.field(a, "guideSlot");
                float dp = a.getResources().getDisplayMetrics().density;
                // Whole rows the list shows now, and would show with the old preview's height given back to it.
                ListView list = (ListView) Reach.field(a, "guideList");
                View row = list.getChildAt(0);
                int step = row.getHeight() + list.getDividerHeight();
                int now = list.getHeight() / step, before = (list.getHeight() + slot.getHeight() - Math.round(108 * dp)) / step;
                rows.set(before + " -> " + now);
                size.set(Math.round(slot.getWidth() / dp) + "x" + Math.round(slot.getHeight() / dp));
                List<View> plain = new ArrayList<>();
                collectPlainViews((View) slot.getParent(), slot, plain);
                bars.set(plain.size() + " " + plain);
            });
            String[] wh = size.get().split("x");
            int w = Integer.parseInt(wh[0]), h = Integer.parseInt(wh[1]);
            assertTrue("the preview should be bigger than the old 192x108 dp: " + size.get(), w >= 240);
            assertEquals("the preview should stay 16:9: " + size.get(), w * 9 / 16f, h, 2);
            assertTrue("nothing but text should sit beside the preview: " + bars.get(), bars.get().startsWith("0 "));
            String[] r = rows.get().split(" -> ");
            assertEquals("one channel row should drop off the list: " + rows.get(), 1, Integer.parseInt(r[0]) - Integer.parseInt(r[1]));
        }
    }

    /** Owner (2026-12-16): no Guide row is cut off at the bottom (or top), at the start or after moving down. */
    @Test
    public void everyGuideRowShowsWhole() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            scenario.onActivity(a -> guide(a).requestFocus());
            SystemClock.sleep(500);
            assertEquals("", cutRows(scenario));
            for (int i = 0; i < 20; i++) InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            SystemClock.sleep(500);
            AtomicReference<Integer> at = new AtomicReference<>();
            scenario.onActivity(a -> at.set(guide(a).getSelectedItemPosition()));
            assertEquals("each ▼ should move one row", 20, at.get().intValue());
            assertEquals("", cutRows(scenario));
            for (int i = 0; i < 3; i++) InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
            SystemClock.sleep(300);
            assertEquals("", cutRows(scenario));
            // Jumping by letter lands on whole rows too.
            Reach.hold(scenario, KeyEvent.KEYCODE_DPAD_DOWN, 1500, GuideLoadingTest::guide);
            SystemClock.sleep(300);
            assertEquals("", cutRows(scenario));
        }
    }

    /** The rows only partly on screen, as "row: top..bottom of height". */
    private static String cutRows(ActivityScenario<MainActivity> scenario) {
        AtomicReference<String> cut = new AtomicReference<>();
        scenario.onActivity(a -> {
            ListView list = guide(a);
            StringBuilder b = new StringBuilder();
            if (list.getChildCount() < 3) b.append("only ").append(list.getChildCount()).append(" rows");
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                if (row.getTop() < 0 || row.getBottom() > list.getHeight()) {
                    b.append(list.getFirstVisiblePosition() + i).append(": ").append(row.getTop()).append("..")
                            .append(row.getBottom()).append(" of ").append(list.getHeight()).append("; ");
                }
            }
            cut.set(b.toString());
        });
        return cut.get();
    }

    private static ListView guide(MainActivity a) {
        return (ListView) Reach.field(a, "guideList");
    }

    /** Views that are neither text nor a group of views (a bar), other than the preview's own slot. */
    private static void collectPlainViews(View v, View slot, List<View> out) {
        if (v == slot || v instanceof TextView) return;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectPlainViews(g.getChildAt(i), slot, out);
        } else if (v.getVisibility() == View.VISIBLE) {
            out.add(v);
        }
    }

    /** TV, with the catalog read, the Guide open and its first files checked. */
    private static ActivityScenario<MainActivity> openGuide() {
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        Reach.tv(scenario);
        scenario.onActivity(a -> Reach.call(a, "showGuide"));
        assertTrue("the Guide never filled", Reach.waitFor(scenario,
                a -> filters(a).getChildCount() > 0 && !(boolean) Reach.field(a, "checkingGuides"), 120_000));
        return scenario;
    }

    private static LinearLayout filters(MainActivity a) {
        return (LinearLayout) Reach.field(a, "guideFilters");
    }

    /** Whether the "Updating the guide…" pop-up is asked for (it fades in and out on its own). */
    @SuppressWarnings("unchecked")
    private static String note(MainActivity a) {
        Map<String, String> jobs = (Map<String, String>) Reach.field(Reach.field(a, "busy"), "jobs");
        return jobs.containsKey("guide") ? "shown" : "hidden";
    }
}
