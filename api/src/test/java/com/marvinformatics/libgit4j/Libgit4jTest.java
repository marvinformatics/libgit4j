package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

/** Checks that the bundled libgit2 loads with the features libgit4j needs, and the timeout settings. */
@ResourceLock("libgit4j.server-timeouts")
class Libgit4jTest {

  @AfterEach
  void restoreDefaultTimeouts() {
    Libgit4j.setServerConnectTimeout(Libgit4j.DEFAULT_SERVER_CONNECT_TIMEOUT);
    Libgit4j.setServerTimeout(Libgit4j.DEFAULT_SERVER_TIMEOUT);
  }

  @Test
  void loadsBundledLibgit2() {
    assertThat(Libgit4j.version().major()).isEqualTo(2);
  }

  @Test
  void supportsSha256OverHttpsAndSsh() {
    assertThat(Libgit4j.features())
        .contains(
            Feature.SHA1, Feature.SHA256, Feature.HTTP, Feature.HTTPS, Feature.SSH, Feature.THREADS);
  }

  @Test
  void acceptsPositiveAndZeroTimeouts() {
    Libgit4j.setServerConnectTimeout(Duration.ofSeconds(5));
    Libgit4j.setServerTimeout(Duration.ZERO);
  }

  @Test
  void rejectsNegativeTimeouts() {
    assertThatThrownBy(() -> Libgit4j.setServerTimeout(Duration.ofSeconds(-1)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
