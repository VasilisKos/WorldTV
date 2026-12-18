package app.worldtv;

import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Device tests reach MainActivity's private parts by name, the way they would press its keys. */
final class Reach {
    private Reach() {
    }

    /** A real catalog logo: Euronews English's other one, dark letters on see-through. It loads. */
    static final String EURONEWS_LOGO = "https://i.imgur.com/8t9mdg9.png";

    // ------------------------------------------------------------------ stored settings

    /** One of WorldTV's own stores of settings, by name ("worldtv", "worldtv_state"). */
    static SharedPreferences prefs(String name) {
        return InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    /**
     * Notes what the keys hold now (text, or nothing). @return what puts them back as they were: each key that held
     * nothing is removed again
     */
    /**
     * Waits for the update check WorldTV makes 4 seconds after starting to finish: it changes the Check for updates
     * row ("Check", then "Up to date"), which the website shows too.
     */
    static void waitForUpdateCheck(ActivityScenario<MainActivity> scenario) {
        org.junit.Assert.assertTrue("the update check at start never finished", waitFor(scenario, a -> {
            Object state = field(a, "updateState");
            return !state.equals(field(a, "UPDATE_IDLE")) && !state.equals(field(a, "UPDATE_CHECKING"));
        }));
    }

    /**
     * For a test that plays real channels: what playing changes (Recent, Stats, the last channel, the streams
     * chosen and the multi-view streams kept for next time), to put back once the test's activity has closed (from an @After).
     */
    static Runnable keepPlays() {
        Runnable played = keep(prefs("worldtv"), "recents", "stats"), state = keep(prefs("worldtv_state"), "last", "streamChoices", "leftOff");
        return () -> {
            played.run();
            state.run();
        };
    }

    static Runnable keep(SharedPreferences prefs, String... keys) {
        String[] was = new String[keys.length];
        for (int i = 0; i < keys.length; i++) was[i] = prefs.getString(keys[i], null);
        return () -> {
            SharedPreferences.Editor e = prefs.edit();
            for (int i = 0; i < keys.length; i++) {
                if (was[i] == null) e.remove(keys[i]); else e.putString(keys[i], was[i]);
            }
            e.commit();
        };
    }

    /** Forgets where WorldTV was left (a list, the Guide), so it opens on the browse screen, not where a test before left it. */
    static void startOnTheMenu() {
        prefs("worldtv_state").edit().remove("leftOff").commit();
    }

    // ------------------------------------------------------------------ waiting

    /** What f finds in the activity, looked at on the UI thread. */
    static <T> T read(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> f) {
        List<T> out = new ArrayList<>(1);
        scenario.onActivity(a -> out.add(f.apply(a)));
        return out.get(0);
    }

    /** Looks every quarter of a second, up to ms, until it is there. @return whether it got there */
    static boolean waitUntil(BooleanSupplier there, long ms) {
        return waitUntil(there, ms, 250);
    }

    /** Looks every everyMs, up to ms (and once more then), until it is there. @return whether it got there */
    static boolean waitUntil(BooleanSupplier there, long ms, long everyMs) {
        long until = SystemClock.elapsedRealtime() + ms;
        while (true) {
            if (there.getAsBoolean()) return true;
            if (SystemClock.elapsedRealtime() >= until) return false;
            SystemClock.sleep(everyMs);
        }
    }

    /** Waits up to 30 s for the screen to get there, looking on the UI thread every quarter of a second. */
    static boolean waitFor(ActivityScenario<MainActivity> scenario, Predicate<MainActivity> there) {
        return waitFor(scenario, there, 30_000);
    }

    static boolean waitFor(ActivityScenario<MainActivity> scenario, Predicate<MainActivity> there, long ms) {
        return waitUntil(() -> read(scenario, there::test), ms);
    }

    /**
     * Waits, looking every quarter of a second, until value has stayed the same (equals) for quietMs; null means it
     * hasn't started yet, which is never quiet. @return the value it settled on, or null if it didn't within maxMs
     */
    static <T> T waitForQuiet(Supplier<T> value, long quietMs, long maxMs) {
        long start = SystemClock.uptimeMillis(), since = start;
        T last = null;
        while (SystemClock.uptimeMillis() - start < maxMs) {
            T now = value.get();
            if (now == null || !Objects.equals(now, last)) since = SystemClock.uptimeMillis();
            else if (SystemClock.uptimeMillis() - since >= quietMs) return now;
            last = now;
            SystemClock.sleep(250);
        }
        return null;
    }

    /** Runs work on handler's thread and returns what it gave; fails if it throws or takes over 5 s. */
    static <T> T on(Handler handler, Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        handler.post(task);
        try {
            return task.get(5, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException) throw (RuntimeException) e.getCause();
            if (e.getCause() instanceof Error) throw (Error) e.getCause();
            throw new AssertionError(e.getCause());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** Runs work on the UI thread and returns what it gave. */
    static <T> T onMain(Callable<T> work) {
        return on(new Handler(Looper.getMainLooper()), work);
    }

    // ------------------------------------------------------------------ keys

    /**
     * Holds a key the way a remote does: a key down, after half a second repeats every 50 ms. Returns the time
     * from the key down and the highlighted row of the list after each; every key must be handled within 250 ms.
     */
    static List<int[]> hold(ActivityScenario<MainActivity> scenario, int key, long ms, Function<MainActivity, ListView> list) {
        Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        List<int[]> rows = new ArrayList<>();
        long down = SystemClock.uptimeMillis(), slowest = 0;
        int repeat = 0;
        while (true) {
            long now = SystemClock.uptimeMillis();
            if (now - down > ms) break;
            ins.sendKeySync(new KeyEvent(down, now, KeyEvent.ACTION_DOWN, key, repeat++));
            slowest = Math.max(slowest, SystemClock.uptimeMillis() - now);
            int[] at = {0};
            ins.runOnMainSync(() -> at[0] = list.apply(current(scenario)).getSelectedItemPosition());
            rows.add(new int[]{(int) (now - down), at[0]});
            SystemClock.sleep(repeat == 1 ? 500 : 50);
        }
        ins.sendKeySync(new KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0));
        Log.i("Reach", "held " + KeyEvent.keyCodeToString(key) + " " + ms + " ms: slowest key " + slowest + " ms");
        assertTrue("a key took " + slowest + " ms: letter jumps should keep up with the remote", slowest < 250);
        return rows;
    }

    private static MainActivity current(ActivityScenario<MainActivity> scenario) {
        return read(scenario, a -> a);
    }

    // ------------------------------------------------------------------ the app's parts

    /** A text's weight as drawn: "bold", "medium" (titles, headings, row titles, menu entries) or "regular". */
    static String weight(TextView t) {
        android.graphics.Typeface f = t.getTypeface();
        if (f == null) return "regular";
        if (f.isBold()) return "bold";
        if (android.os.Build.VERSION.SDK_INT >= 28) return f.getWeight() >= 500 ? "medium" : "regular";
        return f.equals(Palette.Type.MEDIUM) ? "medium" : "regular";
    }

    /** A text's size and weight, to compare with another's. */
    static String look(TextView t) {
        return t.getTextSize() + " px " + weight(t);
    }

    /** Calls a method by its name and number of arguments. */
    static Object call(Object a, String method, Object... args) {
        for (Method m : a.getClass().getDeclaredMethods()) {
            if (!m.getName().equals(method) || m.getParameterTypes().length != args.length) continue;
            try {
                m.setAccessible(true);
                return m.invoke(a, args);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(method, e);
            }
        }
        throw new AssertionError("no " + method + " with " + args.length + " arguments");
    }

    /** Switches to TV and waits until the channel list is read. */
    static void tv(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> call(a, "switchMode", false));
        assertTrue("the TV channel list never loaded",
                waitFor(scenario, a -> ((TvRepository) field(a, "tv")).data() != null));
    }

    /** The first n real TV channels of the catalog that pass, in its order. */
    static List<Channel> channels(MainActivity a, Predicate<Channel> pass, int n) {
        List<Channel> out = new ArrayList<>();
        for (Channel c : ((TvRepository) field(a, "tv")).data().all) {
            if (out.size() == n) break;
            if (pass.test(c)) out.add(c);
        }
        return out;
    }

    /** Whether none of a channel's streams is geo-blocked. */
    static boolean unblocked(Channel c) {
        for (Channel.Source s : c.sources) if (s.geoBlocked) return false;
        return true;
    }

    /** The first n real TV channels with one stream each (not geo-blocked), so playing one asks nothing. */
    static List<Channel> singleStreamChannels(MainActivity a, int n) {
        return channels(a, c -> c.sources.size() == 1 && unblocked(c), n);
    }

    /** Plays the first of n single-stream channels full screen, with the rest to zap to. @return the n channels */
    static List<Channel> playFullScreen(ActivityScenario<MainActivity> scenario, int n) {
        List<Channel> channels = read(scenario, a -> singleStreamChannels(a, n));
        scenario.onActivity(a -> call(a, "play", channels, 0, true));
        assertTrue("full screen didn't open", waitFor(scenario, a -> (boolean) field(a, "fullscreen")));
        return channels;
    }

    static void exitFullScreen(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> call(a, "exitFullscreen"));
    }

    /** Waits until the companion website is up. @return its port */
    static int websitePort(ActivityScenario<MainActivity> scenario) {
        assertTrue("the website never started", waitFor(scenario, a -> {
            Object server = field(a, "backupServer");
            return server != null && call(server, "address") != null;
        }));
        return read(scenario, a -> (int) call(field(a, "backupServer"), "port"));
    }

    /**
     * Opens the Guide and waits until it is filled and has checked every guide it lists. The first time after
     * installing, each guide file is downloaded and read, one at a time (about 30 files, over 90 seconds on a Fire TV
     * Stick); later they come from storage in a few seconds.
     */
    static void openGuide(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> call(a, "showGuide"));
        assertTrue("the Guide never filled", waitFor(scenario, a -> ((android.view.ViewGroup) field(a, "guideFilters")).getChildCount() > 0
                && guideChannels(a).size() > 2 && !(boolean) field(a, "checkingGuides"), 300_000));
    }

    /** The Guide's rows. */
    @SuppressWarnings("unchecked")
    static List<Channel> guideChannels(MainActivity a) {
        return (List<Channel>) field(a, "guideChannels");
    }

    static ListView channelList(MainActivity a) {
        return (ListView) field(a, "channelList");
    }

    static ListView leftMenu(MainActivity a) {
        return (ListView) field(a, "leftList");
    }

    /** Gives the channel list the highlight, on its top row. */
    static void focusTopChannel(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> {
            channelList(a).requestFocus();
            channelList(a).setSelection(0);
        });
    }

    /** The holders (name, meta, logo…) of the channel rows on screen, by their place in the list; not country rows. */
    static Map<Integer, Object> channelHolders(MainActivity a) {
        Map<Integer, Object> out = new LinkedHashMap<>();
        ListView list = channelList(a);
        for (int i = 0; i < list.getChildCount(); i++) {
            Object holder = list.getChildAt(i).getTag();
            if (holder != null && holder.getClass().getSimpleName().equals("ChannelHolder")) {
                out.put(list.getFirstVisiblePosition() + i, holder);
            }
        }
        return out;
    }

    /** Opens the options pop-up's list of choices (call on the UI thread). */
    static void showQuickChoices(MainActivity a, String title, List<String> choices, int chosen) {
        ((View) field(a, "quickMenuOverlay")).setVisibility(View.VISIBLE);
        call(a, "showQuickChoices", title, choices, chosen, (IntConsumer) i -> { });
    }

    static void hideQuickChoices(MainActivity a) {
        ((View) field(a, "quickMenuOverlay")).setVisibility(View.GONE);
    }

    /** Pretends the active pane plays row at of the open list; returns what it had, for {@link #restorePane}. */
    @SuppressWarnings("unchecked")
    static Object[] playFromShown(ActivityScenario<MainActivity> scenario, int at) {
        Object[] was = new Object[3];
        scenario.onActivity(a -> {
            Object pane = call(a, "active");
            List<Channel> shown = (List<Channel>) field(a, "shown");
            was[0] = field(pane, "playlist");
            was[1] = field(pane, "channel");
            was[2] = field(pane, "playIndex");
            set(pane, "playlist", shown);
            set(pane, "channel", shown.get(at));
            set(pane, "playIndex", at);
        });
        return was;
    }

    static void restorePane(ActivityScenario<MainActivity> scenario, Object[] was) {
        scenario.onActivity(a -> {
            Object pane = call(a, "active");
            set(pane, "playlist", was[0]);
            set(pane, "channel", was[1]);
            set(pane, "playIndex", was[2]);
        });
    }

    /** Sets a field of MainActivity, as the app's own code would. */
    static void set(Object o, String name, Object value) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(o, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name, e);
        }
    }

    /** A field of MainActivity or of one of its own parts (a pane, a Guide row). */
    static Object field(Object o, String name) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name, e);
        }
    }

    // ------------------------------------------------------------------ drawing

    private static final int W = 240, H = 140;

    /** A background drawn at one size (as when it doesn't have the highlight), to compare with another's. */
    static Bitmap drawn(Drawable d) {
        return drawn(d, new int[0]);
    }

    /** @param state the view's state to draw it in, such as focused */
    static Bitmap drawn(Drawable d, int[] state) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        paint(d, state, b);
        return b;
    }

    /** A list's highlight drawn focused with a row's background over it in rowState, as the list draws them. */
    static Bitmap drawnOver(ListView list, Drawable row, int... rowState) {
        Bitmap b = drawn(list.getSelector(), new int[]{android.R.attr.state_focused});
        paint(row, rowState, b);
        return b;
    }

    private static void paint(Drawable d, int[] state, Bitmap on) {
        Drawable copy = d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
        copy.setState(state);
        copy.setBounds(0, 0, on.getWidth(), on.getHeight());
        copy.draw(new Canvas(on));
    }

    /** The colour in the middle of a drawn background: its fill. */
    static int middle(Bitmap b) {
        return b.getPixel(b.getWidth() / 2, b.getHeight() / 2);
    }

    /** The colour just inside the top edge of a drawn background: its ring. */
    static int ring(Bitmap b) {
        return b.getPixel(b.getWidth() / 2, 1);
    }

    /** Two colours a rounding apart. */
    static boolean near(int x, int y) {
        for (int shift = 0; shift <= 24; shift += 8) if (Math.abs((x >> shift & 0xFF) - (y >> shift & 0xFF)) > 2) return false;
        return true;
    }

    /** How light a colour looks (Rec. 601 weights), 0 to 255. */
    static int luma(int c) {
        return (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000;
    }
}
