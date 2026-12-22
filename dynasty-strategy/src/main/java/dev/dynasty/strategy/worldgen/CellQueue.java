package dev.dynasty.strategy.worldgen;

import java.util.Arrays;

/** Primitive min-heap of grid cells. Ties break on insertion order, which keeps every flood fill deterministic. */
final class CellQueue {
    private double[] key = new double[1024];
    private long[] order = new long[1024];
    private int[] cell = new int[1024];
    private int size;
    private long next;

    boolean isEmpty() {
        return size == 0;
    }

    void clear() {
        size = 0;
    }

    double minKey() {
        return key[0];
    }

    void add(double k, int c) {
        if (size == key.length) {
            key = Arrays.copyOf(key, size * 2);
            order = Arrays.copyOf(order, size * 2);
            cell = Arrays.copyOf(cell, size * 2);
        }
        long o = next++;
        int i = size++;
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (key[p] <= k) {
                break;
            }
            move(p, i);
            i = p;
        }
        set(i, k, o, c);
    }

    int poll() {
        int out = cell[0];
        size--;
        double k = key[size];
        long o = order[size];
        int c = cell[size];
        int i = 0;
        while (true) {
            int l = 2 * i + 1;
            if (l >= size) {
                break;
            }
            if (l + 1 < size && less(l + 1, key[l], order[l])) {
                l++;
            }
            if (!less(l, k, o)) {
                break;
            }
            move(l, i);
            i = l;
        }
        set(i, k, o, c);
        return out;
    }

    private boolean less(int i, double k, long o) {
        return key[i] < k || key[i] == k && order[i] < o;
    }

    private void move(int from, int to) {
        set(to, key[from], order[from], cell[from]);
    }

    private void set(int i, double k, long o, int c) {
        key[i] = k;
        order[i] = o;
        cell[i] = c;
    }
}
