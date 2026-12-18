package app.worldtv;

/**
 * Which tile a logo on a see-through background is readable on. A logo is read by its edges, so what counts is how many
 * of them would be lost on a tile: where the drawing ends and the tile begins in nearly the same brightness, as with
 * white (BBC Food), cyan (BBC Drama) or lime letters on the usual light tile. Edges within the drawing show on any
 * tile, so a logo with a background of its own keeps the light one.
 */
final class LogoShade {
    /** Looked at, at most: this many pixels a side, spread over the logo. Enough to tell, cheap for any size. */
    static final int SIDE = 64;
    /** Less opaque than this isn't seen: an empty margin, even with a trace of a shadow in it. */
    private static final int SEEN = 16;
    /** From this opacity on it's part of the drawing; less is a soft edge or a shadow, which tells nothing. */
    private static final int DRAWN = 96;
    /**
     * Contrast, as in the web's accessibility rules (1 none, 21 black on white): under the first an edge is lost, from
     * the second it shows well. Dark on dark is harder to read than its number says, so the dark tile needs more.
     */
    private static final double[] ON_LIGHT = {1.3, 2.0}, ON_DARK = {2.0, 2.6};
    /** An outline around the drawing is at most this thick, of SIDE: behind it, what it surrounds still shows. */
    private static final int OUTLINE = 4;
    /**
     * The share of the edges the dark tile must save, after what it loses itself, to be used instead of the light one,
     * and the share it may lose at most: a logo in lime and navy has a part that's hard to read on either.
     */
    private static final double WORTH_IT = 0.2, MAX_LOST = 0.25;
    /**
     * The deep tile is used when the light one loses at least this share of the edges, and the deep one at most
     * this share of what the light one loses.
     */
    private static final double SHOWS = 0.1, KEPT = 0.25;

    private LogoShade() {
    }

    /**
     * Where the drawing is, without the see-through margins that make it small in its tile.
     * @param argb the picture's pixels, row by row
     * @return left, top, width and height; the whole picture when nothing is drawn
     */
    static int[] drawing(int[] argb, int width, int height) {
        int left = width, top = height, right = -1, bottom = -1;
        for (int y = 0, i = 0; y < height; y++) {
            for (int x = 0; x < width; x++, i++) {
                if (argb[i] >>> 24 < SEEN) continue;
                if (x < left) left = x;
                if (x > right) right = x;
                if (top > y) top = y;
                bottom = y;
            }
        }
        return right < 0 ? new int[]{0, 0, width, height} : new int[]{left, top, right - left + 1, bottom - top + 1};
    }

    /** A picture this close to square, either way, is a cover rather than a banner. */
    private static final double SQUARE = 1.1;

    /**
     * Whether a station's picture is a square solid to its edges, like an album cover (011.fm's House of Hair), so it
     * can fill a square box as album art does: a logo with see-through margins or corners, or one wider or taller than
     * square, keeps a margin, since filling would crop it.
     * @param pixelAt the picture's colour at (x, y), as ARGB
     */
    static boolean fillsSquare(int width, int height, java.util.function.IntBinaryOperator pixelAt) {
        if (width <= 0 || height <= 0 || width > height * SQUARE || height > width * SQUARE) return false;
        for (int i = 0; i < SIDE; i++) { // along the four edges, corners included
            int x = (int) ((long) i * (width - 1) / (SIDE - 1)), y = (int) ((long) i * (height - 1) / (SIDE - 1));
            if (pixelAt.applyAsInt(x, 0) >>> 24 < 255 || pixelAt.applyAsInt(x, height - 1) >>> 24 < 255
                    || pixelAt.applyAsInt(0, y) >>> 24 < 255 || pixelAt.applyAsInt(width - 1, y) >>> 24 < 255) return false;
        }
        return true;
    }

    /**
     * @param argb the picture's pixels, row by row
     * @param width the picture's width
     * @param box the part to look at ({@link #drawing})
     */
    static boolean needsDarkTile(int[] argb, int width, int[] box) {
        return tile(argb, width, box) == DARK_TILE;
    }

    /** The tiles a logo can have: {@link Palette#LOGO_BG}, {@link Palette#LOGO_DARK_BG} and {@link Palette#LOGO_DEEP_BG}. */
    static final int LIGHT_TILE = 0, DARK_TILE = 1, DEEP_TILE = 2;

    /**
     * The tile a logo reads best on. The light one unless the dark one saves enough of it; and for a logo in pale and
     * middling colours alike, which the dark tile loses too (KIIS FM's pale grey FM, magenta KIIS and grey 102.7,
     * owner 2026-12-17), the deep one, when the light tile loses a share of it that shows and the deep one keeps it.
     * @param argb the picture's pixels, row by row
     * @param width the picture's width
     * @param box the part to look at ({@link #drawing})
     */
    static int tile(int[] argb, int width, int[] box) {
        double[] edges = edges(argb, width, box);
        if (edges[0] <= 0) return LIGHT_TILE;
        if (edges[1] - edges[2] >= WORTH_IT * edges[0] && edges[2] <= MAX_LOST * edges[0]) return DARK_TILE;
        if (edges[1] >= SHOWS * edges[0] && edges[3] <= KEPT * edges[1]) return DEEP_TILE;
        return LIGHT_TILE;
    }

    /** @return how many edges the logo has, and how many of them are lost on the light, the dark and the deep tile */
    private static double[] edges(int[] argb, int width, int[] box) {
        int w = Math.min(box[2], SIDE), h = Math.min(box[3], SIDE);
        double[] ink = new double[w * h]; // how bright each pixel is, or -1 where the tile shows through
        for (int y = 0, i = 0; y < h; y++) {
            int row = (box[1] + y * box[3] / h) * width + box[0];
            for (int x = 0; x < w; x++, i++) {
                int p = argb[row + x * box[2] / w];
                ink[i] = p >>> 24 < DRAWN ? -1 : brightness(p);
            }
        }
        double[] edges = new double[4];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (x > 0) edge(ink, i - 1, i, 1, x, w - x, edges);
                if (y > 0) edge(ink, i - w, i, w, y, h - y, edges);
            }
        }
        return edges;
    }

    /**
     * Counts the edge between two neighbours, if there is one.
     * @param step from a to b, and on to the next pixel
     * @param before how many pixels there are up to a, and after from b on, in that direction
     */
    private static void edge(double[] ink, int a, int b, int step, int before, int after, double[] edges) {
        if (ink[a] < 0 && ink[b] < 0) return;
        if (ink[a] >= 0 && ink[b] >= 0) {
            if (contrast(ink[a], ink[b]) >= ON_LIGHT[0]) edges[0]++; // within the drawing: shows on any tile
            return;
        }
        boolean forward = ink[b] >= 0;
        int at = forward ? b : a, in = forward ? step : -step, room = Math.min(OUTLINE, (forward ? after : before) - 1);
        double outer = ink[at], onLight = lost(outer, LIGHT, ON_LIGHT), onDark = lost(outer, DARK, ON_DARK),
                onDeep = lost(outer, DEEP, ON_DARK);
        for (int n = 1; n <= room && onLight + onDark + onDeep > 0; n++) {
            double inner = ink[at + n * in];
            if (inner < 0) break;
            if (contrast(outer, inner) < ON_LIGHT[0]) continue;
            onLight = Math.min(onLight, lost(inner, LIGHT, ON_LIGHT));
            onDark = Math.min(onDark, lost(inner, DARK, ON_DARK));
            onDeep = Math.min(onDeep, lost(inner, DEEP, ON_DARK));
            break;
        }
        edges[0]++;
        edges[1] += onLight;
        edges[2] += onDark;
        edges[3] += onDeep;
    }

    /** How much of an edge is lost on a tile, from 0 (shows well) to 1. */
    private static double lost(double ink, double tile, double[] range) {
        return Math.max(0, Math.min(1, (range[1] - contrast(ink, tile)) / (range[1] - range[0])));
    }

    private static double contrast(double a, double b) {
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    /** How bright a colour looks, from 0 (black) to 1 (white). */
    private static double brightness(int argb) {
        return 0.2126 * LINEAR[argb >> 16 & 0xFF] + 0.7152 * LINEAR[argb >> 8 & 0xFF] + 0.0722 * LINEAR[argb & 0xFF];
    }

    /** The light a screen gives for each value of red, green or blue (sRGB). */
    private static final double[] LINEAR = new double[256];

    static {
        for (int i = 0; i < 256; i++) {
            double v = i / 255.0;
            LINEAR[i] = v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
    }

    private static final double LIGHT = brightness(Palette.LOGO_BG), DARK = brightness(Palette.LOGO_DARK_BG),
            DEEP = brightness(Palette.LOGO_DEEP_BG);
}
