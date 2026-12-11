import java.util.*;

/**
 * Inverted index:  word -> { documentId -> frequency }   (HashMap of HashMaps)
 * plus a Trie over the vocabulary for prefix search.
 * Documents are added incrementally, so a new file never forces a full rebuild.
 */
public final class InvertedIndex {

    private final Map<String, Map<Integer, Integer>> postings = new HashMap<>();
    private final Map<Integer, Map<String, Integer>> docTermFreq = new HashMap<>();
    private final Trie trie = new Trie();
    private long totalPostings = 0;

    /**
     * Step 1: count word frequencies of the document in a HashMap.
     * Step 2: merge that map into the inverted index (and the Trie for new words).
     * @return number of words that were new to the vocabulary
     */
    public int addDocument(int docId, List<String> tokens) {
        Map<String, Integer> freq = new HashMap<>();
        for (String t : tokens) freq.merge(t, 1, Integer::sum);
        docTermFreq.put(docId, freq);

        int newWords = 0;
        for (Map.Entry<String, Integer> e : freq.entrySet()) {
            Map<Integer, Integer> list = postings.get(e.getKey());
            if (list == null) {
                list = new HashMap<>();
                postings.put(e.getKey(), list);
                trie.insert(e.getKey());
                newWords++;
            }
            list.put(docId, e.getValue());
            totalPostings++;
        }
        return newWords;
    }

    /** docId -> frequency for the term (empty map if the term is unknown). */
    public Map<Integer, Integer> postings(String term) {
        Map<Integer, Integer> p = postings.get(term);
        return p == null ? Collections.emptyMap() : p;
    }

    /** Prefix lookup using the Trie. */
    public List<String> wordsWithPrefixTrie(String prefix) {
        return trie.wordsWithPrefix(prefix);
    }

    /** Prefix lookup WITHOUT a Trie: linear scan over every key of the HashMap. */
    public List<String> wordsWithPrefixScan(String prefix) {
        List<String> out = new ArrayList<>();
        for (String w : postings.keySet()) {
            if (w.startsWith(prefix)) out.add(w);
        }
        Collections.sort(out);
        return out;
    }

    public int totalFrequency(String word) {
        int sum = 0;
        for (int f : postings(word).values()) sum += f;
        return sum;
    }

    public int distinctTerms(int docId) {
        Map<String, Integer> m = docTermFreq.get(docId);
        return m == null ? 0 : m.size();
    }

    /** The n most frequent words of one document (HashMap entries sorted by frequency). */
    public List<Map.Entry<String, Integer>> topKeywords(int docId, int n) {
        Map<String, Integer> m = docTermFreq.getOrDefault(docId, Collections.emptyMap());
        List<Map.Entry<String, Integer>> list = new ArrayList<>(m.entrySet());
        list.sort((a, b) -> b.getValue() != a.getValue().intValue()
                ? Integer.compare(b.getValue(), a.getValue())
                : a.getKey().compareTo(b.getKey()));
        return list.subList(0, Math.min(n, list.size()));
    }

    public int vocabularySize()  { return postings.size(); }
    public long totalPostings()  { return totalPostings; }
    public int trieNodes()       { return trie.nodeCount(); }

    public void clear() {
        postings.clear();
        docTermFreq.clear();
        trie.clear();
        totalPostings = 0;
    }
}
