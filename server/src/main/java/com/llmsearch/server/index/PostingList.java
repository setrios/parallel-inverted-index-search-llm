package com.llmsearch.server.index;

// postings of one term in two arrays: docIds[i] and frequencies[i] are one posting
// when the arrays are full, they are replaced by arrays of doubled length
// not thread-safe
class PostingList {
    private static final int INITIAL_CAPACITY = 2;

    private int[] docIds = new int[INITIAL_CAPACITY];
    private int[] frequencies = new int[INITIAL_CAPACITY];
    private int size = 0;

    void add(int docId, int frequency) {
        if (size == docIds.length) {
            grow();
        }

        docIds[size] = docId;
        frequencies[size] = frequency;
        size++;
    }

    // growing array doubling size
    private void grow() {
        int[] newDocIds = new int[docIds.length * 2];
        int[] newFrequencies = new int[frequencies.length * 2];
        System.arraycopy(docIds, 0, newDocIds, 0, size);
        System.arraycopy(frequencies, 0, newFrequencies, 0, size);
        docIds = newDocIds;
        frequencies = newFrequencies;
    }

    int size() {
        return size;
    }

    Posting[] toArray() {
        Posting[] result = new Posting[size];
        for (int i = 0; i < size; i++) {
            result[i] = new Posting(docIds[i], frequencies[i]);
        }
        return result;
    }
	
}