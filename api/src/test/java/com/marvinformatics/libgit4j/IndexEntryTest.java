package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks the components {@link IndexEntry} accepts. */
class IndexEntryTest {

  private static final Oid ID = Oid.fromString("0123456789abcdef0123456789abcdef01234567");

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2, 3})
  void acceptsEveryStageAnIndexHas(int stage) {
    assertThat(new IndexEntry("a", ID, FileMode.BLOB, stage, 0, Instant.EPOCH).stage()).isEqualTo(stage);
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 4})
  void refusesAStageAnIndexCannotHold(int stage) {
    assertThatThrownBy(() -> new IndexEntry("a", ID, FileMode.BLOB, stage, 0, Instant.EPOCH))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("stage must be 0 to 3, was " + stage);
  }

  @Test
  void refusesMissingComponents() {
    assertThatThrownBy(() -> new IndexEntry(null, ID, FileMode.BLOB)).hasMessage("path");
    assertThatThrownBy(() -> new IndexEntry("a", null, FileMode.BLOB)).hasMessage("id");
    assertThatThrownBy(() -> new IndexEntry("a", ID, null)).hasMessage("mode");
    assertThatThrownBy(() -> new IndexEntry("a", ID, FileMode.BLOB, 0, 0, null)).hasMessage("modified");
  }
}
