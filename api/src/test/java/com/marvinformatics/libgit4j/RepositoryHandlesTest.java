package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.ref.WeakReference;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a repository tracks the handles it hands out without keeping unclosed ones alive. */
class RepositoryHandlesTest {

  private static final int MAX_COLLECTIONS = 100;

  @TempDir Path directory;

  @Test
  void forgetsHandlesTheCallerDroppedWithoutClosing() {
    try (Repository repository = Repository.init(directory)) {
      WeakReference<Config> dropped = new WeakReference<>(repository.config());

      for (int collection = 0; collection < MAX_COLLECTIONS && dropped.get() != null; collection++) {
        System.gc();
      }

      assertThat(dropped.get()).isNull();
      try (Config open = repository.config()) {
        assertThat(repository.trackedHandleCount()).isEqualTo(1);
      }
      assertThat(repository.trackedHandleCount()).isZero();
    }
  }

  @Test
  void closesHandlesStillOpenWhenTheRepositoryCloses() {
    Config config;
    try (Repository repository = Repository.init(directory)) {
      config = repository.config();
    }

    assertThatThrownBy(config::requireOpenPointer).isInstanceOf(IllegalStateException.class);
  }
}
