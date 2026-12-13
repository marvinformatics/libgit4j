package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

/** Checks that the home directory, where SSH keys and known hosts are read, is set and reset. */
@Isolated
class HomeDirectoryTest {

  @TempDir Path directory;

  @AfterEach
  void restoreTheDefault() {
    Libgit4j.resetHomeDirectory();
  }

  @Test
  void readsBackTheDirectorySetAndResetsToTheDefault() {
    List<Path> defaultHome = Libgit4j.homeSearchPath();

    Libgit4j.setHomeDirectory(directory);
    assertThat(Libgit4j.homeSearchPath()).containsExactly(directory);

    Libgit4j.resetHomeDirectory();
    assertThat(Libgit4j.homeSearchPath()).isEqualTo(defaultHome);
  }

  @Test
  void refusesDirectoriesLibgit2WouldSplitOrExpand() {
    assertThatThrownBy(() -> Libgit4j.setHomeDirectory(directory.resolve("$PATH")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Libgit4j.setHomeDirectory(Path.of("a" + Libgit4j.PATH_SEPARATOR + "b")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
