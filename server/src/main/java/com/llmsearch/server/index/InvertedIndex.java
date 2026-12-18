package com.llmsearch.server.index;

import java.util.concurrent.locks.ReentrantLock;

// index of [term: postings]
// split into segments, each has own lock and own hash table
// addPosting is thread-safe. get and size are used only after all writes are done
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

    // no lock: reads are done only on already built index, so no writers active while readers come
    public Posting[] get(String term) {
        Segment segment = segmentFor(term);
        PostingList list = segment.table.get(term);
        if (list == null) {
            return new Posting[0];
        }
        return list.toArray();  // copy, so the caller can't change the index
    }

    // no lock: size is evaluated only on already built index
    public int size() {
        int total = 0;
        for (Segment segment : segments) {
            total += segment.table.size();
        }
        return total;
    }
}
