package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.os.Build;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The companion website names the TV it belongs to, as Rewind's does: beside its title and at the end of About &
 * updates, and its privacy notice says so. The app's own About ends with the same This TV.
 */
@RunWith(AndroidJUnit4.class)
public class WebsiteTvTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    @Test
    public void theWebsiteShowsThisTvsNameModelAndAddress() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<Object> site = new AtomicReference<>(), name = new AtomicReference<>(), page = new AtomicReference<>();
            Reach.websitePort(scenario);
            scenario.onActivity(a -> {
                site.set(Reach.field(a, "site"));
                name.set(Reach.call(a, "deviceName"));
                page.set(Reach.call(Reach.field(a, "backupServer"), "address"));
            });
            // As the website asks for it (off the UI thread).
            JSONObject d = new JSONObject((String) Reach.call(site.get(), "settings"));
            JSONObject tv = d.getJSONObject("tv");
            assertEquals(name.get(), tv.getString("name"));
            assertTrue("the model names its maker: " + tv.getString("model"),
                    tv.getString("model").toLowerCase().contains(Build.MANUFACTURER.toLowerCase()));
            assertTrue("and the model: " + tv.getString("model"), tv.getString("model").contains(Build.MODEL));
            assertEquals("Android " + Build.VERSION.RELEASE, tv.getString("android"));
            assertTrue("the address is the page's: " + tv.getString("ip"), ((String) page.get()).startsWith("http://" + tv.getString("ip") + ":"));

            // About & updates ends with this TV: its name, its model and Android version, then the website's address.
            JSONArray sections = d.getJSONArray("sections");
            JSONArray rows = sections.getJSONObject(sections.length() - 1).getJSONArray("rows");
            assertEquals("This TV", rows.getJSONObject(rows.length() - 2).getString("title"));
            JSONArray notes = rows.getJSONObject(rows.length() - 1).getJSONArray("notes");
            assertEquals(2, notes.length());
            assertEquals(name.get(), notes.getJSONArray(0).getString(0));
            assertEquals(Diagnostics.model() + "  ·  " + Diagnostics.android(), notes.getJSONArray(0).getString(1));
            assertEquals("Companion website", notes.getJSONArray(1).getString(0));
            assertEquals(page.get(), notes.getJSONArray(1).getString(1));
            List<String> website = new ArrayList<>();
            for (int i = 0; i < notes.length(); i++) {
                website.add(notes.getJSONArray(i).getString(0));
                website.add(notes.getJSONArray(i).getString(1));
            }

            // The privacy notice (the same text as the TV's About) says the website shows all of that; and no note is
            // the app's name and version any more.
            String homeNetwork = null;
            for (int s = 0; s < sections.length(); s++) {
                JSONArray r = sections.getJSONObject(s).getJSONArray("rows");
                for (int i = 0; i < r.length(); i++) {
                    JSONArray n = r.getJSONObject(i).optJSONArray("notes");
                    for (int k = 0; n != null && k < n.length(); k++) {
                        String title = n.getJSONArray(k).getString(0);
                        assertNotEquals("a note titled WorldTV", "WorldTV", title);
                        if (title.equals("On your home network")) homeNetwork = n.getJSONArray(k).getString(1);
                    }
                }
            }
            assertTrue("no privacy note about the home network", homeNetwork != null);
            for (String shown : new String[] {"name", "model", "Android version", "address"})
                assertTrue("the privacy notice leaves out this TV's " + shown + ": " + homeNetwork, homeNetwork.contains(shown));

            // The app's own About ends the same way: the THIS TV heading, then a card saying what the website says.
            AtomicReference<String> heading = new AtomicReference<>();
            assertTrue("the app's About never showed this TV as the website does", Reach.waitFor(scenario, a -> {
                LinearLayout about = aboutSection(a);
                View last = about.getChildAt(about.getChildCount() - 1), before = about.getChildAt(about.getChildCount() - 2);
                heading.set(before instanceof TextView ? ((TextView) before).getText().toString() : String.valueOf(before));
                return website.equals(texts(last));
            }, 10_000));
            assertEquals(I18n.upper("This TV").toString(), heading.get());
        }
    }

    /**
     * The website is told the language its settings are written in, so that the browser writes their headings' capitals
     * as that language does (Greek without its accents).
     */
    @Test
    public void theWebsiteKnowsTheLanguageOfItsSettings() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<Object> site = new AtomicReference<>();
            scenario.onActivity(a -> site.set(Reach.field(a, "site")));
            try {
                for (String lang : new String[]{"el", "id"}) {
                    I18n.set(lang);
                    assertEquals(lang, new JSONObject((String) Reach.call(site.get(), "settings")).getString("lang"));
                }
            } finally {
                I18n.set("en");
            }
        }
    }

    /**
     * Rebuilt with Settings open (a menu language change or a website restore), About & updates still ends with the
     * website's address: it used to be looked up before onStart started the server, and kept "Couldn't start local
     * backup server" while the website was running.
     */
    @Test
    public void aboutShowsTheWebsitesAddressAfterTheScreenIsRebuilt() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.websitePort(scenario);
            scenario.onActivity(a -> Reach.call(a, "showSettings"));
            assertTrue("Settings never opened", Reach.waitFor(scenario, a -> (boolean) Reach.call(a, "settingsShowing")));
            // As a new menu language does it: Settings is to open again, then the whole screen is made anew.
            scenario.onActivity(a -> ((Runnable) Reach.field(a, "applyLanguage")).run());
            assertTrue("Settings didn't open again after the rebuild", Reach.waitFor(scenario,
                    a -> (boolean) Reach.call(a, "settingsShowing") && Reach.field(a, "backupServer") != null));
            String shown = Reach.waitForQuiet(() -> Reach.read(scenario, a -> {
                List<String> last = texts(lastCard(a));
                return last.isEmpty() ? null : last.get(last.size() - 1);
            }), 3000, 20_000);
            String address = Reach.read(scenario, a -> (String) Reach.call(Reach.field(a, "backupServer"), "address"));
            assertTrue("the website isn't running after the rebuild", address != null);
            assertEquals("About's last note, the companion website", address, shown);
        }
    }

    private static View lastCard(MainActivity a) {
        LinearLayout about = aboutSection(a);
        return about.getChildAt(about.getChildCount() - 1);
    }

    /** Settings' last section, About & updates. */
    @SuppressWarnings("unchecked")
    private static LinearLayout aboutSection(MainActivity a) {
        List<LinearLayout> sections = (List<LinearLayout>) Reach.field(a, "settingsSections");
        return sections.get(sections.size() - 1);
    }

    /** The texts of a card, in order. */
    private static List<String> texts(View card) {
        List<String> out = new ArrayList<>();
        if (!(card instanceof LinearLayout)) return out;
        LinearLayout l = (LinearLayout) card;
        for (int i = 0; i < l.getChildCount(); i++) {
            if (l.getChildAt(i) instanceof TextView) out.add(((TextView) l.getChildAt(i)).getText().toString());
        }
        return out;
    }
}
