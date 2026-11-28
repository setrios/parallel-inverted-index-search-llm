package com.llmsearch.server.index;

// hash table of [term: postings]
// terms that fall into the same bucket kept in a linked list
// not thread-safe 
class TermTable {
    private static final int INITIAL_CAPACITY = 16; // number of buckets, always a power of 2
    private static final double MAX_LOAD = 0.75;    // grow when there are more terms than 3/4 of the buckets

    private static class Entry {
        final String term;
        final int hash;
        final PostingList postings = new PostingList();
        Entry next; // next entry in the same bucket

        Entry(String term, int hash, Entry next) {
            this.term = term;
            this.hash = hash;
            this.next = next;
        }
    }

    private Entry[] buckets = new Entry[INITIAL_CAPACITY];
    private int size = 0; // number of terms

    // segment is picked by the last bits of hashCode(), so in one segment they are the same
    // and most buckets would stay empty. xor with the high bits fixes it
    private static int hash(String term) {
        int h = term.hashCode();
        return h ^ (h >>> 16); // number like [top][top XOR bottom]
    }

    // same as hash % capacity but never negative, as capacity is a power of 2
    private static int bucketIndex(int hash, int capacity) {
        return hash & (capacity - 1);
    }

    private Entry find(String term, int hash) {
        Entry e = buckets[bucketIndex(hash, buckets.length)];
        while (e != null) {
            if (e.hash == hash && e.term.equals(term)) {
                return e;
            }
            e = e.next;
        }
        return null;
    }

    // postings of the term or null if there is no such term
    PostingList get(String term) {
        Entry e = find(term, hash(term));
        return e == null ? null : e.postings;
    }

    // postings of the term, a new empty list is added if there is no such term yet
    PostingList getOrCreate(String term) {
        int h = hash(term);
        Entry e = find(term, h);
        if (e != null) {
            return e.postings;
        }

        int i = bucketIndex(h, buckets.length);
        e = new Entry(term, h, buckets[i]); // new entry goes to the head of the bucket list
        buckets[i] = e;
        size++;
        if (size > buckets.length * MAX_LOAD) {
            resize();
        }
        return e.postings;
    }

    // twice as many buckets, every entry is moved to its new bucket
    // the hash is kept in the entry, so hashCode() is not computed again
    private void resize() {
        Entry[] old = buckets;
        buckets = new Entry[old.length * 2];
        for (int b = 0; b < old.length; b++) {
            Entry e = old[b];
            while (e != null) {
                Entry next = e.next;
                int i = bucketIndex(e.hash, buckets.length);
                e.next = buckets[i];
                buckets[i] = e;
                e = next;
            }
        }
    }

    int size() {
        return size;
    }

    // for tests
    int capacity() {
        return buckets.length;
    }

    // how many buckets have at least one term
    int usedBuckets() {
        int used = 0;
        for (Entry e : buckets) {
            if (e != null) {
                used++;
            }
        }
        return used;
    }
}