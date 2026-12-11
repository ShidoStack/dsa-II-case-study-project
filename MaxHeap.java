import java.util.*;

/**
 * Custom binary Max Heap (array based).
 *   - build from a collection (heapify) : O(n)
 *   - insert                            : O(log n)
 *   - extractMax                        : O(log n)
 * Top-K of n items therefore costs O(n + K log n) instead of O(n log n) for a full sort.
 */
public final class MaxHeap<T extends Comparable<T>> {

    private final ArrayList<T> heap;

    public MaxHeap() {
        heap = new ArrayList<>();
    }

    /** Bottom-up heap construction (Floyd's method). */
    public MaxHeap(Collection<? extends T> items) {
        heap = new ArrayList<>(items);
        for (int i = heap.size() / 2 - 1; i >= 0; i--) siftDown(i);
    }

    public int size()        { return heap.size(); }
    public boolean isEmpty() { return heap.isEmpty(); }

    public T peek() {
        if (heap.isEmpty()) throw new NoSuchElementException("heap is empty");
        return heap.get(0);
    }

    public void insert(T item) {
        heap.add(item);
        siftUp(heap.size() - 1);
    }

    public T extractMax() {
        if (heap.isEmpty()) throw new NoSuchElementException("heap is empty");
        T top = heap.get(0);
        T last = heap.remove(heap.size() - 1);
        if (!heap.isEmpty()) {
            heap.set(0, last);
            siftDown(0);
        }
        return top;
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heap.get(i).compareTo(heap.get(parent)) <= 0) break;
            swap(i, parent);
            i = parent;
        }
    }

    private void siftDown(int i) {
        int n = heap.size();
        while (true) {
            int left = 2 * i + 1, right = left + 1, largest = i;
            if (left < n && heap.get(left).compareTo(heap.get(largest)) > 0) largest = left;
            if (right < n && heap.get(right).compareTo(heap.get(largest)) > 0) largest = right;
            if (largest == i) break;
            swap(i, largest);
            i = largest;
        }
    }

    private void swap(int a, int b) {
        T tmp = heap.get(a);
        heap.set(a, heap.get(b));
        heap.set(b, tmp);
    }
}
