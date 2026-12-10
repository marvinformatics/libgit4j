package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Checks that {@link ObjectFormat} prints git's names. */
class ObjectFormatTest {

  @Test
  void printsGitsObjectFormatNames() {
    assertThat(ObjectFormat.SHA1).hasToString("sha1");
    assertThat(ObjectFormat.SHA256).hasToString("sha256");
  }
}
