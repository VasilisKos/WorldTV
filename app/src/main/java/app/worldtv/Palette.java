package app.worldtv;

/**
 * The app's colours, in one place for every screen and view. Kept out of MainActivity, which uses
 * media3's unstable API: lint won't let other classes read its fields.
 */
final class Palette {
    private Palette() {}

    /** The page: black, as in Rewind, with only the menu on the left in blue (owner, 2026-12-17). */
    static final int BG = 0xFF08090A,
            /** The menu on the left, and Settings' sections: a deep blue, and its open entry's shade. */
            MENU = 0xFF0D2A52, MENU_ON = 0xFF1A4580,
            /** Counts in the menu: lighter than MUTED, which is too dim on blue. */
            MENU_MUTED = 0xFFB8C7DB,
            /** A chosen pill or button: ACCENT, deeper, so white icons and text stand out. */
            PILL_ON = 0xFF2563EB,
            /** A row's or card's fill; PANEL2 the open entry's shade and a highlighted pill's fill. */
            PANEL = 0xFF181B1F, PANEL2 = 0xFF2A2F36, ACCENT = 0xFF3B82F6,
            TEXT = 0xFFF2F4F5, MUTED = 0xFF8B949E, LOGO_BG = 0xFFDCE1E8,
            /** The tile behind a logo too pale for LOGO_BG (LogoShade): apart from the rows' fills, so the tile still shows. */
            LOGO_DARK_BG = 0xFF3A4556,
            /** The tile behind a logo in pale and middling colours alike, which LOGO_DARK_BG would lose too (LogoShade). */
            LOGO_DEEP_BG = 0xFF1F242C,
            /**
             * Radio in Stats' charts, beside ACCENT for TV (the companion website draws them the same), and the
             * countries you've played something from on Stats' globe.
             */
            RADIO = 0xFFE0A33A,
            /**
             * The highlighted row's fill, under its ACCENT ring: a light blue laid over the row's own surface (a list
             * draws it behind its rows, so logos and text stay clean), so the row is lifted to a clearly lighter surface.
             */
            FOCUS_FILL = 0x505586D5,
            /** The faint border of a label over the picture (badges), so it holds its shape on a bright one. */
            EDGE = alpha(ACCENT, 0x55),
            /** Dims the screen behind a pop-up. */
            SCRIM = 0xB3000000,
            /** The fill of every panel (opaque, so nothing shows between its words; the globe's cards let it through): a surface a little lighter than the page. */
            POPUP = 0xFF131518;

    /** Corner radii, in dp: cards, rows, tiles, fields and the highlight; pop-ups and side panels; pills (chips, tabs, buttons), fully round. */
    static final int RADIUS = 12, RADIUS_LG = 18, PILL = 999;

    /**
     * Text sizes, in sp, by role: one size per kind of text on every screen. TITLE a full page's title (WorldTV,
     * Settings, Stats, Guide…), POPUP_TITLE a pop-up's or side panel's, HEADING a column's or section's heading, MENU
     * the left menu's and Settings' section list's entries, ROW a row's title, VALUE the value at a row's right,
     * HINT the hints under a title and the key hints, SUB a row's second line and the small headings over rows.
     */
    static final int TITLE_SP = 22, POPUP_TITLE_SP = 20, HEADING_SP = 18, MENU_SP = 19, ROW_SP = 16, VALUE_SP = 15,
            HINT_SP = 13, SUB_SP = 12;

    /** The one typeface of titles, headings, row titles and menu entries (body text stays regular): made once, on first use. */
    static final class Type {
        private Type() {}

        static final android.graphics.Typeface MEDIUM = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);
    }

    /** A colour with another opacity (0–255). */
    static int alpha(int color, int alpha) {
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    /** A colour laid over another, as the screen shows it (a see-through top over an opaque bottom gives an opaque colour). */
    static int over(int top, int under) {
        int ta = top >>> 24, ua = under >>> 24;
        int a = ta + ua * (255 - ta) / 255;
        if (a == 0) return 0;
        int out = a << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            int t = top >> shift & 0xFF, u = under >> shift & 0xFF;
            out |= Math.round((t * ta + u * ua * (255 - ta) / 255f) / a) << shift;
        }
        return out;
    }

    /** A colour for a web page's CSS, such as #3B82F6. */
    static String css(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }
}
