package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class Libgit2Test {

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
}
