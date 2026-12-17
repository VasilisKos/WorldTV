package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Words that say a thing once and read whole: the Change channel pop-up's title doesn't name the channel playing
 * (the options pop-up it opens from does, owner, 2026-12-16), its highlighted tab is named as on the main page, and
 * the Guide's note under its keys never breaks mid-sentence.
 */
@RunWith(AndroidJUnit4.class)
public class PopupWordsTest {
    /** Puts back what playing real channels changed (Recent, Stats, the last channel), once the activity has closed. */
    private Runnable putBack;

    @Before
    public void keepPlays() {
        putBack = Reach.keepPlays();
    }

    @After
    public void putBackPlays() {
        putBack.run();
    }


    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void changeChannelsTitleDoesntRepeatTheChannelsName() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            List<Channel> two = Reach.playFullScreen(scenario, 2);
            AtomicReference<String> title = new AtomicReference<>(), adding = new AtomicReference<>();
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "showSplitPicker", false);
                    title.set(((TextView) Reach.field(a, "splitPickerTitle")).getText().toString());
                    Reach.call(a, "hideSplitPicker");
                    Reach.call(a, "showSplitPicker", true); // Add stream opens the same pop-up
                    adding.set(((TextView) Reach.field(a, "splitPickerTitle")).getText().toString());
                    Reach.call(a, "hideSplitPicker");
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
            assertTrue("the pop-up should say what it is for: " + title.get(), title.get().contains("Change channel"));
            assertFalse("the title repeats the channel playing: " + title.get(), title.get().contains(two.get(0).name));
            // Adding a stream, it is titled as the options row that opens it, with that row's icon.
            String icon = null;
            for (String[] row : MainActivity.OPTION_ICONS) if (row[0].equals("Add stream")) icon = row[1];
            assertTrue("Add stream has no icon in the options", icon != null && !icon.isEmpty());
            assertTrue("adding a stream, the title should start with " + icon + ": " + adding.get(), adding.get().startsWith(icon));
            assertTrue("and say so: " + adding.get(), adding.get().contains("Add stream"));
        }
    }

    /**
     * The pop-up's tabs show only their icons unless open; the highlighted tab's name shows in the keys above them,
     * in place of the list's letter jumps, so the keys keep their lines.
     */
    @Test
    public void changeChannelsHighlightedTabShowsItsName() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.playFullScreen(scenario, 2);
            String groups = I18n.t("Groups");
            AtomicReference<String> onList = new AtomicReference<>(), onTab = new AtomicReference<>(), tabShows = new AtomicReference<>();
            AtomicReference<int[]> lines = new AtomicReference<>(new int[2]);
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "showSplitPicker", false);
                    // The open tab is Search & browse; Groups is closed, its icon alone.
                    ((ViewGroup) Reach.field(a, "splitPickerList")).requestFocus();
                });
                assertTrue("the pop-up's keys never laid out", Reach.waitFor(scenario, a -> keys(a).getLayout() != null && !keys(a).isLayoutRequested()));
                scenario.onActivity(a -> {
                    onList.set(keys(a).getText().toString());
                    lines.get()[0] = keys(a).getLineCount();
                    View tab = ((ViewGroup) Reach.field(a, "splitPickerTabs")).getChildAt(1);
                    tab.requestFocus();
                    tabShows.set(((TextView) tab).getText().toString());
                });
                assertTrue("the keys never changed for the tab", Reach.waitFor(scenario,
                        a -> !keys(a).getText().toString().equals(onList.get()) && keys(a).getLayout() != null && !keys(a).isLayoutRequested()));
                scenario.onActivity(a -> {
                    onTab.set(keys(a).getText().toString().replace('\u00A0', ' '));
                    lines.get()[1] = keys(a).getLineCount();
                    Reach.call(a, "hideSplitPicker");
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
            assertFalse("the closed tab should show its icon alone: " + tabShows.get(), tabShows.get().contains(groups));
            assertFalse("no tab is named while the list has the highlight: " + onList.get(), onList.get().replace('\u00A0', ' ').contains(groups));
            assertTrue("the highlighted tab's name should show: " + onTab.get(), onTab.get().contains(groups));
            assertEquals("the keys moved to another line count", lines.get()[0], lines.get()[1]);
        }
    }

    /**
     * Every pop-up opened from the options pop-up (and the same lists opened from Settings) starts its title with the
     * icon of the row that opens it, from the one table of option icons; one with no icon of its own takes its part's
     * (a caption setting, Closed captions'; Menu language, its Settings section's). Quality, Stream health and Menu
     * language used to have none.
     */
    @Test
    public void everyOptionsPopUpTitleStartsWithItsIcon() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            // A real channel with two streams or more whose stream comes in two qualities or more, so Quality and
            // Switch stream have choices to list.
            List<Channel> candidates = Reach.read(scenario, a -> Reach.channels(a, c -> c.sources.size() >= 2 && Reach.unblocked(c), 25));
            Channel ch = null;
            for (Channel c : candidates) {
                scenario.onActivity(a -> Reach.call(a, "play", java.util.Collections.singletonList(c), 0, true));
                if (Reach.waitFor(scenario, a -> {
                    Object levels = Reach.call(a, "videoTracks", Reach.field(Reach.call(a, "active"), "player"));
                    return ((java.util.Map<?, ?>) Reach.call(levels, "choices")).size() >= 2;
                }, 15_000)) {
                    ch = c;
                    break;
                }
            }
            assertTrue("none of " + candidates.size() + " channels with several streams played in several qualities", ch != null);
            try {
                String[][] opened = {
                        {"showQualityMenu", "Quality", "Quality"},
                        {"chooseStreamSource", "Switch stream", "Switch stream"},
                        {"chooseSleepTimer", "Sleep timer", "Sleep timer"},
                        {"showHealthMenu", "Stream health", "Stream health"},
                        {"chooseHealthCorner", "Stream health position", "Stream health position"},
                        {"showCaptionMenu", "Closed captions", "Closed captions"},
                };
                for (String[] o : opened) {
                    String title = Reach.read(scenario, a -> {
                        Reach.call(a, "showQuickMenu");
                        if (o[0].equals("showHealthMenu") || o[0].equals("showCaptionMenu")) Reach.call(a, o[0], 0);
                        else Reach.call(a, o[0]);
                        return ((TextView) Reach.field(a, "quickMenuTitle")).getText().toString();
                    });
                    assertStartsWithIcon(o[0], o[1], o[2], title);
                }
                // A caption setting, opened from Closed captions: no icon of its own, so Closed captions'.
                String size = Reach.read(scenario, a -> {
                    Reach.call(a, "showQuickMenu");
                    Reach.call(a, "showCaptionMenu", 0);
                    ((ViewGroup) Reach.field(a, "quickMenuRows")).getChildAt(1).performClick(); // Size
                    return ((TextView) Reach.field(a, "quickMenuTitle")).getText().toString();
                });
                assertStartsWithIcon("a caption setting", "Closed captions", "Size", size);
                scenario.onActivity(a -> Reach.call(a, "hideQuickMenu"));
            } finally {
                Reach.exitFullScreen(scenario);
                scenario.onActivity(a -> Reach.call(Reach.call(a, "active"), "release"));
            }

            // The same lists in Settings: Sleep timer as in the options; Menu language with its section's icon.
            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            String sleep = Reach.read(scenario, a -> {
                Reach.call(a, "showSleepTimerList", Reach.field(a, "settingsScroll"));
                String t = ((TextView) Reach.field(a, "listPickerTitle")).getText().toString();
                Reach.call(a, "hideListPicker");
                return t;
            });
            assertStartsWithIcon("Settings → Sleep timer", "Sleep timer", "Sleep timer", sleep);
            AtomicReference<View> row = new AtomicReference<>();
            scenario.onActivity(a -> {
                @SuppressWarnings("unchecked")
                List<ViewGroup> sections = (List<ViewGroup>) Reach.field(a, "settingsSections");
                for (int i = 0; i < sections.size() && row.get() == null; i++) {
                    row.set(settingsRow(sections.get(i), I18n.t("Menu language")));
                    if (row.get() != null) Reach.call(a, "selectSettingsSection", i);
                }
            });
            assertTrue("no Menu language row in Settings", row.get() != null);
            assertTrue("the Menu language row never showed", Reach.waitFor(scenario, a -> row.get().isShown() && row.get().getWidth() > 0));
            String language = Reach.read(scenario, a -> {
                assertTrue("the Menu language row can't take the highlight", row.get().requestFocus());
                // OK on it, as the remote's: its list opens.
                row.get().dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_CENTER));
                String t = ((TextView) Reach.field(a, "listPickerTitle")).getText().toString();
                Reach.call(a, "hideListPicker");
                return t;
            });
            String section = MainActivity.icon(MainActivity.SETTINGS_ICONS, "Language");
            assertTrue("Menu language's list should start with its section's icon " + section + ": " + language,
                    language.startsWith(section + "  ") && language.endsWith(I18n.t("Menu language")));
        }
    }

    /**
     * In a list of choices from the options pop-up (Quality, Audio track, Sleep timer, Stream health position, caption
     * size…), choosing the ticked one again changes nothing, so nothing is done: no track chosen again, no restyle.
     */
    @Test
    public void choosingTheTickedChoiceAgainDoesNothing() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.playFullScreen(scenario, 1);
            List<Integer> picked = new java.util.ArrayList<>();
            java.util.function.IntConsumer pick = picked::add;
            List<String> labels = java.util.Arrays.asList("One", "Two", "Three");
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "showQuickMenu");
                    Reach.call(a, "showQuickChoices", "Test", labels, 1, pick);
                    ((ViewGroup) Reach.field(a, "quickMenuRows")).getChildAt(1).performClick(); // the ticked one
                    Reach.call(a, "showQuickChoices", "Test", labels, 1, pick);
                    ((ViewGroup) Reach.field(a, "quickMenuRows")).getChildAt(2).performClick(); // another
                    Reach.call(a, "hideQuickMenu");
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
            assertEquals("only the other choice is acted on", java.util.Collections.singletonList(2), picked);
        }
    }

    /** The sleep timer is the exception: its ticked time chosen again starts the time left over, as Settings' list does. */
    @Test
    public void choosingTheRunningSleepTimeAgainStartsItOver() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            Reach.playFullScreen(scenario, 1);
            long[] shortened = {0}, after = {0};
            try {
                scenario.onActivity(a -> {
                    Reach.call(a, "setSleepTimer", 30);
                    // 10 minutes have gone by: 20 are left, and 30 min is still the ticked choice.
                    shortened[0] = (long) Reach.field(a, "sleepEndAt") - 10 * 60_000L;
                    Reach.set(a, "sleepEndAt", shortened[0]);
                    Reach.call(a, "showQuickMenu");
                    Reach.call(a, "chooseSleepTimer");
                    ViewGroup rows = (ViewGroup) Reach.field(a, "quickMenuRows");
                    View ticked = rows.getFocusedChild();
                    assertTrue("30 min should be the ticked, highlighted choice", ticked != null && holds(ticked, I18n.f("%d min", 30)));
                    ticked.performClick();
                    after[0] = (long) Reach.field(a, "sleepEndAt");
                    Reach.call(a, "hideQuickMenu");
                    Reach.call(a, "setSleepTimer", 0);
                });
            } finally {
                Reach.exitFullScreen(scenario);
            }
            assertTrue("choosing the running 30 min again should give 30 minutes again, not leave 20",
                    after[0] - shortened[0] > 9 * 60_000L);
        }
    }

    /** title starts with the options icon of iconOf, then names label. */
    private static void assertStartsWithIcon(String opener, String iconOf, String label, String title) {
        String icon = MainActivity.icon(MainActivity.OPTION_ICONS, iconOf);
        assertFalse(iconOf + " has no icon in the options", icon.equals("•"));
        assertTrue(opener + ": the title should start with " + icon + ": " + title, title.startsWith(icon + "  "));
        assertTrue(opener + ": and say what it is: " + title, title.endsWith(I18n.t(label)));
    }

    /** The Settings row whose title is title (a focusable row holding that text), or null. */
    private static View settingsRow(ViewGroup in, String title) {
        for (int i = 0; i < in.getChildCount(); i++) {
            View v = in.getChildAt(i);
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                if (g.isFocusable()) {
                    for (int k = 0; k < g.getChildCount(); k++) {
                        if (holds(g.getChildAt(k), title)) return g;
                    }
                }
                View found = settingsRow(g, title);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean holds(View v, String text) {
        if (v instanceof TextView) return text.contentEquals(((TextView) v).getText());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (holds(((ViewGroup) v).getChildAt(i), text)) return true;
        return false;
    }

    private static TextView keys(MainActivity a) {
        return (TextView) Reach.field(a, "splitPickerKeys");
    }

    @Test
    public void theGuidesNoteUnderItsKeysIsNeverBrokenMidSentence() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            scenario.onActivity(a -> Reach.call(a, "showGuide"));
            String note = MainActivity.guideNote();
            AtomicReference<int[]> lines = new AtomicReference<>();
            assertTrue("the Guide's hints never laid out", Reach.waitFor(scenario, a -> {
                LinearLayout page = (LinearLayout) Reach.field(a, "guidePage");
                TextView hint = (TextView) page.getChildAt(page.getChildCount() - 1);
                Layout layout = hint.getLayout();
                if (hint.getVisibility() != View.VISIBLE || layout == null || hint.getWidth() == 0) return false;
                String shown = hint.getText().toString().replace('\u00A0', ' ');
                int start = shown.indexOf(note);
                if (start < 0) return false;
                int end = start + note.length() - 1;
                lines.set(new int[]{layout.getLineForOffset(start), layout.getLineForOffset(end), layout.getLineCount()});
                return true;
            }));
            scenario.onActivity(a -> Reach.call(a, "hideGuide"));
            int[] l = lines.get();
            assertEquals("the note is broken across lines " + l[0] + " and " + l[1] + " of " + l[2], l[0], l[1]);
        }
    }
}
