package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SelectionGridScrollTest {
    @Test
    void noScrollWhenEverythingFits() {
        assertEquals(0, SelectionGridScroll.maxRow(40, 11, 4));
        assertEquals(0, SelectionGridScroll.scrollByWheel(0, -1, false, 40, 11, 4));
    }

    @Test
    void wheelMovesOneRowAndShiftOnePage() {
        assertEquals(1, SelectionGridScroll.scrollByWheel(0, -1, false, 1024, 11, 6));
        assertEquals(6, SelectionGridScroll.scrollByWheel(0, -1, true, 1024, 11, 6));
        assertEquals(0, SelectionGridScroll.scrollByWheel(1, +1, false, 1024, 11, 6));
    }

    @Test
    void lastPartialRowIsReachable() {
        // 100 entries in 11 columns -> 10 rows (last holds one entry); 4 visible -> max row 6
        assertEquals(6, SelectionGridScroll.maxRow(100, 11, 4));
        assertEquals(6, SelectionGridScroll.clampRow(999, 100, 11, 4));
    }

    @Test
    void thumbEndsMapToFirstAndLastRow() {
        assertEquals(0, SelectionGridScroll.rowForThumb(0.0, 1024, 11, 6));
        assertEquals(SelectionGridScroll.maxRow(1024, 11, 6),
                SelectionGridScroll.rowForThumb(1.0, 1024, 11, 6));
        assertEquals(0, SelectionGridScroll.rowForThumb(-0.3, 1024, 11, 6));
    }

    @Test
    void reflowKeepsFirstVisibleEntry() {
        int firstEntry = 5 * 11;
        int row = SelectionGridScroll.rowForEntry(firstEntry, 8);
        assertEquals(6, row);
        assertEquals(row, SelectionGridScroll.clampRow(row, 1024, 8, 6));
    }

    @Test
    void thumbOffsetSpansTrack() {
        int max = SelectionGridScroll.maxRow(1024, 11, 6);
        assertEquals(0, SelectionGridScroll.thumbOffset(0, 107, 12, 1024, 11, 6));
        assertEquals(107 - 12, SelectionGridScroll.thumbOffset(max, 107, 12, 1024, 11, 6));
    }

    @Test
    void requestedPageStartsAtTheTop() {
        assertEquals(0, SelectionGridScroll.rowAfterResult(20, true, 1024, 11, 6));
    }

    @Test
    void refreshedPageKeepsTheRow() {
        // The server re-sends the current page after every tile click.
        assertEquals(20, SelectionGridScroll.rowAfterResult(20, false, 1024, 11, 6));
    }

    @Test
    void refreshedPageWithFewerEntriesClampsTheRow() {
        assertEquals(6, SelectionGridScroll.rowAfterResult(20, false, 100, 11, 4));
    }
}
