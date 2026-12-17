package app.worldtv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.media3.common.Format;

import org.junit.Test;

/** When a pane's next stream has another picture size, which decoders are made afresh (WholePictures.renewForSize). */
public class DecoderSizeTest {
    private static Format size(int width, int height) {
        return new Format.Builder().setWidth(width).setHeight(height).build();
    }

    @Test
    public void theEmulatorsDecoderIsMadeAfreshForAnotherPictureSize() {
        // TRT World (1080p), then 24 Hour Free Movies (720p): on the emulator the 720p picture showed small, top left.
        assertTrue(WholePictures.renewForSize("c2.goldfish.h264.decoder", size(1920, 1080), size(1280, 720)));
        assertTrue(WholePictures.renewForSize("OMX.android.goldfish.h264.decoder", size(1280, 720), size(1920, 1080)));
        assertTrue("only the height changing counts too",
                WholePictures.renewForSize("c2.goldfish.h264.decoder", size(1280, 720), size(1280, 540)));
    }

    @Test
    public void theSameSizeOrARealTvsDecoderKeepsTheQuickReuse() {
        assertFalse(WholePictures.renewForSize("c2.goldfish.h264.decoder", size(1920, 1080), size(1920, 1080)));
        // Fire TV (MediaTek) and the software decoder change size by themselves.
        assertFalse(WholePictures.renewForSize("OMX.MTK.VIDEO.DECODER.AVC", size(1920, 1080), size(1280, 720)));
        assertFalse(WholePictures.renewForSize("c2.android.avc.decoder", size(1920, 1080), size(1280, 720)));
    }
}
