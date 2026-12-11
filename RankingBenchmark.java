import java.util.*;

/**
 * Sorting vs Max Heap for Top-K retrieval on large synthetic result sets.
 * With only a handful of matching documents both are instant; this shows how they scale.
 */
public final class RankingBenchmark {

    public record Row(int n, double sortNanos, double heapNanos) { }

    private RankingBenchmark() { }

    public static List<Row> run(int[] sizes, int k) {
        Random rnd = new Random(204);
        List<Row> rows = new ArrayList<>();
        for (int n : sizes) {
            List<SearchResult> data = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                data.add(new SearchResult(i, "", rnd.nextInt(1_000_000), Collections.emptyMap()));
            }
            int warm = n >= 100_000 ? 1 : 3;
            int reps = n >= 1_000_000 ? 3 : (n >= 100_000 ? 5 : 30);
            double sort = time(() -> SearchEngine.topKSort(data, k), warm, reps);
            double heap = time(() -> SearchEngine.topKHeap(data, k), warm, reps);
            rows.add(new Row(n, sort, heap));
        }
        return rows;
    }

    private static double time(Runnable r, int warm, int reps) {
        for (int i = 0; i < warm; i++) r.run();
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) r.run();
        return (System.nanoTime() - t0) / (double) reps;
    }
}
