package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks that libgit2 reads the global config of the tests' own home, never the developer's. */
@BothFormats
class ConfigIsolationTest {

  @Parameter ObjectFormat format;
  @TempDir Path directory;

  @Test
  void readsTheGlobalConfigOfTheTestsHome() throws IOException {
    Path home = Path.of(System.getenv("HOME"));
    assertThat(home).endsWithRaw(Path.of("target", "home"));
    Path globalConfig = Files.createDirectories(home).resolve(".gitconfig");
    Files.writeString(globalConfig, "[libgit4j]\n\tmarker = " + format + "\n");
    try (Repository repository = Repository.init(directory, new InitOptions().objectFormat(format))) {
      assertThat(repository.config().get("libgit4j.marker")).contains(format.toString());
    } finally {
      Files.delete(globalConfig);
    }
  }
}
