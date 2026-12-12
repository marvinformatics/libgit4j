package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Checks that similarity thresholds are percentages libgit2 does not replace with its default. */
class DiffFindOptionsTest {

  @Test
  void acceptsThresholdsFromOneToOneHundred() {
    assertThatCode(() -> new DiffFindOptions().renameThreshold(1).renameThreshold(100))
        .doesNotThrowAnyException();
    assertThatCode(() -> new DiffFindOptions().copyThreshold(1).copyThreshold(100))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsZeroBecauseLibgit2ReadsItAsTheDefault() {
    assertThatThrownBy(() -> new DiffFindOptions().renameThreshold(0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("renameThreshold must be 1 to 100, not 0");
    assertThatThrownBy(() -> new DiffFindOptions().copyThreshold(0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("copyThreshold must be 1 to 100, not 0");
  }

  @Test
  void rejectsThresholdsAboveOneHundredOrNegative() {
    assertThatThrownBy(() -> new DiffFindOptions().renameThreshold(101))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("renameThreshold must be 1 to 100, not 101");
    assertThatThrownBy(() -> new DiffFindOptions().copyThreshold(-1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("copyThreshold must be 1 to 100, not -1");
  }
}
