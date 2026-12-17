package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * WorldTV looks like one app: the same kind of text, row, panel and field looks the same on every screen. Each
 * check measures the views the app really built, so a screen that drifts from the others fails here.
 */
@RunWith(AndroidJUnit4.class)
public class CohesiveLookTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** The title of a card row: the first text of the column at its left. */
    private static TextView rowTitle(View row) {
        View first = ((ViewGroup) row).getChildAt(0);
        return (TextView) (first instanceof TextView ? first : ((ViewGroup) first).getChildAt(0));
    }

    private static String padding(View v) {
        return v.getPaddingLeft() + "/" + v.getPaddingTop() + "/" + v.getPaddingRight() + "/" + v.getPaddingBottom();
    }

    /** A short list to choose from, a pop-up with two choices. */
    private static void showSortPicker(MainActivity a) {
        Reach.call(a, "showListPicker", "A choice", Arrays.asList(new String[]{"a", "A", "A"}, new String[]{"b", "B", "B"}),
                0, "a", (Consumer<String>) v -> { }, null);
    }

    /** Row titles in the options pop-up, Settings, Stats and a list to choose from are one size and weight. */
    @Test
    public void rowTitlesAreOneSizeInEveryList() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                Reach.showQuickChoices(a, "Quality", Arrays.asList("1080p", "720p"), 0);
                showSortPicker(a);
            });
            assertTrue("the lists never laid out", Reach.waitFor(scenario, a ->
                    ((ViewGroup) Reach.field(a, "quickMenuRows")).getChildCount() == 2
                            && ((ListView) Reach.field(a, "listPickerList")).getChildCount() > 0));
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                String quick = Reach.look(rowTitle(((ViewGroup) Reach.field(a, "quickMenuRows")).getChildAt(0)));
                String picker = Reach.look(rowTitle(((ListView) Reach.field(a, "listPickerList")).getChildAt(0)));
                Reach.call(a, "hideListPicker");
                Reach.hideQuickChoices(a);
                @SuppressWarnings("unchecked")
                String setting = Reach.look(rowTitle(((List<View>) Reach.field(a, "settingsFocusRows")).get(0)));
                Reach.call(a, "showStats");
                @SuppressWarnings("unchecked")
                String stats = Reach.look(rowTitle(((List<View>) Reach.field(a, "statsActions")).get(0)));
                Reach.call(a, "hideStats");
                seen.set("options " + quick + "; settings " + setting + "; stats " + stats + "; list " + picker);
            });
            String one = seen.get().split("; ")[1].substring("settings ".length());
            assertEquals("options " + one + "; settings " + one + "; stats " + one + "; list " + one, seen.get());
        }
    }

    /**
     * Pop-ups in the middle, the panels at the right and a short list's pop-up are drawn alike, with one room inside;
     * the short list's pop-up has the same room under its last row as the others under their content.
     */
    @Test
    public void popUpsAndSidePanelsShareOnePanelLook() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(CohesiveLookTest::showSortPicker);
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                View dialog = ((ViewGroup) Reach.field(a, "addCustomOverlay")).getChildAt(0);
                View side = ((ViewGroup) Reach.field(a, "quickMenuOverlay")).getChildAt(0);
                View list = (View) Reach.field(a, "listPickerPanel");
                View rows = (View) Reach.field(a, "listPickerList");
                Bitmap d = Reach.drawn(dialog.getBackground()), s = Reach.drawn(side.getBackground()), l = Reach.drawn(list.getBackground());
                int under = list.getPaddingBottom() + rows.getPaddingBottom();
                Reach.call(a, "hideListPicker");
                seen.set("side panel drawn like the pop-up: " + s.sameAs(d) + ", list pop-up drawn like it: " + l.sameAs(d)
                        + ", room under the list " + under + ", room inside " + padding(dialog) + " and " + padding(side));
            });
            String room = seen.get().substring(seen.get().lastIndexOf(' ') + 1);
            int bottom = Integer.parseInt(room.substring(room.lastIndexOf('/') + 1));
            assertEquals("side panel drawn like the pop-up: true, list pop-up drawn like it: true, room under the list " + bottom
                            + ", room inside " + room + " and " + room, seen.get());
        }
    }

    /**
     * A list's highlighted card row (a list to choose from) and a highlighted Settings row are the same lighter
     * surface in the same ring: drawn, they match pixel for pixel in the middle and at the ring.
     */
    @Test
    public void aListsHighlightLooksLikeAHighlightedSettingsRow() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(CohesiveLookTest::showSortPicker);
            assertTrue("the list never laid out", Reach.waitFor(scenario, a -> ((ListView) Reach.field(a, "listPickerList")).getChildCount() > 0));
            AtomicReference<int[]> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                ListView list = (ListView) Reach.field(a, "listPickerList");
                // The highlighted row as the list draws it: its own highlighted card over the list's highlight, which
                // is see-through here (the cards are opaque), so what shows is the card's.
                Bitmap listRow = Reach.drawnOver(list, list.getChildAt(0).getBackground(), android.R.attr.state_selected);
                Reach.call(a, "hideListPicker");
                @SuppressWarnings("unchecked")
                View setting = ((List<View>) Reach.field(a, "settingsFocusRows")).get(0);
                Bitmap settingRow = Reach.drawn(setting.getBackground(), new int[]{android.R.attr.state_focused});
                seen.set(new int[]{Reach.middle(listRow), Reach.middle(settingRow), Reach.ring(listRow), Reach.ring(settingRow)});
            });
            int[] p = seen.get();
            assertTrue("middle: list " + Integer.toHexString(p[0]) + ", Settings " + Integer.toHexString(p[1]), Reach.near(p[0], p[1]));
            assertTrue("ring: list " + Integer.toHexString(p[2]) + ", Settings " + Integer.toHexString(p[3]), Reach.near(p[2], p[3]));
        }
    }

    /** Search & browse's search box and the Change channel pop-up's are the same box: text, room and background. */
    @Test
    public void bothSearchBoxesLookTheSame() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String[]> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                TextView browse = (TextView) Reach.field(a, "searchBox"), pop = (TextView) Reach.field(a, "splitPickerSearch");
                seen.set(new String[]{
                        browse.getTextSize() + " px, padding " + padding(browse),
                        pop.getTextSize() + " px, padding " + padding(pop),
                        String.valueOf(Reach.drawn(browse.getBackground()).sameAs(Reach.drawn(pop.getBackground())))});
            });
            assertEquals("the pop-up's search box", seen.get()[0], seen.get()[1]);
            assertEquals("the boxes' backgrounds are drawn alike", "true", seen.get()[2]);
        }
    }

    /** The pop-up's tabs (Search & browse, Groups, Recent, Random) are the same pills as the filter chips under them. */
    @Test
    public void tabsAreTheSamePillsAsTheFilterChips() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String[]> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                TextView tab = (TextView) ((ViewGroup) Reach.field(a, "splitPickerTabs")).getChildAt(0);
                LinearLayout row = new LinearLayout(a);
                TextView chip = (TextView) Reach.call(a, "browseChip", row, "test", "Test", false, (Runnable) () -> { });
                seen.set(new String[]{
                        Reach.look(tab) + ", padding " + padding(tab) + ", gap " + ((LinearLayout.LayoutParams) tab.getLayoutParams()).rightMargin,
                        Reach.look(chip) + ", padding " + padding(chip) + ", gap " + ((LinearLayout.LayoutParams) chip.getLayoutParams()).rightMargin});
            });
            assertEquals("a tab, beside a filter chip", seen.get()[1], seen.get()[0]);
        }
    }

    /** Settings, Stats and the companion website's page have titles of one size, and Settings' sections head their rows like a list. */
    @Test
    public void pageTitlesAndHeadingsAreOneSize() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                TextView settings = (TextView) ((ViewGroup) ((View) Reach.field(a, "settingsNav")).getParent()).getChildAt(0);
                TextView companion = (TextView) ((ViewGroup) ((ViewGroup) Reach.field(a, "backupOverlay")).getChildAt(0)).getChildAt(0);
                Reach.call(a, "showStats");
                TextView stats = (TextView) ((ViewGroup) Reach.field(a, "statsCol")).getChildAt(0);
                String statsLook = Reach.look(stats);
                Reach.call(a, "hideStats");
                @SuppressWarnings("unchecked")
                TextView section = (TextView) ((List<LinearLayout>) Reach.field(a, "settingsSections")).get(0).getChildAt(0);
                TextView list = (TextView) Reach.field(a, "middleTitle");
                seen.set("settings " + Reach.look(settings) + "; stats " + statsLook + "; companion " + Reach.look(companion)
                        + " | section " + Reach.look(section) + " #" + Integer.toHexString(section.getCurrentTextColor())
                        + "; list " + Reach.look(list) + " #" + Integer.toHexString(list.getCurrentTextColor()));
            });
            String[] parts = seen.get().split(" \\| ");
            String title = parts[0].split("; ")[0].substring("settings ".length());
            String heading = parts[1].split("; ")[1].substring("list ".length());
            assertEquals("settings " + title + "; stats " + title + "; companion " + title + " | section " + heading + "; list " + heading,
                    seen.get());
        }
    }

    /** The small capitals over rows are one size and spacing in Settings, Stats and on the globe. */
    @Test
    public void smallHeadingsOverRowsLookTheSame() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                String settings = null, stats = null;
                @SuppressWarnings("unchecked")
                List<LinearLayout> sections = (List<LinearLayout>) Reach.field(a, "settingsSections");
                for (LinearLayout s : sections) {
                    for (int i = 0; i < s.getChildCount(); i++) {
                        View v = s.getChildAt(i);
                        if (v instanceof TextView && I18n.upper("Lists").contentEquals(((TextView) v).getText())) settings = overline((TextView) v);
                    }
                }
                Reach.call(a, "showStats");
                ViewGroup col = (ViewGroup) Reach.field(a, "statsCol");
                for (int i = 0; i < col.getChildCount(); i++) {
                    View v = col.getChildAt(i);
                    if (v instanceof TextView && I18n.upper("Habits").contentEquals(((TextView) v).getText())) stats = overline((TextView) v);
                }
                Reach.call(a, "hideStats");
                String globe = overline((TextView) ((ViewGroup) Reach.field(a, "globeCard")).getChildAt(1));
                seen.set("settings " + settings + "; stats " + stats + "; globe " + globe);
            });
            String one = seen.get().split("; ")[0].substring("settings ".length());
            assertTrue("no Settings heading found: " + seen.get(), !one.equals("null"));
            assertEquals("settings " + one + "; stats " + one + "; globe " + one, seen.get());
        }
    }

    private static String overline(TextView t) {
        return Reach.look(t) + " spacing " + t.getLetterSpacing();
    }

    /** The hints under titles are one size: Settings, the options, Change channel, a list to choose from, the browse screen's. */
    @Test
    public void hintsUnderTitlesAreOneSize() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<String> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                TextView settings = (TextView) ((ViewGroup) ((View) Reach.field(a, "settingsNav")).getParent()).getChildAt(1);
                ViewGroup quickPanel = (ViewGroup) ((ViewGroup) Reach.field(a, "quickMenuOverlay")).getChildAt(0);
                ViewGroup splitPanel = (ViewGroup) ((ViewGroup) Reach.field(a, "splitPickerOverlay")).getChildAt(0);
                TextView quick = (TextView) quickPanel.getChildAt(1), split = (TextView) splitPanel.getChildAt(1);
                TextView picker = (TextView) Reach.field(a, "listPickerHint"), browse = (TextView) Reach.field(a, "hintsView");
                seen.set("settings " + settings.getTextSize() + "; options " + quick.getTextSize() + "; change channel " + split.getTextSize()
                        + "; list " + picker.getTextSize() + "; browse " + browse.getTextSize());
            });
            String one = seen.get().split("; ")[0].substring("settings ".length());
            assertEquals("settings " + one + "; options " + one + "; change channel " + one + "; list " + one + "; browse " + one,
                    seen.get());
        }
    }
}
