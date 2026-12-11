import java.util.*;

/**
 * Custom Trie (prefix tree) used for prefix search.
 * Children are kept in a TreeMap so that words come out in alphabetical order.
 * insert / search / prefix lookup cost O(L) where L = length of the word or prefix,
 * independent of how many words are stored.
 */
public final class Trie {

    private static final class Node {
        final Map<Character, Node> children = new TreeMap<>();
        boolean endOfWord;
    }

    private final Node root = new Node();
    private int wordCount = 0;
    private int nodeCount = 1;

    public void insert(String word) {
        Node cur = root;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            Node next = cur.children.get(c);
            if (next == null) {
                next = new Node();
                cur.children.put(c, next);
                nodeCount++;
            }
            cur = next;
        }
        if (!cur.endOfWord) {
            cur.endOfWord = true;
            wordCount++;
        }
    }

    public boolean contains(String word) {
        Node n = find(word);
        return n != null && n.endOfWord;
    }

    /** All stored words that start with the prefix, in alphabetical order. */
    public List<String> wordsWithPrefix(String prefix) {
        List<String> result = new ArrayList<>();
        Node start = find(prefix);
        if (start != null) collect(start, new StringBuilder(prefix), result);
        return result;
    }

    public void clear() {
        root.children.clear();
        root.endOfWord = false;
        wordCount = 0;
        nodeCount = 1;
    }

    public int wordCount() { return wordCount; }
    public int nodeCount() { return nodeCount; }

    private Node find(String s) {
        Node cur = root;
        for (int i = 0; i < s.length(); i++) {
            cur = cur.children.get(s.charAt(i));
            if (cur == null) return null;
        }
        return cur;
    }

    private void collect(Node node, StringBuilder path, List<String> out) {
        if (node.endOfWord) out.add(path.toString());
        for (Map.Entry<Character, Node> e : node.children.entrySet()) {
            path.append(e.getKey());
            collect(e.getValue(), path, out);
            path.deleteCharAt(path.length() - 1);
        }
    }
}
