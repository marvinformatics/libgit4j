package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks that every code block on the Introduction, Examples and Going deeper pages is, line for
 * line, the body of the {@link DocsExamplesIT} or {@link ProcessWideExamplesIT} test it names, and
 * that every example test is on exactly one of them.
 */
class DocsExamplesTest {

  private static final List<Path> PAGES = Stream.of("introduction.md", "examples.md", "advanced.md")
      .map(page -> Path.of("..", "docs", page))
      .toList();
  private static final Path SOURCES = Path.of("src/test/java/com/marvinformatics/libgit4j/it");
  private static final List<Class<?>> EXAMPLES = List.of(DocsExamplesIT.class, ProcessWideExamplesIT.class);
  private static final Pattern PAGE_BLOCK =
      Pattern.compile("<!-- (\\w+#\\w+) -->\\n```java\\n(.*?)\\n```", Pattern.DOTALL);
  private static final Pattern TEST_METHOD =
      Pattern.compile("  @Test\\n  void (\\w+)\\(.*\\{\\n((?:.*\\n)*?)  }\\n");

  @Test
  void theExamplePagesShowEachExampleTestVerbatimOnce() throws IOException {
    List<String> names = new ArrayList<>();
    Map<String, String> blocks = new LinkedHashMap<>();
    for (Path page : PAGES) {
      Matcher block = PAGE_BLOCK.matcher(Files.readString(page).replace("\r\n", "\n"));
      while (block.find()) {
        names.add(block.group(1));
        blocks.put(block.group(1), block.group(2));
      }
    }

    assertThat(names).doesNotHaveDuplicates();
    assertThat(blocks).isEqualTo(exampleTestBodies());
  }

  private static Map<String, String> exampleTestBodies() throws IOException {
    Map<String, String> bodies = new LinkedHashMap<>();
    for (Class<?> examples : EXAMPLES) {
      String source = Files.readString(SOURCES.resolve(examples.getSimpleName() + ".java"));
      Matcher method = TEST_METHOD.matcher(source.replace("\r\n", "\n"));
      while (method.find()) {
        List<String> lines =
            method.group(2).lines().map(line -> line.isEmpty() ? line : line.substring(4)).toList();
        bodies.put(examples.getSimpleName() + "#" + method.group(1), String.join("\n", lines));
      }
    }
    return bodies;
  }
}
