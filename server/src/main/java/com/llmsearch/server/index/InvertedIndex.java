package com.llmsearch.server.index;

import java.util.concurrent.locks.ReentrantLock;

// index of [term: postings]
// split into segments, each has own lock and own hash table
// thread-safe
public class InvertedIndex {
    private static class Segment {
        final ReentrantLock lock = new ReentrantLock();
        final TermTable table = new TermTable();
    }
    private final Segment[] segments;

    public InvertedIndex(int segmentCount) {
        if (segmentCount < 1) {
            throw new IllegalArgumentException("segmentCount must be >= 1");
        }

        segments = new Segment[segmentCount];
        for (int i = 0; i < segments.length; i++) {
            segments[i] = new Segment();
        }
    }

    private Segment segmentFor(String term) {
        return segments[Math.floorMod(term.hashCode(), segments.length)];
    }

    public void addPosting(String term, int docId, int frequency) {
        Segment segment = segmentFor(term);
        segment.lock.lock();
        try {
            segment.table.getOrCreate(term).add(docId, frequency); // one posting per term per document (caller passes already counted freq)
        } finally {
            segment.lock.unlock();
        }
    }

    // copy, so the search can use it without the lock
    public Posting[] get(String term) {
        Segment segment = segmentFor(term);
        segment.lock.lock();
        try {
            PostingList list = segment.table.get(term);
            if (list == null) {
                return new Posting[0];
            }
            return list.toArray();
        } finally {
            segment.lock.unlock();
        }
    }

    // number of distinct terms
    public int size() {
        int total = 0;
        for (Segment segment : segments) {
            segment.lock.lock();
            try {
                total += segment.table.size();
            } finally {
                segment.lock.unlock();
            }
        }
        return total;
    }
}