package app.worldtv;

/**
 * The app's colours, in one place for every screen and view. Kept out of MainActivity, which uses
 * media3's unstable API: lint won't let other classes read its fields.
 */
final class Palette {
    private Palette() {}

    static final int BG = 0xFF0D1117, PANEL = 0xFF161B22, PANEL2 = 0xFF243042, ACCENT = 0xFF3B82F6,
            TEXT = 0xFFE6EDF3, MUTED = 0xFF8B949E, GOLD = 0xFFF5C451, LOGO_BG = 0xFFDCE1E8;
}
