package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class Libgit2Test {

  @AfterEach
  void restoreDefaultTimeouts() {
    Libgit2.setServerConnectTimeout(Libgit2.DEFAULT_SERVER_CONNECT_TIMEOUT);
    Libgit2.setServerTimeout(Libgit2.DEFAULT_SERVER_TIMEOUT);
  }

  @Test
  void loadsBundledLibgit2() {
    assertThat(Libgit2.version().major()).isEqualTo(2);
  }

  @Test
  void supportsSha256OverHttps() {
    assertThat(Libgit2.features())
        .contains(Feature.SHA1, Feature.SHA256, Feature.HTTP, Feature.HTTPS, Feature.THREADS)
        .doesNotContain(Feature.SSH);
  }

  @Test
  void setsServerTimeouts() {
    Libgit2.setServerConnectTimeout(Duration.ofSeconds(5));
    Libgit2.setServerTimeout(Duration.ZERO);
  }

  @Test
  void rejectsNegativeTimeouts() {
    assertThatThrownBy(() -> Libgit2.setServerTimeout(Duration.ofSeconds(-1)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
