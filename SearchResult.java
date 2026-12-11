import java.util.Map;

/**
 * One ranked hit. Natural ordering: higher score is "greater";
 * on equal score the document with the smaller id is "greater" (stable, deterministic).
 */
public final class SearchResult implements Comparable<SearchResult> {
    public final int docId;
    public final String docName;
    public final int score;                       // sum of frequencies of the matched terms
    public final Map<String, Integer> termFreq;   // term -> frequency in this document

    public SearchResult(int docId, String docName, int score, Map<String, Integer> termFreq) {
        this.docId = docId;
        this.docName = docName;
        this.score = score;
        this.termFreq = termFreq;
    }

    @Override
    public int compareTo(SearchResult other) {
        if (score != other.score) return Integer.compare(score, other.score);
        return Integer.compare(other.docId, docId);
    }
}
