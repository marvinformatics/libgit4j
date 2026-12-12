package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/** Checks that the config search paths decide which system, xdg and global config files libgit2 reads. */
@Isolated
class ConfigSearchPathTest {

  @TempDir Path directory;

  @AfterEach
  void restoreTheDefaults() {
    for (ConfigLevel level : ConfigLevel.values()) {
      Libgit4j.resetConfigSearchPath(level);
    }
  }

  @Test
  void readsBackTheDirectoriesSet() {
    List<Path> directories = List.of(directory.resolve("first"), directory.resolve("second"));

    Libgit4j.setConfigSearchPath(ConfigLevel.XDG, directories);

    assertThat(Libgit4j.configSearchPath(ConfigLevel.XDG)).isEqualTo(directories);
  }

  @Test
  void readsTheGlobalConfigFromTheSearchPathAndNothingWhenItIsEmpty() throws IOException {
    Path home = Files.createDirectories(directory.resolve("home"));
    Files.writeString(home.resolve(".gitconfig"), "[libgit4j]\n\tmarker = global\n");

    Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of(home));
    assertThat(markerOfANewRepository("with")).contains("global");

    Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of());
    assertThat(markerOfANewRepository("without")).isEmpty();
  }

  @Test
  void ignoringSystemConfigSearchesNoSystemDirectory() {
    Libgit4j.ignoreSystemConfig();

    assertThat(Libgit4j.configSearchPath(ConfigLevel.SYSTEM)).isEmpty();
  }

  @Test
  void resetRestoresTheDefault() {
    List<Path> defaultPath = Libgit4j.configSearchPath(ConfigLevel.GLOBAL);
    Libgit4j.setConfigSearchPath(ConfigLevel.GLOBAL, List.of(directory));

    Libgit4j.resetConfigSearchPath(ConfigLevel.GLOBAL);

    assertThat(Libgit4j.configSearchPath(ConfigLevel.GLOBAL)).isEqualTo(defaultPath);
  }

  @Test
  void refusesDirectoriesLibgit2WouldSplitOrExpand() {
    List<Path> before = Libgit4j.configSearchPath(ConfigLevel.XDG);

    assertThatThrownBy(
            () -> Libgit4j.setConfigSearchPath(ConfigLevel.XDG, List.of(Path.of("a" + Libgit4j.PATH_SEPARATOR + "b"))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> Libgit4j.setConfigSearchPath(ConfigLevel.XDG, List.of(directory.resolve("$PATH"))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(Libgit4j.configSearchPath(ConfigLevel.XDG)).isEqualTo(before);
  }

  private Optional<String> markerOfANewRepository(String name) {
    try (Repository repository = Repository.init(directory.resolve(name));
        Config config = repository.config()) {
      return config.get("libgit4j.marker");
    }
  }
}
