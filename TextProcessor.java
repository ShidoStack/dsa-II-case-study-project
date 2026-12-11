import java.util.*;

/**
 * Text pre-processing: lowercase, strip punctuation, split into words,
 * remove stop words and one-letter tokens.
 */
public final class TextProcessor {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "at", "by", "for",
            "with", "from", "as", "is", "are", "was", "were", "be", "been", "being", "it", "its",
            "this", "that", "these", "those", "he", "she", "they", "them", "his", "her", "their",
            "we", "you", "not", "no", "so", "than", "then", "there", "which", "who", "whom", "will",
            "would", "can", "could", "should", "has", "have", "had", "do", "does", "did", "into",
            "about", "also", "more", "most", "such", "only", "each", "other", "all", "any", "some",
            "because", "every", "often", "when", "while", "where", "what", "how", "why", "very", "just",
            "many", "much", "both", "between", "before", "after", "during", "through", "now", "yet",
            "even", "may", "might", "must", "our", "your", "my", "me", "us", "him", "own", "same"));

    private TextProcessor() { }

    /** Lowercases the text and splits it into alphanumeric words (no filtering). */
    public static List<String> splitWords(String text) {
        List<String> words = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            } else if (c == '\'' || c == '\u2019') {
                continue;                       // don't -> dont
            } else if (sb.length() > 0) {
                words.add(sb.toString());
                sb.setLength(0);
            }
        }
        if (sb.length() > 0) words.add(sb.toString());
        return words;
    }

    /** Words that will be indexed: stop words and one-letter tokens removed. */
    public static List<String> tokenize(String text) {
        List<String> all = splitWords(text);
        List<String> kept = new ArrayList<>(all.size());
        for (String w : all) {
            if (!isIgnored(w)) kept.add(w);
        }
        return kept;
    }

    public static boolean isIgnored(String word) {
        return word.length() < 2 || STOP_WORDS.contains(word);
    }

    /** Keeps only letters/digits, lowercased. Used for prefix queries such as "tech*". */
    public static String normalizeToken(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isLetterOrDigit(c)) sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }
}
