package org.justnoone.jme.passengers.nav;

import java.util.Arrays;

/** A priority queue of numbers, cheapest first, that creates no objects: searches add thousands of entries per tick. */
final class CostHeap {

    private double[] costs = new double[256];
    private int[] values = new int[256];
    private int size;

    void clear() {
        size = 0;
    }

    boolean isEmpty() {
        return size == 0;
    }

    double minCost() {
        return costs[0];
    }

    void add(double cost, int value) {
        if (size == costs.length) {
            costs = Arrays.copyOf(costs, size * 2);
            values = Arrays.copyOf(values, size * 2);
        }
        int i = size++;
        while (i > 0) {
            final int parent = (i - 1) / 2;
            if (costs[parent] <= cost) {
                break;
            }
            costs[i] = costs[parent];
            values[i] = values[parent];
            i = parent;
        }
        costs[i] = cost;
        values[i] = value;
    }

    /** Removes the entry with the lowest cost and returns its value. */
    int poll() {
        final int result = values[0];
        final double cost = costs[--size];
        final int value = values[size];
        int i = 0;
        while (true) {
            int child = i * 2 + 1;
            if (child >= size) {
                break;
            }
            if (child + 1 < size && costs[child + 1] < costs[child]) {
                child++;
            }
            if (costs[child] >= cost) {
                break;
            }
            costs[i] = costs[child];
            values[i] = values[child];
            i = child;
        }
        costs[i] = cost;
        values[i] = value;
        return result;
    }
}
