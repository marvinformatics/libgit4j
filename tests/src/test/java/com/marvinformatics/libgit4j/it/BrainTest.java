package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks that {@code brain/} is a well-formed OKF folder: every doc but the index and the log has
 * frontmatter with a {@code type} and a {@code title}, every relative link resolves, and the index
 * lists every doc.
 */
class BrainTest {

  private static final Path BRAIN = Path.of("..", "brain").normalize();
  private static final Path INDEX = BRAIN.resolve("index.md");
  private static final Set<Path> RESERVED = Set.of(INDEX, BRAIN.resolve("log.md"));
  private static final Pattern FRONTMATTER = Pattern.compile("\\A---\\n(.*?)\\n---\\n", Pattern.DOTALL);
  private static final Pattern TYPE = Pattern.compile("(?m)^type: \\S");
  private static final Pattern TITLE = Pattern.compile("(?m)^title: \\S");
  private static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");

  @Test
  void everyDocHasFrontmatterWithATypeAndATitle() throws IOException {
    List<Path> withoutTypeOrTitle =
        docs().stream()
            .filter(doc -> !RESERVED.contains(doc))
            .filter(doc -> !hasTypeAndTitle(read(doc)))
            .toList();

    assertThat(withoutTypeOrTitle).isEmpty();
  }

  @Test
  void everyRelativeLinkResolves() throws IOException {
    List<String> broken =
        docs().stream()
            .flatMap(doc -> relativeLinks(doc).filter(target -> !Files.exists(target)).map(target -> doc + " -> " + target))
            .toList();

    assertThat(broken).isEmpty();
  }

  @Test
  void theIndexListsEveryDoc() throws IOException {
    Set<Path> listed = Set.copyOf(relativeLinks(INDEX).toList());

    List<Path> unlisted =
        docs().stream().filter(doc -> !doc.equals(INDEX)).filter(doc -> !listed.contains(doc)).toList();

    assertThat(unlisted).isEmpty();
  }

  private static List<Path> docs() throws IOException {
    try (Stream<Path> files = Files.walk(BRAIN)) {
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
      throw new IllegalStateException("cannot read " + doc, e);
    }
  }
}
