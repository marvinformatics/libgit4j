package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CloneBuilderTest {

  @Test
  void rejectsBranchTogetherWithRevision(@TempDir Path target) {
    CloneBuilder builder = new CloneBuilder().branch("main").revision("v1");

    assertThatThrownBy(() -> builder.clone("https://example.invalid/repo.git", target))
        .isInstanceOf(IllegalStateException.class);
  }
}
