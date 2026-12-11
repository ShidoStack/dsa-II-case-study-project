import java.nio.file.Path;

/** One text file stored in the database folder. */
public final class Document {
    public final int id;
    public final String fileName;
    public final Path path;
    public final String text;          // cached text, used by the in-memory scan
    public final int indexedWords;     // words kept after stop-word removal

    public Document(int id, String fileName, Path path, String text, int indexedWords) {
        this.id = id;
        this.fileName = fileName;
        this.path = path;
        this.text = text;
        this.indexedWords = indexedWords;
    }
}
