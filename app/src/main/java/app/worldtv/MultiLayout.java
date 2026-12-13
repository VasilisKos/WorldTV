package app.worldtv;

/** Pane indices stay tied to players even when a side stream takes the large slot. */
final class MultiLayout {
    private int main = -1;
    private int lastSide;
    private int splitLastTop;

    boolean focus() { return main >= 0; }
    int largeSlot() { return main; }
    boolean isSide(int slot) { return focus() && slot != main; }

    void select(int largeSlot) {
        main = largeSlot;
        lastSide = 0;
        splitLastTop = 0;
    }

    void remove(int slot) {
        if (slot == main) select(0);
        else if (slot < main) main--;
        lastSide = 0;
    }

    private int sideSlot(int row) {
        return row < main ? row : row + 1;
    }

    int[][] rects(int rw, int rh, int splitCount) {
        if (focus()) {
            int[][] tiles = new int[splitCount][];
            int left = Math.round(rw * 0.72f);
            tiles[main] = new int[]{0, 0, left, rh};
            int rows = splitCount - 1;
            for (int row = 0; row < rows; row++) {
                int y = row * rh / rows;
                tiles[sideSlot(row)] = new int[]{left, y, rw - left, (row + 1) * rh / rows - y};
            }
            return tiles;
        }
        int halfW = rw / 2;
        int halfH = rh / 2;
        int[][] rects;
        if (splitCount == 2) {
            rects = new int[][]{
                    {0, 0, halfW, rh},
                    {halfW, 0, rw - halfW, rh},
            };
        } else if (splitCount == 3) {
            rects = new int[][]{
                    {0, 0, halfW, halfH},
                    {halfW, 0, rw - halfW, halfH},
                    {halfW / 2, halfH, halfW, rh - halfH},
            };
        } else {
            rects = new int[][]{
                    {0, 0, halfW, halfH},
                    {halfW, 0, rw - halfW, halfH},
                    {0, halfH, halfW, rh - halfH},
                    {halfW, halfH, rw - halfW, rh - halfH},
            };
        }
        return rects;
    }

    /** The video height worth decoding for a pane: a little over its size, less when three or four play at once. */
    static int videoHeight(int[] rect, int rootWidth, int splitCount) {
        int h = Math.round(Math.min(rect[2] * 9 / 16f, rect[3]) * 1.35f);
        if (splitCount >= 3 && rect[2] < rootWidth * 0.6f) h = Math.min(h, 576);
        return Math.max(StreamOptions.MIN_HEIGHT, h);
    }

    int move(int splitCount, int cur, int dir) {
        if (focus()) {
            if (cur == main) return dir == 1 ? sideSlot(lastSide) : main;
            int row = cur < main ? cur : cur - 1;
            if (dir == 3) {
                lastSide = row;
                return main;
            }
            if (dir == 0 && row > 0) return sideSlot(row - 1);
            if (dir == 2 && row < splitCount - 2) return sideSlot(row + 1);
            return cur;
        }
        int next = cur;
        if (splitCount == 2) {
            if (dir == 1) next = 1;
            else if (dir == 3) next = 0;
        } else if (splitCount == 3) {
            // Layout: 0 (top-left), 1 (top-right), 2 (bottom-center)
            if (cur == 0) {
                if (dir == 1) next = 1;
                else if (dir == 2) { splitLastTop = 0; next = 2; }
            } else if (cur == 1) {
                if (dir == 3) next = 0;
                else if (dir == 2) { splitLastTop = 1; next = 2; }
            } else {
                if (dir == 0) next = splitLastTop;
                else if (dir == 3) next = 0;
                else if (dir == 1) next = 1;
            }
        } else {
            // 2x2 grid: 0 (top-left), 1 (top-right), 2 (bottom-left), 3 (bottom-right)
            int row = cur / 2, col = cur % 2;
            if (dir == 0 && row == 1) row = 0;
            else if (dir == 2 && row == 0) row = 1;
            else if (dir == 3 && col == 1) col = 0;
            else if (dir == 1 && col == 0) col = 1;
            next = row * 2 + col;
        }
        return next;
    }
}
