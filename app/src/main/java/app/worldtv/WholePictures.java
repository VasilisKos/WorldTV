package app.worldtv;

import android.content.Context;
import android.os.Handler;

import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;

import java.nio.ByteBuffer;
import java.util.ArrayList;

/**
 * Keeps H.264 pictures in one piece. Some broadcasts mark the start of a picture twice, once before its
 * settings and once before the picture itself. The player cuts at every mark, so the settings reach the
 * decoder as a picture of their own that never comes out. MediaTek decoders (Google TV Streamer) wait for
 * each of those, and after about 18 they take nothing more: the picture freezes while the sound goes on.
 * Here the settings wait for their picture and go to the decoder together with it.
 */
@UnstableApi
final class WholePictures extends DefaultRenderersFactory {
    /** Settings are small; anything longer is taken to hold a picture and isn't looked into. */
    static final int MAX_SETTINGS = 1024;

    /** Even volume, for the player this makes. */
    final VolumeLeveler leveler = new VolumeLeveler();

    WholePictures(Context context) {
        super(context);
        // A TV has only a few hardware video decoders for every app together (Google TV Streamer: 4, and
        // another app paused in the background can keep one). A pane that finds none free plays on the
        // software decoder instead of failing.
        setEnableDecoderFallback(true);
    }

    @Override
    protected AudioSink buildAudioSink(Context context, boolean enableFloatOutput, boolean enableAudioTrackPlaybackParams) {
        return new DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(new AudioProcessor[]{leveler})
                .build();
    }

    @Override
    protected void buildVideoRenderers(Context context, int extensionRendererMode, MediaCodecSelector selector,
                                       boolean decoderFallback, Handler handler, VideoRendererEventListener listener,
                                       long joiningTimeMs, ArrayList<Renderer> out) {
        out.add(new VideoRenderer(new MediaCodecVideoRenderer.Builder(context)
                .setCodecAdapterFactory(getCodecAdapterFactory())
                .setMediaCodecSelector(selector)
                .setAllowedJoiningTimeMs(joiningTimeMs)
                .setEnableDecoderFallback(decoderFallback)
                .setEventHandler(handler)
                .setEventListener(listener)
                .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)));
    }

    private static final class VideoRenderer extends MediaCodecVideoRenderer {
        private byte[] settings; // waiting for the picture at settingsTimeUs
        private long settingsTimeUs;

        VideoRenderer(Builder builder) {
            super(builder);
        }

        @Override
        protected boolean shouldDiscardDecoderInputBuffer(DecoderInputBuffer buffer) {
            MediaCodecInfo codec = getCodecInfo();
            if (codec != null && MimeTypes.VIDEO_H264.equals(codec.mimeType) && buffer.data != null && !buffer.isEncrypted()) {
                if (settings != null) {
                    // After a jump the settings belong to another moment; the new one brings its own.
                    if (settingsTimeUs == buffer.timeUs) prepend(settings, buffer.data);
                    settings = null;
                }
                if (!buffer.isLastSample() && !hasPicture(buffer.data)) {
                    settings = new byte[buffer.data.position()];
                    ByteBuffer from = buffer.data.duplicate();
                    from.flip();
                    from.get(settings);
                    settingsTimeUs = buffer.timeUs;
                    buffer.clear();
                    return true;
                }
            }
            return super.shouldDiscardDecoderInputBuffer(buffer);
        }

        @Override
        protected DecoderReuseEvaluation canReuseCodec(MediaCodecInfo codec, Format oldFormat, Format newFormat) {
            DecoderReuseEvaluation reuse = super.canReuseCodec(codec, oldFormat, newFormat);
            if (reuse.result == DecoderReuseEvaluation.REUSE_RESULT_NO || !renewForSize(codec.name, oldFormat, newFormat)) return reuse;
            return new DecoderReuseEvaluation(codec.name, oldFormat, newFormat,
                    DecoderReuseEvaluation.REUSE_RESULT_NO, DecoderReuseEvaluation.DISCARD_REASON_WORKAROUND);
        }
    }

    /**
     * Whether a stream of another picture size needs a decoder of its own. The emulator's decoders (goldfish) put
     * a picture of a new size into the old size's buffers: it shows small in a corner, or enlarged, over the last
     * picture. Real TVs' decoders change size by themselves (Fire TV checked), and keep the quick reuse.
     */
    static boolean renewForSize(String decoder, Format before, Format now) {
        return decoder.contains(".goldfish.") && (before.width != now.width || before.height != now.height);
    }

    /** Whether the bytes before the buffer's position hold (part of) a picture, not only its settings. */
    static boolean hasPicture(ByteBuffer data) {
        int end = data.position();
        if (end > MAX_SETTINGS) return true;
        boolean settings = false;
        for (int i = nextUnit(data, 0, end); i < end; i = nextUnit(data, i, end)) {
            int type = data.get(i) & 0x1F;
            if (type >= 1 && type <= 5) return true;
            settings |= type >= 6 && type <= 9;
        }
        return !settings; // nothing recognizable: leave it alone
    }

    /**
     * Puts the settings in front of the picture, without the picture's own start mark: there is one already.
     * Skipped when they don't fit, as the decoder has had the same settings before.
     */
    static void prepend(byte[] settings, ByteBuffer data) {
        int end = data.position(), from = 0;
        int first = nextUnit(data, 0, Math.min(end, 16));
        if (first < end && first < 16 && (data.get(first) & 0x1F) == 9) {
            int second = nextUnit(data, first, Math.min(end, first + 16));
            if (second < Math.min(end, first + 16)) from = second - 3; // keeps the next unit's 00 00 01
        }
        int length = end - from;
        if (settings.length + length > data.capacity()) return;
        byte[] picture = new byte[length];
        ByteBuffer read = data.duplicate();
        read.position(from);
        read.get(picture);
        data.clear();
        data.put(settings).put(picture);
    }

    /** The index just after the next 00 00 01 at or after {@code from}, or {@code end}. */
    private static int nextUnit(ByteBuffer data, int from, int end) {
        for (int i = from; i + 3 < end; i++) {
            if (data.get(i) == 0 && data.get(i + 1) == 0 && data.get(i + 2) == 1) return i + 3;
        }
        return end;
    }
}
