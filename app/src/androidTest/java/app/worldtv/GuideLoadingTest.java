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

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The Guide with the real catalog and guides, while they load: the rows say so themselves, so no
 * pop-up does, there or after it, and each file that arrives doesn't build the filters again.
 */
@RunWith(AndroidJUnit4.class)
public class GuideLoadingTest {

    /**
     * Owner (2026-12-17): closing the Guide while its files are still being downloaded says nothing about it. The
     * files kept on the TV go first, so that real ones are on their way when it closes.
     */
    @Test
    public void closingTheGuideWhileItDownloadsShowsNoPopUp() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            List<String> said = new ArrayList<>();
            scenario.onActivity(a -> {
                for (File f : new File(a.getFilesDir(), "guide").listFiles()) if (!f.getName().startsWith("guides.txt")) f.delete();
                Object guide = Reach.field(a, "guide");
                Reach.call(guide, "clearSchedules");
                Reach.call(a, "fillGuide");
                assertTrue("no guide file is being downloaded", !((Collection<?>) Reach.field(guide, "pending")).isEmpty());
                Reach.call(a, "hideGuide");
            });
            long end = SystemClock.uptimeMillis() + 4_000; // the pop-up comes up after 0.4 s
            while (SystemClock.uptimeMillis() < end) {
                said.addAll(Reach.read(scenario, a -> {
                    View busy = (View) Reach.field(a, "busy");
                    List<String> now = new ArrayList<>(((Map<?, String>) Reach.field(busy, "jobs")).values());
                    if (busy.getVisibility() == View.VISIBLE) now.add("shown: " + ((TextView) Reach.field(busy, "label")).getText());
                    return now;
                }));
                SystemClock.sleep(30);
            }
            assertEquals("what the pop-up said", new LinkedHashSet<String>(), new LinkedHashSet<>(said));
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
     * Owner (2026-12-17): a program's description shows whole beside the preview, over several lines, without
     * scrolling. 260 characters is as long as they come in Pluto TV's guide (8,182 programs); a much longer one
     * ends in "…" after its last whole line.
     */
    @Test
    public void descriptionsShowWholeWithoutScrolling() {
        StringBuilder words = new StringBuilder();
        while (words.length() < 260) words.append("A family moves to the country, ");
        String real = words.substring(0, 260), thai = new String(new char[20]).replace("\0", "ครอบครัวย้ายไปอยู่ที่ ชนบท "), tooLong = real + real + real + real + real + real;
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            for (String text : new String[]{real, thai + thai, tooLong}) {
                scenario.onActivity(a -> {
                    ((TextView) Reach.field(a, "guideDescription")).setText(text);
                    Reach.call(a, "fitGuideDescription"); // as showGuideDetails does for each new one
                });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> {
                    TextView d = (TextView) Reach.field(a, "guideDescription");
                    android.text.Layout shown = d.getLayout();
                    int last = shown.getLineCount() - 1;
                    assertTrue("several lines, not " + (last + 1), last >= 1);
                    assertTrue("the last line is cut off", d.getPaddingTop() + shown.getLineBottom(last) <= d.getHeight());
                    assertEquals("left out with “…”, for " + text.length() + " characters", text != real, shown.getEllipsisCount(last) > 0);
                });
            }
        }
    }

    /**
     * Owner (2026-12-17): Discovery's and Destination America's descriptions seemed cut off. Every description in the
     * real guides of those channels in the Guide shows whole beside the preview, with no "…".
     */
    @Test
    public void discoveryDescriptionsShowWhole() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            assertAllWhole(scenario, discoveryDescriptions(scenario), "guideDescription", true);
        }
    }

    /** The same descriptions in the full-screen info, under the program's name, whole too. */
    @Test
    public void discoveryDescriptionsShowWholeInFullScreen() {
        Runnable plays = Reach.keepPlays();
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            List<String> descriptions = discoveryDescriptions(scenario);
            scenario.onActivity(a -> Reach.call(a, "hideGuide"));
            Reach.playFullScreen(scenario, 1);
            scenario.onActivity(a -> {
                ((View) Reach.field(a, "infoBar")).setVisibility(View.VISIBLE);
                ((View) Reach.field(a, "infoDescription")).setVisibility(View.VISIBLE);
            });
            assertAllWhole(scenario, descriptions, "infoDescription", false);
            Reach.exitFullScreen(scenario);
        } finally {
            plays.run();
        }
    }

    /** The 40 longest descriptions in the real guides of the Guide's Discovery and Destination America channels. */
    private static List<String> discoveryDescriptions(ActivityScenario<MainActivity> scenario) {
        List<Object> refs = Reach.read(scenario, a -> {
            List<Object> out = new ArrayList<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) Reach.field(a, "guideRefs")).entrySet()) {
                String name = ((Channel) e.getKey()).name.toLowerCase(java.util.Locale.ROOT);
                if (name.contains("discovery") || name.contains("destination america")) out.add(e.getValue());
            }
            return out;
        });
        assertTrue("no Discovery channel with a guide", !refs.isEmpty());
        assertTrue("their guides never loaded", Reach.waitFor(scenario, a -> {
            Object guide = Reach.field(a, "guide");
            for (Object r : refs) if (Reach.call(guide, "programs", r, (Runnable) () -> { }) == null) return false;
            return true;
        }, 60_000));
        java.util.Set<String> longest = new java.util.TreeSet<>((x, y) -> y.length() != x.length() ? y.length() - x.length() : x.compareTo(y));
        scenario.onActivity(a -> {
            Object guide = Reach.field(a, "guide");
            for (Object r : refs) {
                for (Guide.Program p : (Guide.Program[]) Reach.call(guide, "programs", r, (Runnable) () -> { })) {
                    if (!p.description.isEmpty()) longest.add(p.description);
                }
            }
        });
        assertTrue("no program has a description", !longest.isEmpty());
        List<String> out = new ArrayList<>(longest);
        return out.subList(0, Math.min(40, out.size()));
    }

    /** Each text, put in the view as the app does, shows whole: no "…" and no line cut by the view's edge. */
    private static void assertAllWhole(ActivityScenario<MainActivity> scenario, List<String> texts, String view, boolean guide) {
        List<String> cut = new ArrayList<>();
        for (String text : texts) {
            scenario.onActivity(a -> {
                ((TextView) Reach.field(a, view)).setText(text);
                if (guide) Reach.call(a, "fitGuideDescription"); // as showGuideDetails does for each new one
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(a -> {
                TextView d = (TextView) Reach.field(a, view);
                android.text.Layout shown = d.getLayout();
                int last = shown.getLineCount() - 1;
                if (shown.getEllipsisCount(last) > 0 || d.getPaddingTop() + shown.getLineBottom(last) > d.getHeight()) {
                    cut.add(text.length() + ": " + text);
                }
            });
        }
        assertTrue(view + " cut off " + cut.size() + " of " + texts.size() + " (longest " + texts.get(0).length() + "): " + cut, cut.isEmpty());
    }

    /**
     * Owner (2026-12-17): the Guide's preview is the browse screen's size and in the same
     * place, 16:9, with nothing but text beside it (no progress bar: the rows show how far along), and the list under it shows one more channel than it did (four), every row whole.
     */
    @Test
    public void thePreviewIsWhereTheBrowseScreensIsAndFiveRowsShowWhole() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            AtomicReference<String> sizes = new AtomicReference<>(), bars = new AtomicReference<>();
            AtomicReference<Integer> rows = new AtomicReference<>();
            scenario.onActivity(a -> {
                View slot = (View) Reach.field(a, "guideSlot"), browse = (View) Reach.field(a, "previewSlot");
                int[] at = new int[2], browseAt = new int[2];
                slot.getLocationOnScreen(at);
                browse.getLocationOnScreen(browseAt);
                sizes.set(slot.getWidth() + "x" + slot.getHeight() + " at " + at[0] + "," + at[1]
                        + " / " + browse.getWidth() + "x" + browse.getHeight() + " at " + browseAt[0] + "," + browseAt[1]);
                ListView list = (ListView) Reach.field(a, "guideList");
                int whole = 0;
                for (int i = 0; i < list.getChildCount(); i++) {
                    View row = list.getChildAt(i);
                    if (row.getTop() >= 0 && row.getBottom() <= list.getHeight() && row.getHeight() > 0) whole++;
                }
                rows.set(whole);
                List<View> plain = new ArrayList<>();
                collectPlainViews((View) slot.getParent(), slot, plain);
                bars.set(plain.size() + " " + plain);
            });
            String[] both = sizes.get().split(" / ");
            assertEquals("the Guide's preview / the browse screen's", both[1], both[0]);
            String[] wh = both[0].split(" at ")[0].split("x");
            assertEquals("the preview should stay 16:9: " + both[0], Integer.parseInt(wh[0]) * 9 / 16f, Integer.parseInt(wh[1]), 2);
            assertTrue("nothing but text should sit beside the preview: " + bars.get(), bars.get().startsWith("0 "));
            assertEquals("whole channel rows under the preview", 5, rows.get().intValue());
        }
    }

    /** The line for now stays under the times over the Guide: shortly after a half hour it would go through one. */
    @Test
    public void theLineForNowDoesntCrossTheTimes() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                GuideTimeline times = new GuideTimeline(a, true, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT));
                float dp = a.getResources().getDisplayMetrics().density;
                int w = (int) (640 * dp), h = ((View) Reach.field(a, "guideTimes")).getLayoutParams().height;
                assertTrue("the times' height: " + h, h > 0);
                times.layout(0, 0, w, h);
                long from = 1_700_000_000_000L;
                times.times(from, from + 5 * 60_000, from); // five minutes on: in the middle of the first time
                android.graphics.Bitmap drawn = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
                times.draw(new android.graphics.Canvas(drawn));
                int x = w * 5 / 120, words = 0, line = -1;
                for (int y = 0; y < h; y++) {
                    if (line < 0 && drawn.getPixel(x, y) == Palette.ACCENT) line = y;
                    for (int i = 0; i < 40 * dp; i++) {
                        int c = drawn.getPixel(i, y);
                        if (c >>> 24 > 0x80 && Math.abs(i - x) > 2 * dp && (c & 0xFF) < 0xE0) words = y;
                    }
                }
                assertTrue("the line is there", line >= 0);
                assertTrue("the time's words end at " + words + ", the line starts at " + line, words > 0 && line > words);
            });
        }
    }

    /** The keys at the bottom take the Guide's rows no room in any language: three lines at most, with which five show. */
    @Test
    public void theKeysLeaveRoomForFiveRowsInEveryLanguage() {
        try (ActivityScenario<MainActivity> scenario = openGuide()) {
            scenario.onActivity(a -> {
                TextView keys = (TextView) Reach.field(a, "guideKeys");
                StringBuilder tall = new StringBuilder();
                int most = 3;
                try {
                    for (String lang : I18n.CODES) {
                        if (lang.equals("auto")) continue;
                        I18n.set(lang);
                        Reach.call(a, "showGuideKeys", (Object) null);
                        keys.setMinHeight(0);
                        keys.measure(View.MeasureSpec.makeMeasureSpec(keys.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
                        int lines = keys.getLineCount();
                        if (lines > most) {
                            tall.append(lang).append(' ').append(lines).append(": ");
                            for (int i = 0; i < lines; i++) tall.append((int) keys.getLayout().getLineWidth(i)).append(' ');
                            tall.append("of ").append(keys.getWidth()).append("; ");
                        }
                    }
                } finally {
                    I18n.set("en");
                }
                assertEquals("languages whose keys take more than " + most + " lines", "", tall.toString());
            });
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

    /** TV, with the catalog read, the Guide open and its files checked. */
    private static ActivityScenario<MainActivity> openGuide() {
        ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
        try {
            Reach.tv(scenario);
            Reach.openGuide(scenario);
            return scenario;
        } catch (Throwable failed) {
            scenario.close(); // the test's try-with-resources never gets it
            throw failed;
        }
    }

    private static LinearLayout filters(MainActivity a) {
        return (LinearLayout) Reach.field(a, "guideFilters");
    }
}
