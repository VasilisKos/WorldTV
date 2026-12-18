package app.worldtv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

public class StatsClearTest {
    /**
     * The writer thread holds the "writing" lock and then wants the Stats lock. Clear stats, on the main
     * thread, must not hold the Stats lock while it waits for "writing", or both wait for ever.
     */
    @Test
    public void clearDuringAWriteDoesNotDeadlock() throws Exception {
        Stats st = new Stats(new Fakes.MemoryPrefs());
        Field f = Stats.class.getDeclaredField("writing");
        f.setAccessible(true);
        Object writing = f.get(st);
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch clearing = new CountDownLatch(1);
        Thread writer = new Thread(() -> {
            synchronized (writing) {              // as write() does: "writing" first...
                holding.countDown();
                try {
                    clearing.await(2, TimeUnit.SECONDS);
                    Thread.sleep(200);            // let clear() take what it takes
                } catch (InterruptedException ignored) {
                }
                synchronized (st) {               // ...then the Stats lock
                    st.total(false);
                }
            }
        });
        writer.setDaemon(true);
        writer.start();
        assertTrue(holding.await(2, TimeUnit.SECONDS));
        Thread main = new Thread(() -> {
            clearing.countDown();
            st.clear();
        });
        main.setDaemon(true);
        main.start();
        main.join(3000);
        writer.join(3000);
        assertFalse("Clear stats deadlocked with the writer", main.isAlive() || writer.isAlive());
        assertEquals(0, st.total(false));
    }
}
