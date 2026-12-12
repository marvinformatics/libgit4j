package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Checks that similarity thresholds are percentages. */
class DiffFindOptionsTest {

  @Test
  void acceptsThresholdsFromZeroToOneHundred() {
    new DiffFindOptions().renameThreshold(0).renameThreshold(100).copyThreshold(0).copyThreshold(100);
  }

  @Test
  void rejectsThresholdsOutsideZeroToOneHundred() {
    assertThatThrownBy(() -> new DiffFindOptions().renameThreshold(101))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("renameThreshold must be 0 to 100, not 101");
    assertThatThrownBy(() -> new DiffFindOptions().copyThreshold(-1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("copyThreshold must be 0 to 100, not -1");
  }
}
