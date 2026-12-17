package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.ListView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

/**
 * A list's highlight sits behind the highlighted row: its see-through blue never tints the row's logo or text, it
 * still shows on the row, and on the row playing (shaded) too, in the same ring.
 */
@RunWith(AndroidJUnit4.class)
public class ListHighlightTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** The logo of the list's top row, a real channel's (or its stand-in when it has none). */
    private static ImageView topLogo(MainActivity a) {
        Object h = Reach.channelList(a).getChildAt(0).getTag();
        return (ImageView) Reach.field(h, "logo");
    }

    /** The list as drawn, highlight and all. */
    private static Bitmap drawn(ListView list) {
        Bitmap b = Bitmap.createBitmap(list.getWidth(), list.getHeight(), Bitmap.Config.ARGB_8888);
        list.draw(new Canvas(b));
        return b;
    }

    /** Where a view's middle is in the list's drawing. */
    private static int[] middle(View v, ListView list) {
        int[] at = new int[2], origin = new int[2];
        v.getLocationInWindow(at);
        list.getLocationInWindow(origin);
        return new int[]{at[0] - origin[0] + v.getWidth() / 2, at[1] - origin[1] + v.getHeight() / 2};
    }

    /** Rows fade out at a list's edges, but never the highlighted one: a list that opens further down has it at the top. */
    @Test
    public void theHighlightedRowNeverFadesAtTheListsEdge() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 60));
            scenario.onActivity(a -> {
                Reach.channelList(a).requestFocus();
                Reach.channelList(a).setSelection(30);
            });
            assertTrue("the list never opened further down", Reach.waitFor(scenario, a -> Reach.channelList(a).getFirstVisiblePosition() == 30
                    && Reach.channelList(a).getSelectedView() != null && !Reach.channelList(a).isLayoutRequested()));
            scenario.onActivity(a -> {
                ListView list = Reach.channelList(a);
                float dp = a.getResources().getDisplayMetrics().density;
                View row = list.getSelectedView();
                Bitmap b = drawn(list);
                // The highlight's fill, beside the row's logo: near the row's top (inside the fade's 40 dp) as in its middle.
                int x = row.getLeft() + Math.round(8 * dp);
                int top = Color.alpha(b.getPixel(x, row.getTop() + Math.round(16 * dp))), middle = Color.alpha(b.getPixel(x, (row.getTop() + row.getBottom()) / 2));
                assertTrue("the highlight isn't drawn", middle > 0x30);
                assertEquals("the highlighted row's top is as strong as its middle", middle, top, 3);
                // The last row in view, cut off by the list's edge, is the one that fades: nothing is left at the very bottom.
                int edge = list.getHeight() - list.getPaddingBottom() - 2, most = 0;
                for (int i = 0; i < list.getWidth(); i++) most = Math.max(most, Color.alpha(b.getPixel(i, edge)));
                assertTrue("the bottom row isn't faded out: " + most, most < 0x40);
            });
        }
    }

    @Test
    public void theHighlightDoesntTintTheHighlightedRowsLogo() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Reach.tv(scenario);
            assertTrue("the TV channels never loaded", Reach.waitFor(scenario, a -> Reach.channelList(a).getCount() > 20));
            Reach.focusTopChannel(scenario);
            // The logo settles first (loaded from the internet, or its stand-in): the same picture both times, for two seconds.
            AtomicReference<Drawable> logo = new AtomicReference<>(Reach.waitForQuiet(() -> Reach.read(scenario, a ->
                    Reach.channelList(a).getChildCount() == 0 || Reach.channelList(a).getFirstVisiblePosition() != 0 ? null
                            : topLogo(a).getDrawable()), 2_000, 30_000));
            assertNotNull("the top row's logo never settled", logo.get());

            int[][] seen = new int[2][];
            scenario.onActivity(a -> {
                ListView list = Reach.channelList(a);
                View row = list.getChildAt(0);
                assertTrue("the top row should be the highlighted one", list.hasFocus() && row.isSelected());
                int[] m = middle(topLogo(a), list);
                Bitmap lit = drawn(list);
                int fillX = row.getRight() - Math.round(6 * a.getResources().getDisplayMetrics().density), fillY = row.getTop() + row.getHeight() / 2;
                seen[0] = new int[]{lit.getPixel(m[0], m[1]), lit.getPixel(fillX, fillY), m[0], m[1], fillX, fillY};
            });
            // The highlight leaves the row as the remote moves it: one row down, the list not scrolled. (setSelection
            // would scroll the row it picks to the top, where row 0 was.)
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            SystemClock.sleep(800);
            scenario.onActivity(a -> {
                ListView list = Reach.channelList(a);
                assertEquals("the list scrolled", 0, list.getFirstVisiblePosition());
                assertEquals("the highlight should be on the second row", 1, list.getSelectedItemPosition());
                assertFalse("the top row still has the highlight", list.getChildAt(0).isSelected());
                assertTrue("the logo changed meanwhile", topLogo(a).getDrawable() == logo.get());
                Bitmap idle = drawn(list);
                seen[1] = new int[]{idle.getPixel(seen[0][2], seen[0][3]), idle.getPixel(seen[0][4], seen[0][5])};
            });
            assertEquals("the highlighted row's logo is drawn tinted: " + Integer.toHexString(seen[0][0]) + " instead of "
                    + Integer.toHexString(seen[1][0]), Integer.toHexString(seen[1][0]), Integer.toHexString(seen[0][0]));
            assertNotEquals("the highlight should still show on the row, beside the logo", seen[1][1], seen[0][1]);
            assertTrue("the highlight should show on the row: " + Integer.toHexString(seen[0][1]), Color.alpha(seen[0][1]) > 0);
        }
    }

    @Test
    public void theRowPlayingShowsTheHighlightInTheSameRing() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<int[]> seen = new AtomicReference<>();
            scenario.onActivity(a -> {
                Drawable row = (Drawable) Reach.call(a, "itemBackground", Palette.PANEL2);
                ListView list = Reach.channelList(a);
                int selected = android.R.attr.state_selected, activated = android.R.attr.state_activated;
                Bitmap playing = Reach.drawn(row, new int[]{activated});
                Bitmap lit = Reach.drawn(row, new int[]{selected, activated});
                Bitmap ring = Reach.drawn(list.getSelector(), new int[]{android.R.attr.state_focused});
                seen.set(new int[]{Reach.middle(playing), Reach.middle(lit), Reach.ring(lit), Reach.ring(ring)});
            });
            int[] p = seen.get();
            assertNotNull(p);
            int idle = Reach.luma(p[0]), high = Reach.luma(p[1]);
            assertTrue("the playing row, highlighted, " + Integer.toHexString(p[1]) + " should be lighter than " + Integer.toHexString(p[0]),
                    high > idle + 8);
            assertEquals("the playing row's highlight should have the list's ring", Integer.toHexString(p[3]), Integer.toHexString(p[2]));
        }
    }
}
