package app.worldtv;

import android.os.SystemClock;

import androidx.test.core.app.ActivityScenario;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Device tests reach MainActivity's private parts by name, the way they would press its keys. */
final class Reach {
    private Reach() {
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
