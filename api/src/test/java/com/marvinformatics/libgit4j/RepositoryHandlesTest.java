package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks that every handle works in try-with-resources and a repository frees the ones still open. */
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

  @ParameterizedTest
  @ValueSource(
      classes = {
        Repository.class,
        Remote.class,
        GitObject.class,
        Commit.class,
        Reference.class,
        Config.class,
        Index.class,
        TreeBuilder.class
      })
  void everyHandleClosesInTryWithResourcesWithoutCheckedExceptions(Class<?> handleType)
      throws NoSuchMethodException {
    assertThat(AutoCloseable.class).isAssignableFrom(handleType);
    assertThat(handleType.getMethod("close").getExceptionTypes()).isEmpty();
  }

  @Test
  void closingTwiceDoesNothing() {
    Repository repository = Repository.init(directory);
    Config config = repository.config();

    config.close();
    config.close();
    repository.close();
    repository.close();

    assertThatThrownBy(repository::requireOpenPointer).isInstanceOf(IllegalStateException.class);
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
