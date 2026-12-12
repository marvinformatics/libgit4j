package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ConfigLevel;
import com.marvinformatics.libgit4j.Libgit4j;
import com.marvinformatics.libgit4j.Repository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/** Checks that libgit2 reads only the tests' own global config, never the developer's or the system's. */
@Isolated
class ConfigIsolationTest {

  @TempDir Path directory;

  @Test
  void searchesOnlyTheTestsHomeAndNoSystemConfig() {
    assertThat(Libgit4j.configSearchPath(ConfigLevel.SYSTEM)).isEmpty();
    assertThat(Libgit4j.configSearchPath(ConfigLevel.GLOBAL)).containsExactly(IsolatedGitConfig.HOME);
    assertThat(Libgit4j.configSearchPath(ConfigLevel.XDG))
        .containsExactly(IsolatedGitConfig.HOME.resolve(".config").resolve("git"));
  }

  @Test
  void readsTheGlobalConfigOfTheTestsHome() throws IOException {
    Path globalConfig = Files.createDirectories(IsolatedGitConfig.HOME).resolve(".gitconfig");
    Files.writeString(globalConfig, "[libgit4j]\n\tmarker = isolated\n");
    try (Repository repository = Repository.init(directory);
        Config config = repository.config()) {
      assertThat(config.get("libgit4j.marker")).contains("isolated");
    } finally {
      Files.delete(globalConfig);
    }
  }
}
