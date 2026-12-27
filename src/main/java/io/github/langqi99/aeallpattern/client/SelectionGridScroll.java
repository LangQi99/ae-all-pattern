package io.github.langqi99.aeallpattern.client;

/**
 * Row-based scroll math for the aggregate pattern selection grid.
 *
 * <p>The grid scrolls by whole rows so every column keeps its position while scrolling; a wheel
 * notch moves one row and a fast (shift) notch moves one visible page.
 */
final class SelectionGridScroll {
    private SelectionGridScroll() {
    }

    static int totalRows(int total, int columns) {
        return columns <= 0 ? 0 : (Math.max(0, total) + columns - 1) / columns;
    }

    static int maxRow(int total, int columns, int visibleRows) {
        return Math.max(0, totalRows(total, columns) - visibleRows);
    }

    static int clampRow(int row, int total, int columns, int visibleRows) {
        return io.github.langqi99.aeallpattern.util.CompatMath.clamp(row, 0, maxRow(total, columns, visibleRows));
    }

    /** A positive wheel delta scrolls up (towards row 0). */
    static int scrollByWheel(
            int row, double wheelDelta, boolean fast, int total, int columns, int visibleRows) {
        if (wheelDelta == 0) {
            return clampRow(row, total, columns, visibleRows);
        }
        int step = fast ? Math.max(1, visibleRows) : 1;
        int direction = wheelDelta > 0 ? -1 : 1;
        return clampRow(row + direction * step, total, columns, visibleRows);
    }

    /** Maps a 0..1 thumb position to a row; the ends map exactly to the first and last row. */
    static int rowForThumb(double relative, int total, int columns, int visibleRows) {
        double clamped = io.github.langqi99.aeallpattern.util.CompatMath.clamp(relative, 0.0, 1.0);
        return (int) Math.round(clamped * maxRow(total, columns, visibleRows));
    }

    static int thumbOffset(
            int row, int trackHeight, int thumbHeight, int total, int columns, int visibleRows) {
        int max = maxRow(total, columns, visibleRows);
        if (max == 0) {
            return 0;
        }
        return (trackHeight - thumbHeight) * clampRow(row, total, columns, visibleRows) / max;
    }

    /**
     * Row to show once a result page arrived: a page the player asked for starts at the top, a page
     * the server refreshed on its own (after a tile click, for example) keeps the current row.
     */
    static int rowAfterResult(int row, boolean requested, int total, int columns, int visibleRows) {
        return requested ? 0 : clampRow(row, total, columns, visibleRows);
    }

    static int rowForEntry(int entryIndex, int columns) {
        return columns <= 0 ? 0 : Math.max(0, entryIndex) / columns;
    }
}
