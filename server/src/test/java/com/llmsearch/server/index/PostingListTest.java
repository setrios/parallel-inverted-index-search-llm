package com.llmsearch.server.index;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

public class PostingListTest {
    private final PostingList list = new PostingList();

    @Test
    public void emptyListGivesEmptyArray() {
        assertEquals(0, list.size());
        assertEquals(0, list.toArray().length);
    }

    @Test
    public void keepsOrderWhenGrowing() {
        // starts with 2 places, so it has to grow several times
        for (int i = 0; i < 1000; i++) {
            list.add(i, i * 2);
        }

        Posting[] postings = list.toArray();
        assertEquals(1000, list.size());
        assertEquals(1000, postings.length);
        for (int i = 0; i < 1000; i++) {
            assertEquals(new Posting(i, i * 2), postings[i]);
        }
    }
}
