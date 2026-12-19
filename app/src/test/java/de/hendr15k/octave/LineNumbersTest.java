package de.hendr15k.octave;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class LineNumbersTest {
    @Test
    public void emptyTextHasOneLine() {
        assertArrayEquals(new int[]{0}, LineNumbers.lineStarts(""));
        assertEquals(1, LineNumbers.lineCount(""));
    }

    @Test
    public void countsLogicalLinesNotWrappedLines() {
        assertEquals(3, LineNumbers.lineCount("a\nb\nc"));
        assertEquals(4, LineNumbers.lineCount("a\nb\nc\n"));
        assertArrayEquals(new int[]{0, 3, 6, 9}, LineNumbers.lineStarts("ab\ncd\nef\n"));
    }

    @Test
    public void crlfCountsLinesAtNewline() {
        assertEquals(2, LineNumbers.lineCount("a\r\nb"));
        assertArrayEquals(new int[]{0, 3}, LineNumbers.lineStarts("a\r\nb"));
    }
}
