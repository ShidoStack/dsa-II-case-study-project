import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Command-line interface: menus, tables and reports. Contains no search logic. */
public final class ConsoleUI {

    // ---------------------------------------------------------------- styling
    private static final boolean COLOR = System.getenv("NO_COLOR") == null;
    private static final String RESET = "\u001B[0m";
    private static final String BOLD = "\u001B[1m";
    private static final String DIM = "\u001B[2m";
    private static final String MAROON = "\u001B[38;5;124m";
    private static final String GREEN = "\u001B[38;5;34m";
    private static final String YELLOW = "\u001B[38;5;178m";
    private static final String RED = "\u001B[38;5;160m";
    private static final int WIDTH = 78;

    private record LogEntry(int docs, String type, String query, String mode,
                            double diskNs, double memNs, double indexNs) { }

    private static class EndOfInput extends RuntimeException { }

    // ---------------------------------------------------------------- state
    private final SearchEngine engine;
    private final Path logFile;
    private final PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    private final Scanner in = new Scanner(System.in);
    private final List<LogEntry> log = new ArrayList<>();
    private SearchEngine.Mode mode = SearchEngine.Mode.AND;
    private Runnable lastSearch = null;

    public ConsoleUI(SearchEngine engine, Path baseDir) {
        this.engine = engine;
        this.logFile = baseDir.resolve("search_log.csv");
    }

    // ---------------------------------------------------------------- main loop
    public void run() {
        try {
            banner();
            initCsv();
            reloadIndex(true);
            while (true) {
                statusBar();
                menu();
                String choice = ask("Choose an option > ").trim();
                try {
                    if (!dispatch(choice)) break;
                } catch (IOException | UncheckedIOException e) {
                    error("File error: " + e.getMessage());
                } catch (IllegalStateException e) {
                    error(e.getMessage());
                }
            }
        } catch (EndOfInput e) {
            // input closed - just leave
        }
        println("");
        println(c(MAROON + BOLD, "  Goodbye! Search log saved to: ") + logFile.getFileName());
        println("");
    }

    private boolean dispatch(String choice) throws IOException {
        switch (choice) {
            case "1" -> keywordSearch();
            case "2" -> prefixSearch();
            case "3" -> rerun();
            case "4" -> addNextFile();
            case "5" -> overview();
            case "6" -> topKeywords();
            case "7" -> scalingLog();
            case "8" -> rankingBenchmark();
            case "9" -> toggleMode();
            case "10" -> resetDemo();
            case "11" -> reloadIndex(false);
            case "0" -> { return false; }
            default -> warn("Invalid option. Please enter a number from the menu.");
        }
        return true;
    }

    // ---------------------------------------------------------------- menu actions
    private void keywordSearch() {
        String q = ask("Enter keywords (" + mode + " mode) > ").trim();
        if (q.isEmpty()) { warn("Nothing entered."); return; }
        final SearchEngine.Mode m = mode;
        runKeyword(q, m);
    }

    private void runKeyword(String q, SearchEngine.Mode m) {
        lastSearch = () -> runKeyword(q, m);
        println("  " + c(DIM, "Searching with three methods, please wait..."));
        SearchEngine.SearchReport r = engine.search(q, m);
        if (r.terms.isEmpty()) {
            warn("The query contains only stop words / one-letter words. Try meaningful keywords.");
            return;
        }
        printKeywordReport(r);
        record(r);
    }

    private void prefixSearch() {
        String p = ask("Enter prefix, e.g. tech or econ > ").trim();
        if (TextProcessor.normalizeToken(p).isEmpty()) { warn("Nothing entered."); return; }
        runPrefix(p);
    }

    private void runPrefix(String p) {
        lastSearch = () -> runPrefix(p);
        println("  " + c(DIM, "Searching with three methods, please wait..."));
        SearchEngine.SearchReport r = engine.searchPrefix(p);
        printPrefixReport(r);
        record(r);
    }

    private void rerun() {
        if (lastSearch == null) { warn("No previous search yet. Use option 1 or 2 first."); return; }
        lastSearch.run();
    }

    private void addNextFile() throws IOException {
        List<Path> pending = engine.pendingExtraFiles();
        section("ADD FILE FROM database_extra");
        if (pending.isEmpty()) {
            info("No files left in database_extra. Use option 10 to reset the demo.");
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < pending.size(); i++) {
            rows.add(new String[]{String.valueOf(i + 1), pending.get(i).getFileName().toString(),
                    String.format("%.1f KB", Files.size(pending.get(i)) / 1024.0)});
        }
        table(new String[]{"No.", "File waiting", "Size"}, rows, new boolean[]{true, false, true}, -1);

        String s = ask("Enter number to add (Enter = 1, 0 = cancel) > ").trim();
        int pick;
        if (s.isEmpty()) pick = 1;
        else {
            try { pick = Integer.parseInt(s); } catch (NumberFormatException e) { warn("Invalid number."); return; }
        }
        if (pick == 0) { info("Cancelled."); return; }
        if (pick < 1 || pick > pending.size()) { warn("Number out of range."); return; }

        SearchEngine.AddResult res = engine.addFile(pending.get(pick - 1));
        println("");
        println("  " + c(GREEN + BOLD, "File added and indexed incrementally."));
        kv("File", res.doc().fileName + "  (copied into database/)");
        kv("Indexed words", fmtInt(res.doc().indexedWords));
        kv("New vocabulary words", fmtInt(res.newWords()));
        kv("Indexing time (this file)", fmtTime(res.nanos()));
        kv("Database now", engine.docCount() + " documents, " + fmtInt(engine.totalWords()) + " indexed words");
        info("Tip: choose option 3 to re-run your last search and watch how the timings change.");
    }

    private void overview() {
        section("INDEX OVERVIEW");
        kv("Documents", String.valueOf(engine.docCount()));
        kv("Indexed words (total)", fmtInt(engine.totalWords()));
        kv("Vocabulary (unique words)", fmtInt(engine.vocabularySize()));
        kv("Inverted index entries", fmtInt(engine.totalPostings()) + "  (word -> document postings)");
        kv("Trie nodes", fmtInt(engine.trieNodes()));
        println("");
        List<String[]> rows = new ArrayList<>();
        for (Document d : engine.documents()) {
            rows.add(new String[]{String.valueOf(d.id), d.fileName, fmtInt(d.indexedWords),
                    fmtInt(engine.distinctTerms(d.id))});
        }
        table(new String[]{"ID", "Document", "Indexed words", "Unique words"}, rows,
                new boolean[]{true, false, true, true}, -1);
    }

    private void topKeywords() {
        String key = ask("Document id or file name (e.g. 3 or cricket) > ").trim();
        Document d = engine.findDocument(key);
        if (d == null) { warn("Document not found."); return; }
        List<Map.Entry<String, Integer>> top = engine.topKeywords(d.id, 10);
        section("TOP KEYWORDS  -  " + d.fileName);
        int max = top.isEmpty() ? 1 : top.get(0).getValue();
        List<String[]> rows = new ArrayList<>();
        int rank = 1;
        for (Map.Entry<String, Integer> e : top) {
            int bar = Math.max(1, (int) Math.round(24.0 * e.getValue() / max));
            rows.add(new String[]{String.valueOf(rank++), e.getKey(), String.valueOf(e.getValue()), "█".repeat(bar)});
        }
        table(new String[]{"#", "Keyword", "Frequency", "Bar"}, rows, new boolean[]{true, false, true, false}, -1);
        info("Built from the per-document HashMap (word -> frequency).");
    }

    private void scalingLog() {
        section("SCALING LOG  -  search time vs. number of documents");
        if (log.isEmpty()) { info("No searches yet. Run a few searches while adding files."); return; }
        List<String[]> rows = new ArrayList<>();
        int i = 1;
        for (LogEntry e : log) {
            rows.add(new String[]{String.valueOf(i++), String.valueOf(e.docs()), e.type(), clip(e.query(), 18),
                    fmtTime(e.diskNs()), fmtTime(e.memNs()), fmtTime(e.indexNs()),
                    fmtRatio(e.diskNs() / Math.max(1.0, e.indexNs()))});
        }
        table(new String[]{"#", "Docs", "Type", "Query", "Disk scan", "Memory scan", "Inv. index", "Speedup"},
                rows, new boolean[]{true, true, false, false, true, true, true, true}, -1);
        info("Every search is also saved to " + logFile.getFileName() + " (handy for graphs in the report).");
    }

    private void rankingBenchmark() {
        section("RANKING BENCHMARK  -  full sort vs Max Heap (Top-" + SearchEngine.TOP_K + ")");
        info("Generating synthetic result sets and timing both methods (takes a few seconds)...");
        List<RankingBenchmark.Row> rows = RankingBenchmark.run(new int[]{1_000, 10_000, 100_000, 1_000_000},
                SearchEngine.TOP_K);
        List<String[]> out2 = new ArrayList<>();
        for (RankingBenchmark.Row r : rows) {
            out2.add(new String[]{fmtInt(r.n()), fmtTime(r.sortNanos()), fmtTime(r.heapNanos()),
                    fmtRatio(r.sortNanos() / Math.max(1.0, r.heapNanos()))});
        }
        table(new String[]{"Matching docs (n)", "Full sort O(n log n)", "Max Heap O(n + K log n)", "Heap speedup"},
                out2, new boolean[]{true, true, true, true}, -1);
        info("For a handful of matches both are instant; the heap wins as the result set grows.");
    }

    private void toggleMode() {
        mode = (mode == SearchEngine.Mode.AND) ? SearchEngine.Mode.OR : SearchEngine.Mode.AND;
        info("Multi-keyword mode is now " + mode + (mode == SearchEngine.Mode.AND
                ? "  (document must contain ALL keywords)" : "  (document may contain ANY keyword)"));
    }

    private void resetDemo() throws IOException {
        List<Path> added = engine.addedFiles();
        if (added.isEmpty()) { info("Nothing to reset - no files from database_extra are in the database."); return; }
        String a = ask("This deletes " + added.size() + " added file(s) from database/ and re-indexes. Continue? (y/n) > ");
        if (!a.trim().equalsIgnoreCase("y")) { info("Cancelled."); return; }
        int n = engine.resetDemo();
        log.clear();
        initCsv();
        lastSearch = null;
        info("Removed " + n + " file(s). Database is back to " + engine.docCount() + " documents.");
    }

    private void reloadIndex(boolean first) {
        try {
            SearchEngine.IndexStats s = engine.rebuild();
            if (first) engine.warmUp();
            if (!first) section("INDEX REBUILT");
            println("  " + c(GREEN + BOLD, "Indexed ") + s.documents() + " documents, "
                    + fmtInt(s.words()) + " words, " + fmtInt(s.vocabulary()) + " unique terms in "
                    + fmtTime(s.nanos()) + ".");
        } catch (IOException e) {
            error("Could not read the database folder: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- report printing
    private void printKeywordReport(SearchEngine.SearchReport r) {
        section("SEARCH REPORT  -  KEYWORD SEARCH");
        kv("Query", "\"" + r.query + "\"");
        kv("Mode", r.mode + (r.terms.size() > 1 ? (r.mode == SearchEngine.Mode.AND
                ? "  (document must contain ALL keywords)" : "  (document may contain ANY keyword)")
                : "  (single keyword)"));
        kv("Keywords used", String.join(", ", r.terms));
        if (!r.ignored.isEmpty()) kv("Ignored (stop words)", String.join(", ", r.ignored));
        if (!r.unknown.isEmpty()) kv("Not in any document", String.join(", ", r.unknown));
        kv("Database", r.totalDocs + " documents, " + fmtInt(r.totalWords) + " indexed words");

        println("");
        println("  " + c(BOLD, "Retrieval time comparison"));
        int nl = r.terms.size();
        printTimingTable(r,
                r.totalDocs + " files, " + fmtInt(r.totalWords) + " words",
                r.totalDocs + " texts, " + fmtInt(r.totalWords) + " words",
                nl + (nl == 1 ? " list, " : " lists, ") + r.indexTouched + " entries");
        printSpeedup(r);
        printRanking(r);
    }

    private void printPrefixReport(SearchEngine.SearchReport r) {
        section("SEARCH REPORT  -  PREFIX SEARCH (TRIE)");
        kv("Prefix", "\"" + r.query + "*\"");
        kv("Database", r.totalDocs + " documents, " + fmtInt(r.totalWords) + " indexed words");

        println("");
        println("  " + c(BOLD, "Step 1 - finding the words that start with the prefix"));
        List<String[]> w = new ArrayList<>();
        w.add(new String[]{"Trie prefix traversal", fmtTime(r.trieWords.nanos()),
                String.valueOf(r.trieWords.value().size())});
        w.add(new String[]{"HashMap key scan (no Trie)", fmtTime(r.hashWords.nanos()),
                String.valueOf(r.hashWords.value().size())});
        int fast = r.trieWords.nanos() <= r.hashWords.nanos() ? 0 : 1;
        table(new String[]{"Method", "Avg time", "Words found"}, w, new boolean[]{false, true, true}, fast);
        println("  " + c(DIM, "Vocabulary size: " + fmtInt(engine.vocabularySize()) + " words. The Trie cost depends on the prefix"));
        println("  " + c(DIM, "length; the key scan must test every word in the vocabulary."));

        if (r.words.isEmpty()) {
            warn("No word in the database starts with \"" + r.query + "\".");
            return;
        }
        println("");
        println("  " + c(BOLD, "Matched words"));
        List<String[]> mw = new ArrayList<>();
        int shown = Math.min(12, r.words.size());
        for (int i = 0; i < shown; i++) {
            SearchEngine.WordStat ws = r.words.get(i);
            mw.add(new String[]{ws.word(), String.valueOf(ws.totalFreq()), String.valueOf(ws.docCount())});
        }
        table(new String[]{"Word", "Total frequency", "In documents"}, mw, new boolean[]{false, true, true}, -1);
        if (r.words.size() > shown) info("... and " + (r.words.size() - shown) + " more words.");

        println("");
        println("  " + c(BOLD, "Step 2 - retrieving the documents (score = total frequency of matched words)"));
        printTimingTable(r,
                r.totalDocs + " files, " + fmtInt(r.totalWords) + " words",
                r.totalDocs + " texts, " + fmtInt(r.totalWords) + " words",
                "Trie + " + r.words.size() + (r.words.size() == 1 ? " list, " : " lists, ") + r.indexTouched + " entries");
        printSpeedup(r);
        printRanking(r);
    }

    private void printTimingTable(SearchEngine.SearchReport r, String diskWork, String memWork, String idxWork) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Normal search: full scan (disk)", fmtTime(r.disk.nanos()), diskWork,
                String.valueOf(r.disk.value().size())});
        rows.add(new String[]{"Full scan (in-memory text)", fmtTime(r.memory.nanos()), memWork,
                String.valueOf(r.memory.value().size())});
        rows.add(new String[]{"Inverted index search", fmtTime(r.index.nanos()), idxWork,
                String.valueOf(r.index.value().size())});
        table(new String[]{"Method", "Avg time", "Work done", "Matches"}, rows,
                new boolean[]{false, true, false, true}, 2);
    }

    private void printSpeedup(SearchEngine.SearchReport r) {
        double d = r.disk.nanos() / Math.max(1.0, r.index.nanos());
        double m = r.memory.nanos() / Math.max(1.0, r.index.nanos());
        println("  " + c(GREEN + BOLD, "Inverted index is " + fmtRatio(d) + " faster than the normal (disk) scan and "
                + fmtRatio(m) + " faster than the in-memory scan."));
        println("  " + (r.consistent
                ? c(GREEN, "Result check: all methods returned identical documents and scores.")
                : c(RED, "Result check: methods disagree - please report this!")));
        println("  " + c(DIM, "Times are averages after warm-up (disk " + r.disk.reps() + " runs, memory "
                + r.memory.reps() + " runs, index " + r.index.reps() + " runs)."));
    }

    private void printRanking(SearchEngine.SearchReport r) {
        println("");
        if (r.totalMatches == 0) {
            warn("No document matches this query.");
            return;
        }
        int k = Math.min(SearchEngine.TOP_K, r.totalMatches);
        println("  " + c(BOLD, "Ranking step") + "  Top-" + SearchEngine.TOP_K + " of " + r.totalMatches
                + " matching document" + (r.totalMatches == 1 ? "" : "s") + "   |   Max Heap: "
                + fmtTime(r.heapTop.nanos()) + "   |   Full sort: " + fmtTime(r.sortTop.nanos()));
        println("  " + c(DIM, "(For a few matches both are instant - see option 8 for how they scale.)"));
        println("");
        println("  " + c(BOLD, "Top " + k + " results"));
        List<String[]> rows = new ArrayList<>();
        int rank = 1;
        for (SearchResult s : r.heapTop.value()) {
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Integer> e : s.termFreq.entrySet()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(e.getKey()).append(':').append(e.getValue());
            }
            rows.add(new String[]{String.valueOf(rank++), s.docName, String.valueOf(s.score), clip(sb.toString(), 36)});
        }
        table(new String[]{"Rank", "Document", "Score", "Term frequencies"}, rows,
                new boolean[]{true, false, true, false}, -1);
    }

    private void record(SearchEngine.SearchReport r) {
        if (r.disk == null) return;
        String type = r.kind.equals("prefix") ? "prefix" : "keyword";
        String m = r.kind.equals("prefix") ? "-" : r.mode.name();
        log.add(new LogEntry(r.totalDocs, type, r.query, m, r.disk.nanos(), r.memory.nanos(), r.index.nanos()));
        try {
            String line = r.totalDocs + "," + type + ",\"" + r.query.replace("\"", "'") + "\"," + m + ","
                    + (long) r.disk.nanos() + "," + (long) r.memory.nanos() + "," + (long) r.index.nanos() + "\n";
            Files.writeString(logFile, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) { }
    }

    private void initCsv() {
        try {
            Files.writeString(logFile, "documents,type,query,mode,disk_scan_ns,memory_scan_ns,inverted_index_ns\n",
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ignored) { }
    }

    // ---------------------------------------------------------------- screen pieces
    private void banner() {
        String line = "═".repeat(WIDTH - 2);
        println("");
        println(c(MAROON + BOLD, "╔" + line + "╗"));
        println(c(MAROON + BOLD, "║" + center("", WIDTH - 2) + "║"));
        println(c(MAROON + BOLD, "║" + center("DOCUMENT SEARCH & INFORMATION RETRIEVAL SYSTEM", WIDTH - 2) + "║"));
        println(c(MAROON, "║" + center("Case Study 204   |   Data Structures & Algorithms   |   Java", WIDTH - 2) + "║"));
        println(c(MAROON + BOLD, "║" + center("", WIDTH - 2) + "║"));
        println(c(MAROON + BOLD, "╚" + line + "╝"));
        println("");
    }

    private void statusBar() {
        println("");
        println(c(DIM, "  " + "─".repeat(WIDTH - 4)));
        int pending = 0;
        try { pending = engine.pendingExtraFiles().size(); } catch (IOException ignored) { }
        println("  " + c(BOLD, "Documents: ") + engine.docCount()
                + "   " + c(BOLD, "Vocabulary: ") + fmtInt(engine.vocabularySize())
                + "   " + c(BOLD, "Mode: ") + mode
                + "   " + c(BOLD, "Waiting in database_extra: ") + pending);
    }

    private void menu() {
        section("MAIN MENU");
        item("1", "Keyword search            (single or multiple keywords)");
        item("2", "Prefix search             (Trie, e.g. tech -> technology, technical)");
        item("3", "Re-run last search        (use after adding a file)");
        item("4", "Add next file             (database_extra -> database, incremental index)");
        item("5", "Index overview & document list");
        item("6", "Top keywords of a document");
        item("7", "Scaling log               (search time vs. number of documents)");
        item("8", "Sorting vs Max Heap benchmark");
        item("9", "Switch AND / OR mode      (currently " + mode + ")");
        item("10", "Reset demo                (remove added files from database)");
        item("11", "Rebuild index from disk");
        item("0", "Exit");
        println("");
    }

    private void item(String key, String text) {
        println("  " + c(MAROON + BOLD, String.format("%-3s", key)) + " " + text);
    }

    private void section(String title) {
        println("");
        println("  " + c(MAROON + BOLD, "▌ " + title));
        println("  " + c(MAROON, "─".repeat(WIDTH - 4)));
    }

    private void kv(String key, String value) {
        println("  " + c(BOLD, String.format("%-26s", key)) + value);
    }

    private void info(String s)  { println("  " + c(DIM, s)); }
    private void warn(String s)  { println("  " + c(YELLOW + BOLD, "! ") + c(YELLOW, s)); }
    private void error(String s) { println("  " + c(RED + BOLD, "x ") + c(RED, s)); }

    // ---------------------------------------------------------------- tables
    private void table(String[] headers, List<String[]> rows, boolean[] right, int highlight) {
        int n = headers.length;
        int[] w = new int[n];
        for (int i = 0; i < n; i++) w[i] = headers[i].length();
        for (String[] r : rows) for (int i = 0; i < n; i++) w[i] = Math.max(w[i], r[i].length());

        println("  " + border('┌', '┬', '┐', w));
        println("  " + c(MAROON + BOLD, rowString(headers, w, new boolean[n])));
        println("  " + border('├', '┼', '┤', w));
        for (int k = 0; k < rows.size(); k++) {
            String s = rowString(rows.get(k), w, right);
            println("  " + (k == highlight ? c(GREEN + BOLD, s) : s));
        }
        println("  " + border('└', '┴', '┘', w));
    }

    private static String border(char l, char m, char r, int[] w) {
        StringBuilder sb = new StringBuilder().append(l);
        for (int i = 0; i < w.length; i++) {
            sb.append("─".repeat(w[i] + 2));
            sb.append(i == w.length - 1 ? r : m);
        }
        return sb.toString();
    }

    private static String rowString(String[] cells, int[] w, boolean[] right) {
        StringBuilder sb = new StringBuilder("│");
        for (int i = 0; i < w.length; i++) {
            String cell = cells[i];
            String pad = " ".repeat(w[i] - cell.length());
            sb.append(' ').append(right[i] ? pad + cell : cell + pad).append(" │");
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- helpers
    private String ask(String prompt) {
        out.print("  " + c(MAROON + BOLD, prompt));
        out.flush();
        if (!in.hasNextLine()) throw new EndOfInput();
        return in.nextLine();
    }

    private void println(String s) { out.println(s); }

    private static String c(String style, String s) { return COLOR ? style + s + RESET : s; }

    private static String center(String s, int width) {
        int left = Math.max(0, (width - s.length()) / 2);
        int right = Math.max(0, width - s.length() - left);
        return " ".repeat(left) + s + " ".repeat(right);
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    private static String fmtInt(long v) { return String.format("%,d", v); }

    static String fmtTime(double ns) {
        if (ns < 1_000) return String.format("%.0f ns", ns);
        if (ns < 1_000_000) return String.format("%.2f µs", ns / 1_000.0);
        if (ns < 1_000_000_000) return String.format("%.3f ms", ns / 1_000_000.0);
        return String.format("%.3f s", ns / 1_000_000_000.0);
    }

    private static String fmtRatio(double x) {
        if (x >= 100) return String.format("%,.0fx", x);
        return String.format("%.1fx", x);
    }
}
