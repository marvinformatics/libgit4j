package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a repository frees the handles it hands out that are still open when it closes. */
class RepositoryHandlesTest {

  @TempDir Path directory;

  @Test
  void closingAChildDisownsIt() {
    try (Repository repository = Repository.init(directory)) {
      Config kept = repository.config();
      try (Config closed = repository.config()) {
        assertThat(repository.openHandleCount()).isEqualTo(2);
      }

      assertThat(repository.openHandleCount()).isEqualTo(1);
      kept.close();
      assertThat(repository.openHandleCount()).isZero();
    }
  }

  @Test
  void closesChildrenStillOpenWhenTheRepositoryCloses() {
    Config first;
    Config second;
    try (Repository repository = Repository.init(directory)) {
      first = repository.config();
      second = repository.config();
    }

    assertThatThrownBy(first::requireOpenPointer).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(second::requireOpenPointer).isInstanceOf(IllegalStateException.class);
  }
}
