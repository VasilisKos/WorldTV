package app.worldtv;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.BaseAudioProcessor;
import androidx.media3.common.util.UnstableApi;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Even volume: brings every channel and station to about the same loudness. It listens for a few seconds,
 * then turns the sound up or down slowly, so speech and music keep their own ups and downs. A turned-up
 * peak is held back where it would clip. Pauses don't count, so silence isn't turned up.
 */
@UnstableApi
final class VolumeLeveler extends BaseAudioProcessor {
    /** The Even volume setting (off unless chosen); when off, the sound eases back to as sent. */
    static volatile boolean enabled;

    /** The loudness broadcasters aim for (EBU R128's -23); the measure leaves out deep bass, as hearing does. */
    static final double TARGET_DB = -23;
    static final double MAX_BOOST_DB = 10, MAX_CUT_DB = -15;
    /** Quieter than this is a pause, not a quiet channel. */
    static final double GATE_DB = -55;
    /** How long it listens: briefly after a change of channel, longer once it knows the channel. */
    static final double QUICK_SECONDS = 0.4, STEADY_SECONDS = 10, QUICK_FOR_SECONDS = 3;
    /** How fast the sound may change, in dB a second: down faster than up, so nothing blares for long. */
    static final double UP_DB = 2, DOWN_DB = 6, QUICK_UP_DB = 20, QUICK_DOWN_DB = 30;
    /** Turned-up peaks stop just under full scale. */
    static final double CEILING = 0.89;

    private int channels, rate;
    private double[] lastIn, lastOut; // the bass filter, per channel
    private double filter;
    private double loudness = -1;     // mean square of the measured sound; below 0 while unknown
    private double quickLeft;         // seconds of sound left to listen to quickly
    private volatile double gain = 1; // what the sound is multiplied by now
    private boolean wasEnabled;

    /** How much the sound is turned up (or down, below 0) now, for Stream health. */
    double gainDb() {
        return 20 * Math.log10(gain);
    }

    @Override
    protected AudioFormat onConfigure(AudioFormat format) throws UnhandledAudioFormatException {
        if (format.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET; // passed through untouched
        return format;
    }

    @Override
    public void queueInput(ByteBuffer in) {
        int frames = in.remaining() / (2 * channels);
        if (frames == 0) return;
        int start = in.position(), samples = frames * channels;
        ByteBuffer out = replaceOutputBuffer(samples * 2);
        boolean on = enabled;
        if (!on && gain == 1) {
            // No gain ramp left. Copy complete frames without filtering or measuring.
            wasEnabled = false;
            int limit = in.limit();
            in.limit(start + samples * 2);
            out.put(in);
            in.limit(limit);
            out.flip();
            return;
        }
        if (on && !wasEnabled) clearFilter();
        ByteBuffer read = in.duplicate().order(ByteOrder.nativeOrder());

        double sum = 0;
        int peak = 0;
        for (int i = 0; i < samples; i++) {
            int s = read.getShort(start + i * 2);
            peak = Math.max(peak, Math.abs(s));
            int ch = i % channels;
            double x = s / 32768.0, y = filter * (lastOut[ch] + x - lastIn[ch]);
            lastIn[ch] = x;
            lastOut[ch] = y;
            sum += y * y;
        }
        double seconds = frames / (double) rate, from = gain;
        double next = nextGain(sum / samples, seconds, on);
        // A peak turned up past the ceiling is held back; never below the sound as sent.
        double limit = peak == 0 ? Double.MAX_VALUE : Math.max(1, CEILING * 32767 / peak);
        next = Math.min(next, limit);
        gain = next;

        if (from == 1 && next == 1) {
            for (int i = 0; i < samples; i++) out.putShort(read.getShort(start + i * 2));
        } else {
            for (int f = 0; f < frames; f++) {
                double g = Math.min(limit, from + (next - from) * (f + 1) / frames); // eased across the piece
                for (int c = 0; c < channels; c++) {
                    long v = Math.round(read.getShort(start + (f * channels + c) * 2) * g);
                    out.putShort((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, v)));
                }
            }
        }
        in.position(start + samples * 2);
        out.flip();
    }

    /** Where the gain goes after this much sound with this mean square. */
    private double nextGain(double meanSquare, double seconds, boolean on) {
        if (on && !wasEnabled) quickLeft = QUICK_FOR_SECONDS; // just turned on: settle quickly
        wasEnabled = on;
        boolean quick = quickLeft > 0 || !on; // turned off: back to the sound as sent within a second
        double want = 1;
        if (on) {
            if (meanSquare > Math.pow(10, GATE_DB / 10)) {
                double k = 1 - Math.exp(-seconds / (quick ? QUICK_SECONDS : STEADY_SECONDS));
                loudness = loudness < 0 ? meanSquare : loudness + k * (meanSquare - loudness);
                quickLeft -= seconds;
            }
            if (loudness < 0) return gain;
            double wantDb = TARGET_DB - 10 * Math.log10(loudness);
            want = Math.pow(10, Math.max(MAX_CUT_DB, Math.min(MAX_BOOST_DB, wantDb)) / 20);
        }
        double nowDb = 20 * Math.log10(gain), wantDb = 20 * Math.log10(want);
        double up = (quick ? QUICK_UP_DB : UP_DB) * seconds, down = (quick ? QUICK_DOWN_DB : DOWN_DB) * seconds;
        return Math.pow(10, Math.max(nowDb - down, Math.min(nowDb + up, wantDb)) / 20);
    }

    @Override
    protected void onFlush() {
        // Another channel, or a jump in this one: listen quickly again, starting from the gain there is.
        quickLeft = QUICK_FOR_SECONDS;
        // Media3 may still deliver the old format between configure() and flush().
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return;
        rate = inputAudioFormat.sampleRate;
        channels = inputAudioFormat.channelCount;
        if (lastIn == null || lastIn.length != channels) {
            lastIn = new double[channels];
            lastOut = new double[channels];
        } else clearFilter();
        filter = rate / (rate + 2 * Math.PI * 150);
    }

    private void clearFilter() {
        java.util.Arrays.fill(lastIn, 0);
        java.util.Arrays.fill(lastOut, 0);
    }

    @Override
    protected void onReset() {
        gain = 1;
        wasEnabled = false;
        loudness = -1;
        quickLeft = QUICK_FOR_SECONDS;
    }
}
