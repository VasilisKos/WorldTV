package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Paint;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The "Countries you've tuned in to" panel on the globe: its three tabs (TV and radio, TV, Radio) read whole, with
 * whichever is open, in English and in the menu language whose names for them are the widest ("Radio" used to show
 * as "Radi…" with the larger type), and its list shows more countries than the 7 it had room for then.
 */
@RunWith(AndroidJUnit4.class)
public class ExploredTabsTest {
    private Runnable putBack;

    @Before
    public void keepLanguage() {
        Reach.startOnTheMenu();
        Runnable lang = Reach.keep(Reach.prefs("worldtv"), "set_lang");
        android.content.SharedPreferences state = Reach.prefs("worldtv_state");
        Integer kind = state.contains("exploredKind") ? state.getInt("exploredKind", 0) : null;
        putBack = () -> {
            lang.run();
            if (kind == null) state.edit().remove("exploredKind").commit();
            else state.edit().putInt("exploredKind", kind).commit();
        };
    }

    @After
    public void putLanguageBack() {
        putBack.run();
        I18n.set("en");
    }

    @Test
    public void theTabsReadWholeInEveryMenuLanguage() {
        String widest = widestLanguage();
        for (String lang : new String[]{"en", widest}) {
            Reach.prefs("worldtv").edit().putString("set_lang", lang).commit();
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                for (int open = 0; open < 3; open++) {
                    int kind = open;
                    scenario.onActivity(a -> show(a, kind));
                    assertTrue(lang + ": the panel's tabs never laid out", Reach.waitFor(scenario, a -> laidOut(tabs(a))));
                    scenario.onActivity(a -> {
                        LinearLayout tabs = tabs(a);
                        View scroller = (View) tabs.getParent();
                        for (int i = 0; i < tabs.getChildCount(); i++) {
                            TextView t = (TextView) tabs.getChildAt(i);
                            String what = lang + ", tab " + i + " (\"" + t.getText() + "\") with tab " + kind + " open";
                            assertEquals(what + " is cut short with …", 0, t.getLayout().getEllipsisCount(0));
                            // A single line clips what doesn't fit without a …: its text must fit inside its padding.
                            float room = t.getWidth() - t.getTotalPaddingLeft() - t.getTotalPaddingRight();
                            assertTrue(what + " is cut short: " + t.getLayout().getLineWidth(0) + " px of text in " + room,
                                    t.getLayout().getLineWidth(0) <= room + 0.5f);
                            // And it all shows: the row isn't wider than the panel has room for.
                            assertTrue(what + " runs out of the panel: " + tabs.getWidth() + " px in " + scroller.getWidth(), tabs.getWidth() <= scroller.getWidth() - scroller.getPaddingLeft() - scroller.getPaddingRight());
                            assertEquals(what + ": only the open tab names itself", i == kind,
                                    t.getText().toString().equals(t.getContentDescription().toString()));
                        }
                    });
                }
            }
        }
    }

    @Test
    public void theListShowsMoreCountries() {
        Reach.prefs("worldtv").edit().putString("set_lang", "en").commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                List<Map.Entry<String, Long>> many = new ArrayList<>();
                for (String code : new String[]{"US", "JP", "FR", "AT", "TR", "CN", "KR", "GB", "IT", "DE", "PL", "ES", "PT", "BR"}) {
                    many.add(new AbstractMap.SimpleEntry<>(code, 3_600_000L * (20 - many.size())));
                }
                Reach.set(a, "explored", many);
                Reach.call(a, "fillExploredRows");
                show(a, 0);
            });
            ViewGroup[] rows = new ViewGroup[1];
            assertTrue("the list never laid out", Reach.waitFor(scenario, a -> {
                rows[0] = (ViewGroup) Reach.field(a, "exploredRows");
                return rows[0].getHeight() > 0 && !rows[0].isLayoutRequested();
            }));
            String[] sizes = new String[1];
            int whole = Reach.read(scenario, a -> {
                View scroll = (View) Reach.field(a, "exploredScroll");
                int n = 0;
                for (int i = 0; i < rows[0].getChildCount(); i++) if (rows[0].getChildAt(i).getBottom() <= scroll.getHeight()) n++;
                sizes[0] = "rows " + rows[0].getChildAt(0).getHeight() + " px, list " + scroll.getHeight() + " px";
                return n;
            });
            assertTrue("only " + whole + " countries show whole in the list (" + sizes[0] + ")", whole >= 9);
            // The country cut by the bottom of the list fades out there, as rows do in Settings and Stats.
            scenario.onActivity(a -> {
                View scroll = (View) Reach.field(a, "exploredScroll");
                float below = (float) Reach.call(scroll, "getBottomFadingEdgeStrength");
                assertTrue("14 countries should run past the bottom of the list", below > 0);
                assertTrue("the row cut by the bottom of the list should fade out, not just stop",
                        scroll.isVerticalFadingEdgeEnabled() && scroll.getVerticalFadingEdgeLength() > 0);
            });
        }
    }

    /**
     * With Radio chosen last time but only TV played, the list shows TV and radio, and so does the open tab; what you
     * played in a country is all of it; and the Radio tab still opens (it used to stay open, doing nothing, over a list
     * of both). Its own stats: one TV channel played in France.
     */
    @Test
    public void theOpenTabIsWhatTheListShows() {
        Reach.prefs("worldtv").edit().putString("set_lang", "en").commit();
        Reach.prefs("worldtv_state").edit().putInt("exploredKind", 2).commit();
        android.content.Context app = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.SharedPreferences played = app.getSharedPreferences("explored-tabs-test", 0);
        played.edit().clear().commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                Stats stats = new Stats(played);
                Channel tv = new Channel(false, "explored-tabs-test.fr", "Une chaîne");
                tv.country = "FR";
                tv.sources.add(new Channel.Source("https://example.com/fr.m3u8", null, null, null, null, false));
                stats.add(tv, null, null, 3_600_000L);
                Reach.set(a, "stats", stats);
                Reach.call(a, "showStats");
                Reach.call(a, "showExploredGlobe");
            });
            assertTrue("the globe never opened from Stats", Reach.waitFor(scenario, a -> (boolean) Reach.call(a, "globeShowing"), 30_000));
            scenario.onActivity(a -> {
                assertEquals("the list: France", 1, ((List<?>) Reach.field(a, "explored")).size());
                assertEquals("the open tab: TV and radio, as the list", 0, openTab(a));
                Reach.call(a, "showExploredPlays");
                assertTrue("what you played in France isn't listed", (boolean) Reach.call(a, "listPickerShowing"));
                Reach.call(a, "hideListPicker");
                tabs(a).getChildAt(2).performClick(); // Radio
                assertEquals("Radio didn't open", 2, openTab(a));
                assertEquals("no radio played: nothing listed", 0, ((List<?>) Reach.field(a, "explored")).size());
                Reach.call(a, "hideGlobe");
            });
        } finally {
            played.edit().clear().commit();
            new java.io.File(app.getApplicationInfo().dataDir, "shared_prefs/explored-tabs-test.xml").delete();
        }
    }

    /** Only the open tab shows its name: the highlighted one's is in the keys under the list, as on the main page. */
    @Test
    public void theHighlightedTabIsNamedInTheKeys() {
        Reach.prefs("worldtv").edit().putString("set_lang", "en").commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                Reach.set(a, "globeFromStats", true);
                show(a, 0);
            });
            assertTrue("the panel's tabs never laid out", Reach.waitFor(scenario, a -> laidOut(tabs(a))));
            String radio = MainActivity.kindIcon(true) + " " + I18n.t("Radio");
            String[] keys = new String[2];
            scenario.onActivity(a -> {
                TextView text = (TextView) Reach.field(a, "exploredKeysText");
                keys[0] = text.getText().toString();
                assertTrue("the Radio tab can't take the highlight", tabs(a).getChildAt(2).requestFocus());
                keys[1] = text.getText().toString();
                Reach.set(a, "globeFromStats", false);
            });
            assertTrue("Radio is named before it has the highlight: " + keys[0], !keys[0].contains(radio));
            assertTrue("the highlighted Radio tab isn't named in the keys: " + keys[1], keys[1].replace('\u00A0', ' ').contains(radio));
        }
    }

    private static int openTab(MainActivity a) {
        LinearLayout tabs = tabs(a);
        for (int i = 0; i < tabs.getChildCount(); i++) if (tabs.getChildAt(i).isSelected()) return i;
        return -1;
    }

    /** The globe page with the countries panel, as Stats opens it, with tab kind open (its list left as it is). */
    private static void show(MainActivity a, int kind) {
        ((View) Reach.field(a, "globeOverlay")).setVisibility(View.VISIBLE);
        ((View) Reach.field(a, "globeCard")).setVisibility(View.GONE);
        ((View) Reach.field(a, "exploredPanel")).setVisibility(View.VISIBLE);
        Reach.set(a, "exploredShownKind", kind); // as showExploredGlobe() or a tab sets it
        Reach.call(a, "fillExploredFilters");
    }

    private static LinearLayout tabs(MainActivity a) {
        return (LinearLayout) Reach.field(a, "exploredFilterRow");
    }

    private static boolean laidOut(LinearLayout tabs) {
        if (tabs.isLayoutRequested() || tabs.getWidth() == 0) return false;
        for (int i = 0; i < tabs.getChildCount(); i++) {
            Layout l = ((TextView) tabs.getChildAt(i)).getLayout();
            if (l == null || tabs.getChildAt(i).isLayoutRequested()) return false;
        }
        return true;
    }

    /** The menu language whose open tab is the widest, measured in the tabs' own type. */
    private static String widestLanguage() {
        Paint paint = new Paint();
        paint.setTextSize(14 * androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getResources().getDisplayMetrics().scaledDensity);
        String widest = "en";
        float most = 0;
        for (String code : I18n.CODES) {
            if (code.equals("auto")) continue;
            I18n.set(code);
            for (String name : new String[]{"TV and radio", "TV", "Radio"}) {
                float w = paint.measureText(I18n.t(name));
                if (w > most) {
                    most = w;
                    widest = code;
                }
            }
        }
        I18n.set("en");
        return widest;
    }
}
