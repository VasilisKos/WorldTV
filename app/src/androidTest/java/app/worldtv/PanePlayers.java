package app.worldtv;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.Build;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Multi-view panes' players for device tests, made and fed as WorldTV makes and feeds its own. */
@UnstableApi
final class PanePlayers {
    private PanePlayers() {
    }

    /**
     * The test's streams (androidTest assets/dir), copied where the player reads them: its asset reader only
     * sees the app's own. Returns the address of the playlist.
     */
    static String copy(String dir, String playlist) throws IOException {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context fixtures = InstrumentationRegistry.getInstrumentation().getContext();
        File to = new File(app.getCacheDir(), dir);
        if (!to.isDirectory() && !to.mkdirs()) throw new IOException("can't make " + to);
        for (String name : fixtures.getAssets().list(dir)) {
            try (InputStream in = fixtures.getAssets().open(dir + "/" + name);
                 OutputStream out = new FileOutputStream(new File(to, name))) {
                byte[] buf = new byte[16384];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
        }
        return Uri.fromFile(new File(to, playlist)).toString();
    }

    /** A multi-view pane's player, silent (a TV someone may be near), playing uri. Call on handler's thread. */
    static ExoPlayer start(Handler handler, PaneSelection.Limit limit, String uri, AnalyticsListener listener) {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ExoPlayer p = MainActivity.panePlayer(context, new WholePictures(context), limit, new PaneLoadControl(), true)
                .setLooper(handler.getLooper())
                .build();
        p.setVolume(0f);
        p.addAnalyticsListener(listener);
        p.setMediaSource(MainActivity.repairedHls(new DefaultDataSource.Factory(context), new MediaItem.Builder().setUri(uri)));
        p.prepare();
        p.play();
        return p;
    }

    /** Runs work on the players' thread and returns what it gave. */
    static <T> T on(Handler handler, Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        handler.post(task);
        return task.get(5, TimeUnit.SECONDS);
    }

    /** Waits until done (checked on the players' thread); fails naming what, with the state when it gave up. */
    static void waitFor(Handler handler, String what, long ms, Callable<Boolean> done, Callable<String> state) throws Exception {
        long end = SystemClock.elapsedRealtime() + ms;
        while (!on(handler, done)) {
            if (SystemClock.elapsedRealtime() > end) throw new AssertionError("timed out waiting for " + what + on(handler, state));
            SystemClock.sleep(20);
        }
    }

    private static final String TAG = "PanePlayers";
    /** More than any TV has: when this many start, the decoders never ran out and a test proves nothing. */
    private static final int MOST = 32;

    /** The first hardware H.264 decoder, the one the player asks for first. */
    static String hardwareAvcDecoder() {
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (info.isEncoder() || !supports(info, MediaFormat.MIMETYPE_VIDEO_AVC)) continue;
            boolean hardware = Build.VERSION.SDK_INT >= 29 ? info.isHardwareAccelerated() && !info.isAlias()
                    : !Diagnostics.softwareDecoder(info.getName());
            if (hardware && !info.getName().endsWith(".secure")) return info.getName();
        }
        return null;
    }

    private static boolean supports(MediaCodecInfo info, String mime) {
        for (String type : info.getSupportedTypes()) if (type.equalsIgnoreCase(mime)) return true;
        return false;
    }

    /**
     * Takes the device's hardware H.264 decoders until it refuses one, then gives back all but free of them.
     * Returns those it keeps, for the caller to release.
     */
    static List<MediaCodec> leaveFree(int free) {
        String name = hardwareAvcDecoder();
        assertNotNull("no hardware H.264 decoder on this device", name);
        List<MediaCodec> taken = new ArrayList<>();
        boolean ranOut = false;
        while (!ranOut && taken.size() < MOST) {
            MediaCodec codec = null;
            try {
                codec = MediaCodec.createByCodecName(name);
                codec.configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1280, 720), null, null, 0);
                codec.start();
                taken.add(codec);
            } catch (Exception | Error refused) {
                Log.i(TAG, "refused: " + refused);
                if (codec != null) codec.release();
                ranOut = true;
            }
        }
        Log.i(TAG, "took " + taken.size() + " of " + name + ", leaving " + free + " free");
        boolean enough = taken.size() >= free;
        if (!ranOut || !enough) for (MediaCodec codec : taken) codec.release(); // before failing: later tests need them
        assertTrue(name + " never ran out after " + MOST, ranOut);
        assertTrue("fewer than " + free + " free to begin with", enough);
        for (int i = 0; i < free; i++) taken.remove(taken.size() - 1).release();
        return taken;
    }
}
