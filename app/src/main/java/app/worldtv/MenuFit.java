package app.worldtv;

/** The left menu fills its pane: its rows share the list's height evenly, so the menu reaches the bottom. */
final class MenuFit {
    private MenuFit() {
    }

    /** Each row's height: the room left for rows shared by them (0 before the list is laid out: rows keep their own). */
    static int rowPx(int roomForRows, int rows) {
        return rows > 0 && roomForRows > 0 ? roomForRows / rows : 0;
    }

    /** The row height, or 0 (rows keep their own height and the list scrolls) when a line of text wouldn't fit in it. */
    static int orNatural(int row, int lineHeight) {
        return row >= lineHeight ? row : 0;
    }
}
