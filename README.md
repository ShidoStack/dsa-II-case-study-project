# Case Study 204 - Document Search & Information Retrieval System (Java)

## Run (one command, from this folder)
    java Main.java
Requires JDK 22+ (multi-file source launcher). Fallback for older JDKs:
    javac *.java && java Main
Run it in the VS Code **terminal** (not the Run button), because the program reads keyboard input.

## Folder layout
    Main.java            entry point
    ConsoleUI.java       CLI (menus, tables, reports) - no search logic
    SearchEngine.java    3 retrieval methods, ranking, incremental indexing
    InvertedIndex.java   word -> {docId -> frequency}  (HashMap) + Trie
    Trie.java            custom Trie (prefix search)
    MaxHeap.java         custom Max Heap (Top-K ranking)
    TextProcessor.java   lowercase, punctuation strip, stop words
    Document.java / SearchResult.java / RankingBenchmark.java
    database/            Group 1 - 10 files, loaded at start
    database_extra/      Group 2 - 10 files, added one by one during the demo
    tools/generate_dataset.py   (optional) regenerates the 20 test files
    search_log.csv       created at run time, every search timing is saved here

## DSA used
HashMap (frequencies) | Inverted Index | Trie (custom) | Sorting | Max Heap (custom) | HashSet (AND = intersection, OR = union)

## Demo flow
1. Start -> 10 documents indexed.
2. Option 1: search e.g. `cricket strategy`  -> report shows disk scan, in-memory scan, inverted index.
3. Option 4: add a file from database_extra (copied into database/ with the same name, indexed incrementally).
4. Option 3: re-run the same search -> compare timings.
5. Repeat 3-4 until 20 documents; option 7 shows the scaling table.
6. Option 10 resets the demo (removes the added files) so you can rehearse again.

## Good queries
cricket strategy | technology data | history politics | data analysis policy | prefix: tech, econ, polit, strat, comm
