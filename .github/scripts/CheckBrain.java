import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Checks that {@code brain/} is a well-formed OKF folder: every doc but the index and the log has
 * frontmatter with a {@code type} and a {@code title}, every relative link resolves, and the index
 * lists every doc. Needs only a JDK: {@code java .github/scripts/CheckBrain.java brain} prints each
 * problem and exits with 1 if there is any.
 */
public class CheckBrain {

  private static final Pattern FRONTMATTER = Pattern.compile("\\A---\\n(.*?)\\n---\\n", Pattern.DOTALL);
  private static final Pattern TYPE = Pattern.compile("(?m)^type: \\S");
  private static final Pattern TITLE = Pattern.compile("(?m)^title: \\S");
  private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");

  public static void main(String[] args) throws IOException {
    Path brain = Path.of(args.length > 0 ? args[0] : "brain").normalize();
    List<String> problems = problems(brain);
    problems.forEach(System.out::println);
    System.exit(problems.isEmpty() ? 0 : 1);
  }

  private static List<String> problems(Path brain) throws IOException {
    Path index = brain.resolve("index.md");
    Set<Path> reserved = Set.of(index, brain.resolve("log.md"));
    List<Path> docs = docs(brain);
    List<String> problems = new ArrayList<>();
    for (Path doc : docs) {
      if (!reserved.contains(doc) && !hasTypeAndTitle(read(doc))) {
        problems.add(doc + ": no frontmatter with a type and a title");
      }
      relativeLinks(doc)
          .filter(target -> !Files.exists(target))
          .forEach(target -> problems.add(doc + ": broken link to " + target));
    }
    Set<Path> listed = Set.copyOf(relativeLinks(index).toList());
    docs.stream()
        .filter(doc -> !doc.equals(index) && !listed.contains(doc))
        .forEach(doc -> problems.add(index + ": does not list " + doc));
    return problems;
  }

  private static List<Path> docs(Path brain) throws IOException {
    try (Stream<Path> files = Files.walk(brain)) {
      return files.filter(file -> file.toString().endsWith(".md")).map(Path::normalize).sorted().toList();
    }
  }

  private static boolean hasTypeAndTitle(String doc) {
    Matcher frontmatter = FRONTMATTER.matcher(doc);
    return frontmatter.find()
        && TYPE.matcher(frontmatter.group(1)).find()
        && TITLE.matcher(frontmatter.group(1)).find();
  }

  private static Stream<Path> relativeLinks(Path doc) {
    return LINK.matcher(read(doc))
        .results()
        .map(link -> link.group(1))
        .filter(target -> !target.contains("://") && !target.startsWith("mailto:") && !target.startsWith("#"))
        .map(target -> doc.resolveSibling(target.replaceFirst("#.*", "")).normalize());
  }

  private static String read(Path doc) {
    try {
      return Files.readString(doc).replace("\r\n", "\n");
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read " + doc, e);
    }
  }
}
