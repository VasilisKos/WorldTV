package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/** The options pop-up looks like the rest of WorldTV: the chosen row ticked on the right (its icons: IconsTest, IconLookTest). */
@RunWith(AndroidJUnit4.class)
public class OptionsLookTest {

    @Before
    public void startOnTheMenu() {
        Reach.startOnTheMenu();
    }

    /** As in Settings' choices, the chosen row's ✓ sits at its right, and the names start at one place. */
    @Test
    public void theChosenRowIsTickedOnTheRightLikeInSettings() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> Reach.showQuickChoices(a, "Quality", Arrays.asList("1080p", "720p", "480p"), 1));
            assertTrue("the choices never laid out", Reach.waitFor(scenario, a -> {
                ViewGroup rows = (ViewGroup) Reach.field(a, "quickMenuRows");
                return rows.getChildCount() == 3 && rows.getChildAt(2).getWidth() > 0;
            }));
            AtomicReference<String> look = new AtomicReference<>();
            scenario.onActivity(a -> {
                ViewGroup rows = (ViewGroup) Reach.field(a, "quickMenuRows");
                StringBuilder seen = new StringBuilder();
                int nameLeft = -1;
                for (int i = 0; i < rows.getChildCount(); i++) {
                    LinearLayout row = (LinearLayout) rows.getChildAt(i);
                    TextView name = (TextView) ((ViewGroup) row.getChildAt(0)).getChildAt(0);
                    View last = row.getChildAt(row.getChildCount() - 1);
                    boolean tick = last instanceof TextView && "✓".contentEquals(((TextView) last).getText())
                            && last.getLeft() >= row.getChildAt(0).getRight();
                    if (nameLeft < 0) nameLeft = name.getLeft();
                    seen.append(name.getText()).append(tick ? " ✓right" : "")
                            .append(name.getLeft() == nameLeft ? "" : " (moved)").append("; ");
                }
                look.set(seen.toString());
                Reach.hideQuickChoices(a);
            });
            assertEquals("1080p; 720p ✓right; 480p; ", look.get());
        }
    }
}
