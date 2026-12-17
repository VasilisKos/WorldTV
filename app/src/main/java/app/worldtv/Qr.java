package app.worldtv;

import android.graphics.Bitmap;

import io.nayuki.qrcodegen.QrCode;

/** QR codes a phone's camera can open, such as the companion website's address. */
final class Qr {
    /** Light squares around the code, which cameras need to find it: 4, as the QR standard asks. */
    static final int BORDER = 4;

    private Qr() {
    }

    /** The code's squares, border included: true for dark. */
    static boolean[][] modules(String text) {
        QrCode code = QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        int n = code.size + BORDER * 2;
        boolean[][] dark = new boolean[n][n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) dark[y][x] = code.getModule(x - BORDER, y - BORDER); // false outside the code
        }
        return dark;
    }

    /** The code as a black-on-white picture at most px wide, each square a whole number of pixels so it stays sharp. */
    static Bitmap bitmap(String text, int px) {
        boolean[][] dark = modules(text);
        int scale = scale(dark.length, px), size = dark.length * scale;
        return Bitmap.createBitmap(pixels(dark, scale), size, size, Bitmap.Config.ARGB_8888);
    }

    /** Pixels per square for n squares in at most px (at least 1). */
    static int scale(int n, int px) {
        return Math.max(1, px / n);
    }

    /** The squares drawn scale pixels each, row by row: black for dark, white for light. */
    static int[] pixels(boolean[][] dark, int scale) {
        int size = dark.length * scale;
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) pixels[y * size + x] = dark[y / scale][x / scale] ? 0xFF000000 : 0xFFFFFFFF;
        }
        return pixels;
    }
}
