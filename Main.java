import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Case Study 204 - Document Search and Information Retrieval System.
 *
 * Run from the project folder with ONE command:      java Main.java
 * (optional) pass another project folder as argument: java Main.java /path/to/project
 */
public class Main {
    public static void main(String[] args) {
        Path base = (args.length > 0 ? Path.of(args[0]) : Path.of("")).toAbsolutePath().normalize();
        Path database = base.resolve("database");
        Path extra = base.resolve("database_extra");

        if (!Files.isDirectory(database)) {
            System.err.println("Could not find the 'database' folder in: " + base);
            System.err.println("Open a terminal inside the project folder and run:  java Main.java");
            return;
        }
        SearchEngine engine = new SearchEngine(database, extra);
        new ConsoleUI(engine, base).run();
    }
}
