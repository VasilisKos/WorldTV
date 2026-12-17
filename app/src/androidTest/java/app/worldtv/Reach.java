package app.worldtv;

import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Device tests reach MainActivity's private parts by name, the way they would press its keys. */
final class Reach {
    private Reach() {
    }

    /** Forgets where WorldTV was left (a list, the Guide), so it opens on the browse screen, not where a test before left it. */
    static void startOnTheMenu() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getSharedPreferences("worldtv_state", android.content.Context.MODE_PRIVATE).edit().remove("leftOff").commit();
    }

    /**
     * Holds a key the way a remote does: a key down, after half a second repeats every 50 ms. Returns the time
     * from the key down and the highlighted row of the list after each; every key must be handled within 250 ms.
     */
    static List<int[]> hold(ActivityScenario<MainActivity> scenario, int key, long ms,
                            java.util.function.Function<MainActivity, ListView> list) {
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
        MainActivity[] a = {null};
        scenario.onActivity(x -> a[0] = x);
        return a[0];
    }

    /** Calls a method by its name and number of arguments. */
    static Object call(MainActivity a, String method, Object... args) {
        for (Method m : MainActivity.class.getDeclaredMethods()) {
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

    /** Waits up to 30 s for the screen to get there, looking on the UI thread every quarter of a second. */
    static boolean waitFor(ActivityScenario<MainActivity> scenario, java.util.function.Predicate<MainActivity> there) {
        return waitFor(scenario, there, 30_000);
    }

    static boolean waitFor(ActivityScenario<MainActivity> scenario, java.util.function.Predicate<MainActivity> there, long ms) {
        long until = SystemClock.elapsedRealtime() + ms;
        boolean[] yes = {false};
        while (SystemClock.elapsedRealtime() < until) {
            scenario.onActivity(a -> yes[0] = there.test(a));
            if (yes[0]) return true;
            SystemClock.sleep(250);
        }
        return false;
    }

    /** Switches to TV and waits until the channel list is read. */
    static void tv(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> call(a, "switchMode", false));
        assertTrue("the TV channel list never loaded",
                waitFor(scenario, a -> ((TvRepository) field(a, "tv")).data() != null));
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
}
