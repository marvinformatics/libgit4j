package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks that a remote never prints the credentials in its URL. */
class RemoteTest {

  @TempDir Path directory;

  @Test
  void redactsTheUrlInToString() {
    try (Repository repository = Repository.init(directory);
        Remote origin = repository.addRemote("origin", "https://user:secret@host/repo.git")) {
      assertThat(origin).hasToString("origin https://user:***@host/repo.git");
    }
  }

  @Test
  void describesItselfAsClosedOnceTheRepositoryClosesIt() {
    Remote origin;
    try (Repository repository = Repository.init(directory)) {
      origin = repository.addRemote("origin", "https://host/repo.git");
    }

    assertThat(origin).hasToString("Remote (closed)");
  }
}
