package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Checks that every code block on the Examples page is, line for line, the body of the {@link
 * DocsExamplesIT} or {@link ProcessWideExamplesIT} test it names, and that every example test is on
 * the page.
 */
class DocsExamplesTest {

  private static final Path PAGE = Path.of("..", "docs", "examples.md");
  private static final Path SOURCES = Path.of("src/test/java/com/marvinformatics/libgit4j/it");
  private static final List<Class<?>> EXAMPLES = List.of(DocsExamplesIT.class, ProcessWideExamplesIT.class);
  private static final Pattern PAGE_BLOCK =
      Pattern.compile("<!-- (\\w+#\\w+) -->\\n```java\\n(.*?)\\n```", Pattern.DOTALL);
  private static final Pattern TEST_METHOD =
      Pattern.compile("  @Test\\n  void (\\w+)\\(.*\\{\\n((?:.*\\n)*?)  }\\n");

  @Test
  void theExamplesPageShowsEachExampleTestVerbatim() throws IOException {
    assertThat(blocksOnThePage()).isEqualTo(exampleTestBodies());
  }

  private static Map<String, String> blocksOnThePage() throws IOException {
    Map<String, String> blocks = new LinkedHashMap<>();
    Matcher block = PAGE_BLOCK.matcher(Files.readString(PAGE).replace("\r\n", "\n"));
    while (block.find()) {
      blocks.put(block.group(1), block.group(2));
    }
    return blocks;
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
