package com.llmsearch.server.index;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class TermTableTest {
    private final TermTable table = new TermTable();

    @Test
    public void unknownTermIsNull() {
        table.getOrCreate("cat");

        assertNull(table.get("dog"));
    }

    @Test
    public void sameTermGivesSameList() {
        PostingList first = table.getOrCreate("cat");

        assertSame(first, table.getOrCreate("cat"));
        assertSame(first, table.get("cat"));
        assertEquals(1, table.size());
    }

    @Test
    public void termsWithSameHashCodeAreKeptApart() {
        // "Aa" and "BB" have the same hashCode, so they get into the same bucket
        assertEquals("Aa".hashCode(), "BB".hashCode());

        table.getOrCreate("Aa").add(1, 1);
        table.getOrCreate("BB").add(2, 5);

        assertEquals(2, table.size());
        assertArrayEquals(new Posting[] {new Posting(1, 1)}, table.get("Aa").toArray());
        assertArrayEquals(new Posting[] {new Posting(2, 5)}, table.get("BB").toArray());
    }

    @Test
    public void growsAndKeepsAllTerms() {
        int terms = 100000;
        for (int i = 0; i < terms; i++) {
            table.getOrCreate("word" + i).add(i, 1);
        }

        assertEquals(terms, table.size());
        int capacity = table.capacity();
        assertEquals(0, capacity & (capacity - 1)); // still a power of 2
        assertTrue(terms <= capacity * 0.75);       // grew enough
        for (int i = 0; i < terms; i++) {
            assertArrayEquals(new Posting[] {new Posting(i, 1)}, table.get("word" + i).toArray());
        }
    }

    @Test
    public void termsOfOneSegmentUseManyBuckets() {
        // terms that InvertedIndex with 16 segments puts into the same segment:
        // the lowest 4 bits of their hashCode are the same
        int added = 0;
        for (int i = 0; added < 1000; i++) {
            String term = "word" + i;
            if (Math.floorMod(term.hashCode(), 16) == 0) {
                table.getOrCreate(term);
                added++;
            }
        }

        // 1000 terms -> 2048 buckets. Without mixing the high bits only 2048 / 16 = 128 buckets could be used
        // (now about 450 are used, "word0", "word1", ... have similar hashes, random words use more)
        assertEquals(2048, table.capacity());
        assertTrue(table.usedBuckets() > 300);
    }
}