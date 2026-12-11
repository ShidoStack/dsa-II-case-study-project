import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Core engine. Three ways to answer the same query are implemented so they can be compared:
 *   1. Full scan, reading every file from disk      (the "normal" search)
 *   2. Full scan over text already held in memory
 *   3. Inverted index lookup (+ Trie for prefix queries)
 * Matching documents are ranked with a Max Heap (Top-K) and, for comparison, with a full sort.
 */
public final class SearchEngine {

    public enum Mode { AND, OR }

    public static final int TOP_K = 5;

    // ------------------------------------------------------------------ data holders
    public record Timed<T>(T value, double nanos, int reps) { }
    public record WordStat(String word, int totalFreq, int docCount) { }
    public record IndexStats(int documents, int vocabulary, long postings, long words, double nanos) { }
    public record AddResult(Document doc, double nanos, int newWords) { }

    /** Everything the UI needs to print one search report. */
    public static final class SearchReport {
        public String kind;                 // "keyword" or "prefix"
        public String query;
        public Mode mode;
        public List<String> terms = new ArrayList<>();
        public List<String> ignored = new ArrayList<>();
        public List<String> unknown = new ArrayList<>();
        public Timed<List<SearchResult>> disk, memory, index, heapTop, sortTop;
        public Timed<List<String>> trieWords, hashWords;     // prefix search only
        public List<WordStat> words = new ArrayList<>();      // prefix search only
        public boolean consistent;
        public int indexTouched;
        public int totalMatches;
        public int totalDocs;
        public long totalWords;
    }

    // ------------------------------------------------------------------ state
    private final Path dbDir;
    private final Path extraDir;
    private final Map<Integer, Document> docs = new LinkedHashMap<>();
    private final InvertedIndex index = new InvertedIndex();
    private int nextId = 1;
    private long totalWords = 0;

    public SearchEngine(Path dbDir, Path extraDir) {
        this.dbDir = dbDir;
        this.extraDir = extraDir;
    }

    // ------------------------------------------------------------------ database management
    /** Clears the index and indexes every .txt file currently in the database folder. */
    public IndexStats rebuild() throws IOException {
        docs.clear();
        index.clear();
        nextId = 1;
        totalWords = 0;
        long start = System.nanoTime();
        for (Path p : listTxt(dbDir)) indexFile(p);
        double nanos = System.nanoTime() - start;
        return new IndexStats(docs.size(), index.vocabularySize(), index.totalPostings(), totalWords, nanos);
    }

    /** Files in database_extra that are not yet in the database folder. */
    public List<Path> pendingExtraFiles() throws IOException {
        List<Path> pending = new ArrayList<>();
        if (!Files.isDirectory(extraDir)) return pending;
        for (Path p : listTxt(extraDir)) {
            if (!Files.exists(dbDir.resolve(p.getFileName()))) pending.add(p);
        }
        return pending;
    }

    /** Files that came from database_extra and now sit in the database folder. */
    public List<Path> addedFiles() throws IOException {
        List<Path> added = new ArrayList<>();
        if (!Files.isDirectory(extraDir)) return added;
        for (Path p : listTxt(extraDir)) {
            Path inDb = dbDir.resolve(p.getFileName());
            if (Files.exists(inDb)) added.add(inDb);
        }
        return added;
    }

    /**
     * Copies the file into the database folder under the SAME name (a new file, never merged
     * into an existing one) and indexes only that file (incremental indexing).
     */
    public AddResult addFile(Path source) throws IOException {
        Path target = dbDir.resolve(source.getFileName());
        if (Files.exists(target)) {
            throw new IllegalStateException(source.getFileName() + " is already in the database folder.");
        }
        Files.copy(source, target);
        int vocabBefore = index.vocabularySize();
        long start = System.nanoTime();
        Document d = indexFile(target);
        double nanos = System.nanoTime() - start;
        return new AddResult(d, nanos, index.vocabularySize() - vocabBefore);
    }

    /** Deletes the files that were added from database_extra and rebuilds the index. */
    public int resetDemo() throws IOException {
        List<Path> added = addedFiles();
        for (Path p : added) Files.deleteIfExists(p);
        rebuild();
        return added.size();
    }

    private Document indexFile(Path path) throws IOException {
        String text = readFile(path);
        List<String> tokens = TextProcessor.tokenize(text);
        Document d = new Document(nextId++, path.getFileName().toString(), path, text, tokens.size());
        docs.put(d.id, d);
        index.addDocument(d.id, tokens);
        totalWords += tokens.size();
        return d;
    }

    /**
     * Silent warm-up so the first timed search is not distorted by JVM start-up
     * (class loading, JIT compilation, cold OS file cache). Results are discarded.
     */
    public void warmUp() {
        if (docs.isEmpty()) return;
        List<String> sample = List.of("data", "technology");
        for (int i = 0; i < 4; i++) scanTerms(sample, Mode.OR, true);
        for (int i = 0; i < 30; i++) {
            scanTerms(sample, Mode.OR, false);
            scanPrefix("tech", false);
        }
        for (int i = 0; i < 3000; i++) {
            indexedSearch(sample, Mode.AND);
            indexedPrefix("tech");
            index.wordsWithPrefixScan("tech");
            topKHeap(indexedSearch(sample, Mode.OR), TOP_K);
        }
    }

    // ------------------------------------------------------------------ accessors
    public Collection<Document> documents()  { return docs.values(); }
    public int docCount()                    { return docs.size(); }
    public long totalWords()                 { return totalWords; }
    public int vocabularySize()              { return index.vocabularySize(); }
    public long totalPostings()              { return index.totalPostings(); }
    public int trieNodes()                   { return index.trieNodes(); }
    public int distinctTerms(int docId)      { return index.distinctTerms(docId); }

    public List<Map.Entry<String, Integer>> topKeywords(int docId, int n) {
        return index.topKeywords(docId, n);
    }

    /** Finds a document by numeric id or by file name (with or without .txt). */
    public Document findDocument(String key) {
        String k = key.trim().toLowerCase();
        try {
            Document byId = docs.get(Integer.parseInt(k));
            if (byId != null) return byId;
        } catch (NumberFormatException ignored) { }
        for (Document d : docs.values()) {
            String n = d.fileName.toLowerCase();
            if (n.equals(k) || n.equals(k + ".txt")) return d;
        }
        return null;
    }

    // ------------------------------------------------------------------ keyword search
    public SearchReport search(String raw, Mode mode) {
        SearchReport r = new SearchReport();
        r.kind = "keyword";
        r.query = raw.trim();
        r.mode = mode;
        r.totalDocs = docs.size();
        r.totalWords = totalWords;

        for (String w : TextProcessor.splitWords(raw)) {
            if (TextProcessor.isIgnored(w)) {
                if (!r.ignored.contains(w)) r.ignored.add(w);
            } else if (!r.terms.contains(w)) {
                r.terms.add(w);
            }
        }
        for (String t : r.terms) {
            if (index.postings(t).isEmpty()) r.unknown.add(t);
        }
        if (r.terms.isEmpty()) return r;

        final List<String> terms = r.terms;
        r.disk   = measure(() -> scanTerms(terms, mode, true), 2, 5);
        r.memory = measure(() -> scanTerms(terms, mode, false), 5, 30);
        r.index  = measure(() -> indexedSearch(terms, mode), 500, 2000);

        r.consistent = sameScores(r.disk.value(), r.memory.value())
                && sameScores(r.memory.value(), r.index.value());
        for (String t : terms) r.indexTouched += index.postings(t).size();
        r.totalMatches = r.index.value().size();
        rank(r, r.index.value());
        return r;
    }

    // ------------------------------------------------------------------ prefix search
    public SearchReport searchPrefix(String raw) {
        SearchReport r = new SearchReport();
        r.kind = "prefix";
        r.query = TextProcessor.normalizeToken(raw);
        r.mode = Mode.OR;
        r.totalDocs = docs.size();
        r.totalWords = totalWords;
        if (r.query.isEmpty()) return r;

        final String p = r.query;
        r.trieWords = measure(() -> index.wordsWithPrefixTrie(p), 300, 1000);
        r.hashWords = measure(() -> index.wordsWithPrefixScan(p), 300, 1000);

        for (String w : r.trieWords.value()) {
            r.words.add(new WordStat(w, index.totalFrequency(w), index.postings(w).size()));
            r.indexTouched += index.postings(w).size();
        }
        r.words.sort((a, b) -> b.totalFreq() != a.totalFreq()
                ? Integer.compare(b.totalFreq(), a.totalFreq()) : a.word().compareTo(b.word()));

        r.disk   = measure(() -> scanPrefix(p, true), 2, 5);
        r.memory = measure(() -> scanPrefix(p, false), 5, 30);
        r.index  = measure(() -> indexedPrefix(p), 500, 2000);

        r.consistent = r.trieWords.value().equals(r.hashWords.value())
                && sameScores(r.disk.value(), r.memory.value())
                && sameScores(r.memory.value(), r.index.value());
        r.totalMatches = r.index.value().size();
        rank(r, r.index.value());
        return r;
    }

    // ------------------------------------------------------------------ retrieval methods
    /** METHOD 3: inverted index. HashMap lookups + Set intersection (AND) / union (OR). */
    private List<SearchResult> indexedSearch(List<String> terms, Mode mode) {
        List<Map<Integer, Integer>> lists = new ArrayList<>();
        for (String t : terms) lists.add(index.postings(t));

        Set<Integer> candidates = new HashSet<>();
        if (mode == Mode.AND) {
            List<Map<Integer, Integer>> bySize = new ArrayList<>(lists);
            bySize.sort(Comparator.comparingInt(Map::size));          // start from the rarest term
            candidates.addAll(bySize.get(0).keySet());
            for (int i = 1; i < bySize.size() && !candidates.isEmpty(); i++) {
                candidates.retainAll(bySize.get(i).keySet());          // set intersection
            }
        } else {
            for (Map<Integer, Integer> m : lists) candidates.addAll(m.keySet());   // set union
        }

        List<SearchResult> results = new ArrayList<>(candidates.size());
        for (int id : candidates) {
            Map<String, Integer> tf = new LinkedHashMap<>();
            int score = 0;
            for (int i = 0; i < terms.size(); i++) {
                int f = lists.get(i).getOrDefault(id, 0);
                if (f > 0) tf.put(terms.get(i), f);
                score += f;
            }
            results.add(new SearchResult(id, docs.get(id).fileName, score, tf));
        }
        return results;
    }

    /** METHODS 1 and 2: scan every document, tokenize it and count the query terms. */
    private List<SearchResult> scanTerms(List<String> terms, Mode mode, boolean fromDisk) {
        List<SearchResult> results = new ArrayList<>();
        for (Document d : docs.values()) {
            List<String> tokens = TextProcessor.tokenize(fromDisk ? readFile(d.path) : d.text);
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (String t : terms) counts.put(t, 0);
            for (String tok : tokens) {
                Integer c = counts.get(tok);
                if (c != null) counts.put(tok, c + 1);
            }
            int score = 0, present = 0;
            Map<String, Integer> tf = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() > 0) { present++; tf.put(e.getKey(), e.getValue()); score += e.getValue(); }
            }
            boolean ok = (mode == Mode.AND) ? present == terms.size() : present > 0;
            if (ok) results.add(new SearchResult(d.id, d.fileName, score, tf));
        }
        return results;
    }

    private List<SearchResult> indexedPrefix(String prefix) {
        List<String> words = index.wordsWithPrefixTrie(prefix);          // Trie
        Map<Integer, Map<String, Integer>> perDoc = new HashMap<>();
        for (String w : words) {
            for (Map.Entry<Integer, Integer> e : index.postings(w).entrySet()) {
                perDoc.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()).put(w, e.getValue());
            }
        }
        List<SearchResult> results = new ArrayList<>(perDoc.size());
        for (Map.Entry<Integer, Map<String, Integer>> e : perDoc.entrySet()) {
            int score = 0;
            for (int f : e.getValue().values()) score += f;
            results.add(new SearchResult(e.getKey(), docs.get(e.getKey()).fileName, score, e.getValue()));
        }
        return results;
    }

    private List<SearchResult> scanPrefix(String prefix, boolean fromDisk) {
        List<SearchResult> results = new ArrayList<>();
        for (Document d : docs.values()) {
            List<String> tokens = TextProcessor.tokenize(fromDisk ? readFile(d.path) : d.text);
            Map<String, Integer> hits = new LinkedHashMap<>();
            for (String tok : tokens) {
                if (tok.startsWith(prefix)) hits.merge(tok, 1, Integer::sum);
            }
            if (!hits.isEmpty()) {
                int score = 0;
                for (int f : hits.values()) score += f;
                results.add(new SearchResult(d.id, d.fileName, score, hits));
            }
        }
        return results;
    }

    // ------------------------------------------------------------------ ranking
    private void rank(SearchReport r, List<SearchResult> matches) {
        r.heapTop = measure(() -> topKHeap(matches, TOP_K), 500, 2000);
        r.sortTop = measure(() -> topKSort(matches, TOP_K), 500, 2000);
    }

    /** Max Heap: heapify O(n), then K extractions O(K log n). */
    public static List<SearchResult> topKHeap(List<SearchResult> matches, int k) {
        MaxHeap<SearchResult> heap = new MaxHeap<>(matches);
        List<SearchResult> top = new ArrayList<>();
        for (int i = 0; i < k && !heap.isEmpty(); i++) top.add(heap.extractMax());
        return top;
    }

    /** Sorting: O(n log n) on all matches, then take the first K. */
    public static List<SearchResult> topKSort(List<SearchResult> matches, int k) {
        List<SearchResult> copy = new ArrayList<>(matches);
        copy.sort(Collections.reverseOrder());
        return new ArrayList<>(copy.subList(0, Math.min(k, copy.size())));
    }

    // ------------------------------------------------------------------ helpers
    private static boolean sameScores(List<SearchResult> a, List<SearchResult> b) {
        return scoreMap(a).equals(scoreMap(b));
    }

    private static Map<Integer, Integer> scoreMap(List<SearchResult> list) {
        Map<Integer, Integer> m = new HashMap<>();
        for (SearchResult s : list) m.put(s.docId, s.score);
        return m;
    }

    /** Runs the task `warmup` times (ignored), then `reps` times, and returns the average. */
    private static <T> Timed<T> measure(Supplier<T> task, int warmup, int reps) {
        T result = null;
        for (int i = 0; i < warmup; i++) result = task.get();
        long t0 = System.nanoTime();
        for (int i = 0; i < reps; i++) result = task.get();
        long t1 = System.nanoTime();
        return new Timed<>(result, (t1 - t0) / (double) reps, reps);
    }

    private static List<Path> listTxt(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase().endsWith(".txt"))
                    .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase()))
                    .toList();
        }
    }

    private static String readFile(Path p) {
        try {
            return new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
