package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Nothing on screen is written or drawn again for nothing (owner, 2026-12-16): long titles scroll a few times and
 * then rest, hidden titles don't scroll at all, zapping in full screen writes the info once and keeps its badges,
 * a page over the browse screen hides it, a list bound again with the same channels writes nothing,
 * and styled text built again the same is the same.
 */
@RunWith(AndroidJUnit4.class)
public class UiWritesTest {
    private static final String TAG = "UiWritesTest";

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** Holds one title and notes each time it asks to be drawn again: how a scrolling title moves on. */
    private static final class Watch extends FrameLayout {
        final List<Long> redraws = new ArrayList<>();
        View watched;

        Watch(Context c) {
            super(c);
        }

        @Override
        public void onDescendantInvalidated(View child, View target) {
            super.onDescendantInvalidated(child, target);
            if (target == watched) {
                synchronized (redraws) {
                    redraws.add(SystemClock.uptimeMillis());
                }
            }
        }

        int count() {
            synchronized (redraws) {
                return redraws.size();
            }
        }

        List<Long> copy() {
            synchronized (redraws) {
                return new ArrayList<>(redraws);
            }
        }

        void clear() {
            synchronized (redraws) {
                redraws.clear();
            }
        }
    }

    /**
     * A title made by the app's own marquee(), a little too long for its 80 dp, in a Watch on the screen. Short,
     * so each scroll takes a few seconds.
     */
    private static Watch title(ActivityScenario<MainActivity> scenario, boolean always) {
        Watch[] w = {null};
        scenario.onActivity(a -> {
            float dp = a.getResources().getDisplayMetrics().density;
            int width = Math.round(80 * dp);
            TextView t = new ArrowText(a);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            Reach.call(a, "marquee", t, always);
            Paint p = t.getPaint();
            StringBuilder s = new StringBuilder("Channel ");
            while (p.measureText(s.toString()) < width * 1.15f) s.append('x');
            t.setText(s);
            Watch watch = new Watch(a);
            watch.watched = t;
            watch.addView(t, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((FrameLayout) Reach.field(a, "root")).addView(watch, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT));
            w[0] = watch;
        });
        assertTrue("hardware drawing is needed to see a title ask to be drawn", Reach.waitUntil(() -> Reach.onMain(w[0]::isHardwareAccelerated), 2_000));
        return w[0];
    }

    private static void remove(ActivityScenario<MainActivity> scenario, Watch w) {
        scenario.onActivity(a -> ((ViewGroup) w.getParent()).removeView(w));
    }

    /** Waits until the title has been still for quietMs (after it moved at all), up to ms. @return whether it came to rest */
    private static boolean waitForRest(Watch w, long quietMs, long ms) {
        return Reach.waitForQuiet(() -> w.count() == 0 ? null : w.count(), quietMs, ms) != null;
    }

    /** Runs of redraws with less than gapMs between them, counting only the runs of at least min redraws (a scroll). */
    private static int scrolls(List<Long> redraws, long gapMs, int min) {
        int runs = 0, inRun = 0;
        long last = Long.MIN_VALUE;
        for (long t : redraws) {
            if (last != Long.MIN_VALUE && t - last >= gapMs) {
                if (inRun >= min) runs++;
                inRun = 0;
            }
            inRun++;
            last = t;
        }
        if (inRun >= min) runs++;
        return runs;
    }

    @Test
    public void aHighlightedLongTitleScrollsThreeTimesThenRestsUntilItIsHighlightedAgain() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Watch w = title(scenario, false);
            try {
                SystemClock.sleep(500);
                assertEquals("a title that isn't highlighted shouldn't scroll", 0, scrolls(w.copy(), 800, 10));
                scenario.onActivity(a -> w.setSelected(true)); // as focus selects a row, and so its title
                assertTrue("the highlighted title never came to rest: it scrolls on and on", waitForRest(w, 3000, 90_000));
                int scrolls = scrolls(w.copy(), 800, 10);
                Log.i(TAG, w.count() + " redraws in " + scrolls + " scrolls");
                assertEquals("a long title scrolls by three times (owner, 2026-12-16), then rests", 3, scrolls);

                // Highlighted again, it starts over.
                w.clear();
                scenario.onActivity(a -> {
                    w.setSelected(false);
                    w.setSelected(true);
                });
                SystemClock.sleep(5000);
                assertTrue("highlighted again, the title should scroll again", scrolls(w.copy(), 800, 10) >= 1);
            } finally {
                remove(scenario, w);
            }
        }
    }

    @Test
    public void anAlwaysScrollingTitleStopsWhileHiddenAndStartsOverWithANewTitleOrWhenShown() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // The info bar's titles scroll only while it is up.
            scenario.onActivity(a -> {
                TextView name = (TextView) Reach.field(a, "infoName");
                Reach.call(a, "setInfoVisible", true);
                assertTrue("the info bar's name should scroll while it shows", name.isSelected());
                Reach.call(a, "setInfoVisible", false);
                assertFalse("the info bar's name shouldn't scroll while it is hidden", name.isSelected());
            });

            Watch w = title(scenario, true);
            try {
                SystemClock.sleep(5000);
                assertTrue("an always-scrolling title should scroll by itself", scrolls(w.copy(), 800, 10) >= 1);
                // Hidden, it stops: it is no longer selected, which is what keeps a marquee going. (Its requests to be
                // drawn can't show this: a view that isn't drawn again asks only once.)
                TextView shown = (TextView) w.watched;
                scenario.onActivity(a -> {
                    assertTrue(shown.isSelected());
                    w.setVisibility(View.GONE);
                    assertFalse("a hidden title goes on scrolling", shown.isSelected());
                    w.setVisibility(View.VISIBLE);
                    assertTrue("shown again, the title should scroll again", shown.isSelected());
                    w.setVisibility(View.GONE);
                });
                SystemClock.sleep(500);
                w.clear();
                scenario.onActivity(a -> w.setVisibility(View.VISIBLE));
                SystemClock.sleep(5000);
                assertTrue("shown again, the title should scroll again", scrolls(w.copy(), 800, 10) >= 1);

                // At rest after its scrolls: the same title again leaves it be, a new one scrolls.
                assertTrue("the title never came to rest", waitForRest(w, 3000, 90_000));
                TextView t = (TextView) w.watched;
                w.clear();
                scenario.onActivity(a -> UiWrites.setIfChanged(t, t.getText().toString()));
                SystemClock.sleep(3000);
                assertEquals("the same title again shouldn't start it over", 0, scrolls(w.copy(), 800, 10));
                scenario.onActivity(a -> UiWrites.setIfChanged(t, t.getText() + "y"));
                SystemClock.sleep(5000);
                assertTrue("a new title should scroll", scrolls(w.copy(), 800, 10) >= 1);
            } finally {
                remove(scenario, w);
            }
        }
    }

    /**
     * Counts the times a text is set, with a filter that changes nothing (setText runs every TextView's filters). A
     * TextWatcher wouldn't do: it makes the view keep its text as an Editable, with spans of its own.
     */
    private static AtomicInteger countWrites(TextView t, List<Runnable> undo) {
        AtomicInteger n = new AtomicInteger();
        InputFilter[] before = t.getFilters();
        InputFilter[] counting = java.util.Arrays.copyOf(before, before.length + 1);
        counting[before.length] = (source, start, end, dest, dstart, dend) -> {
            n.incrementAndGet();
            return null;
        };
        t.setFilters(counting);
        undo.add(() -> t.setFilters(before));
        return n;
    }

    /** The framework's spans (the health tile's colours and bold) count as the same only with the same settings. */
    @Test
    public void frameworkSpansAreTheSameOnlyWithTheSameSettings() {
        assertTrue(UiWrites.same(styled(new ForegroundColorSpan(Color.RED)), styled(new ForegroundColorSpan(Color.RED))));
        assertFalse(UiWrites.same(styled(new ForegroundColorSpan(Color.RED)), styled(new ForegroundColorSpan(Color.GREEN))));
        assertTrue(UiWrites.same(styled(new StyleSpan(Typeface.BOLD)), styled(new StyleSpan(Typeface.BOLD))));
        assertFalse(UiWrites.same(styled(new StyleSpan(Typeface.BOLD)), styled(new StyleSpan(Typeface.ITALIC))));
        assertFalse(UiWrites.same(styled(new StyleSpan(Typeface.BOLD)), styled(new ForegroundColorSpan(Color.RED))));
    }

    private static CharSequence styled(Object span) {
        SpannableString s = new SpannableString("● Good  ·  Buffer 12 s");
        s.setSpan(span, 0, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    @Test
    public void zappingInFullScreenWritesTheInfoOnceAndKeepsItsBadges() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<Channel> three = Reach.playFullScreen(scenario, 3);
            assertTrue("full screen didn't open with its info", Reach.waitFor(scenario, a -> ((View) Reach.field(a, "infoBar")).isShown()));
            try {
                scenario.onActivity(a -> {
                    LinearLayout badges = (LinearLayout) Reach.field(a, "infoBadges");
                    List<View> before = new ArrayList<>();
                    for (int i = 0; i < badges.getChildCount(); i++) before.add(badges.getChildAt(i));
                    assertFalse("the info should show the stream's badges", before.isEmpty());
                    List<Runnable> undo = new ArrayList<>();
                    TextView name = (TextView) Reach.field(a, "infoName");
                    AtomicInteger writes = countWrites(name, undo);
                    try {
                        Reach.call(Reach.call(a, "active"), "zap", 1);
                    } finally {
                        for (Runnable r : undo) r.run();
                    }
                    assertTrue("didn't zap to " + three.get(1).name + ": " + name.getText(), name.getText().toString().contains(three.get(1).name));
                    assertEquals("the name was written more than once for one zap", 1, writes.get());
                    for (int i = 0; i < before.size(); i++) {
                        assertSame("badge " + i + " was made anew instead of kept", before.get(i), badges.getChildAt(i));
                    }
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
        }
    }

    @Test
    public void aPageOverTheBrowseScreenHidesItAndClosingBringsItAndTheHighlightBack() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> Reach.call(a, "focusLeft"));
            SystemClock.sleep(500);
            scenario.onActivity(a -> {
                View browse = (View) Reach.field(a, "browse");
                ListView menu = Reach.leftMenu(a);
                assertSame("the menu should have the highlight to start with", menu, a.getCurrentFocus());
                int row = menu.getSelectedItemPosition();
                assertEquals(View.VISIBLE, browse.getVisibility());

                Reach.call(a, "showSettings");
                assertEquals("the browse screen under Settings is still drawn", View.INVISIBLE, browse.getVisibility());
                assertTrue("Settings should have the highlight", ((View) Reach.field(a, "settingsOverlay")).hasFocus());
                Reach.call(a, "hideSettings");
                assertEquals("closing Settings should bring the browse screen back", View.VISIBLE, browse.getVisibility());
                assertSame("closing Settings should bring the highlight back to the menu", menu, a.getCurrentFocus());
                assertEquals("on the same row", row, menu.getSelectedItemPosition());

                // A long list to choose from takes the whole page; a few choices are a pop-up over the screen.
                List<String[]> many = new ArrayList<>(), few = new ArrayList<>();
                for (int i = 0; i < 30; i++) many.add(new String[]{String.valueOf(i), "Choice " + i, "Choice " + i});
                for (int i = 0; i < 3; i++) few.add(new String[]{String.valueOf(i), "Choice " + i, "Choice " + i});
                java.util.function.Consumer<String> pick = v -> { };
                Reach.call(a, "showListPicker", "Long list", many, 0, "0", pick, menu);
                assertEquals("the browse screen under a whole-page list is still drawn", View.INVISIBLE, browse.getVisibility());
                Reach.call(a, "hideListPicker");
                assertEquals(View.VISIBLE, browse.getVisibility());
                assertSame("closing the list should bring the highlight back", menu, a.getCurrentFocus());
                Reach.call(a, "showListPicker", "Short list", few, 0, "0", pick, menu);
                assertEquals("a pop-up leaves the screen under it in view", View.VISIBLE, browse.getVisibility());
                Reach.call(a, "hideListPicker");
                assertSame(menu, a.getCurrentFocus());
            });
        }
    }

    @Test
    public void channelRowsBoundAgainWithTheSameChannelsWriteAndDrawNothing() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 20));
            Reach.focusTopChannel(scenario);
            // Real logos, loaded from the internet: some rows have theirs by now.
            assertTrue("no channel logo loaded", Reach.waitFor(scenario, a -> !logos(a).isEmpty()));
            SystemClock.sleep(1500);
            List<Runnable> undo = new ArrayList<>();
            AtomicInteger writes = new AtomicInteger();
            Map<Integer, Drawable> logos = new HashMap<>();
            scenario.onActivity(a -> {
                logos.putAll(logos(a));
                for (Object h : Reach.channelHolders(a).values()) {
                    for (String f : new String[]{"number", "name", "meta", "star"}) {
                        AtomicInteger n = countWrites((TextView) Reach.field(h, f), undo);
                        undo.add(() -> writes.addAndGet(n.get()));
                    }
                }
                ((android.widget.BaseAdapter) Reach.field(a, "channelAdapter")).notifyDataSetChanged();
            });
            SystemClock.sleep(1000); // laid out again
            scenario.onActivity(a -> {
                for (Runnable r : undo) r.run();
                assertTrue("the list was never bound again", Reach.channelList(a).getChildCount() > 0);
                assertEquals("rows bound again with the same channels had their texts written", 0, writes.get());
                Map<Integer, Drawable> after = logos(a);
                for (Map.Entry<Integer, Drawable> e : logos.entrySet()) {
                    assertNotNull("row " + e.getKey() + " lost its logo", after.get(e.getKey()));
                    assertSame("row " + e.getKey() + "'s logo was set again", e.getValue(), after.get(e.getKey()));
                }
            });
        }
    }

    /**
     * The screen's own background is painted only where it can show: not under one stream in full screen, whose box
     * covers it; in multi-view, for the gaps its grid leaves; and on the browse screen again after.
     */
    @Test
    public void theScreensBackgroundIsPaintedOnlyWhereItShows() {
        Runnable recents = Reach.keep(Reach.prefs("worldtv"), "recents");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<Channel> two = Reach.playFullScreen(scenario, 2);
            try {
                assertTrue("one stream in full screen covers the screen: its background was still painted",
                        Reach.waitFor(scenario, a -> rootBackground(a) == null, 5_000));
                scenario.onActivity(a -> Reach.call(a, "addMultiViewStream", two, 1));
                assertTrue("multi-view didn't start", Reach.waitFor(scenario, a -> (int) Reach.field(a, "splitCount") == 2));
                scenario.onActivity(a -> {
                    assertNotNull("multi-view's gaps should show the screen's background", rootBackground(a));
                    Reach.call(a, "exitSplitScreen", true);
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
            assertTrue("back on the browse screen, its background should be painted again", Reach.waitFor(scenario,
                    a -> !(boolean) Reach.field(a, "fullscreen") && rootBackground(a) != null, 5_000));
        } finally {
            recents.run();
        }
    }

    private static Drawable rootBackground(MainActivity a) {
        return ((View) Reach.field(a, "root")).getBackground();
    }

    /**
     * The radio stage is opaque: while it shows, the pane under it draws nothing of its own (its black, its cover,
     * its logo); once it goes, the pane has them back. A real station from the directory.
     */
    @Test
    public void theRadioStageLeavesOutThePaneUnderItAndGivesItBack() {
        Runnable recents = Reach.keep(Reach.prefs("worldtv"), "recents");
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.call(a, "switchMode", true));
            try {
                assertTrue("the radio stations never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 0));
                // A station that fails moves on to the next (and leaves the stage meanwhile): looked at while it shows.
                scenario.onActivity(a -> Reach.call(a, "play", Reach.field(a, "shown"), 0, true));
                AtomicReference<String> staged = new AtomicReference<>();
                try {
                    assertTrue("the radio stage never showed", Reach.waitFor(scenario, a -> {
                        View stage = (View) Reach.field(a, "radioStage");
                        if (stage == null || stage.getVisibility() != View.VISIBLE) return false;
                        staged.set(paneDraws(Reach.call(a, "active")));
                        return true;
                    }));
                } finally {
                    Reach.exitFullScreen(scenario);
                }
                assertEquals("under the stage", "box background none, cover alpha 0.0, logo alpha 0.0", staged.get());
                AtomicReference<String> after = new AtomicReference<>();
                scenario.onActivity(a -> after.set(paneDraws(Reach.call(a, "active"))));
                assertEquals("after the stage", "box background its black, cover alpha 1.0, logo alpha 1.0", after.get());
            } finally {
                scenario.onActivity(a -> Reach.call(a, "switchMode", false));
            }
        } finally {
            recents.run();
        }
    }

    /** What of its own a pane draws: its box's background, its cover's and its logo's alpha. */
    private static String paneDraws(Object pane) {
        Drawable box = ((View) Reach.field(pane, "box")).getBackground();
        return "box background " + (box == null ? "none" : box == Reach.field(pane, "black") ? "its black" : String.valueOf(box))
                + ", cover alpha " + ((View) Reach.field(pane, "cover")).getAlpha()
                + ", logo alpha " + ((View) Reach.field(pane, "logo")).getAlpha();
    }

    /** The logos showing in the channel list, by position. */
    private static Map<Integer, Drawable> logos(MainActivity a) {
        Map<Integer, Drawable> out = new HashMap<>();
        for (Map.Entry<Integer, Object> row : Reach.channelHolders(a).entrySet()) {
            Drawable d = ((ImageView) Reach.field(row.getValue(), "logo")).getDrawable();
            if (d instanceof BitmapDrawable) out.put(row.getKey(), d);
        }
        return out;
    }
}
