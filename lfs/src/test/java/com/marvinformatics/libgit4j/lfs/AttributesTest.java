package com.marvinformatics.libgit4j.lfs;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Finds {@code filter=lfs} in gitattributes text only as a whole attribute. */
class AttributesTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "*.bin filter=lfs diff=lfs merge=lfs -text\n",
        "# images\n*.png\tfilter=lfs\n",
        "*.psd filter=lfs",
      })
  void findsTheLfsFilter(String attributes) {
    assertThat(Attributes.mentionsLfs(attributes.getBytes(StandardCharsets.UTF_8))).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "*.txt text eol=lf\n", "*.bin filter=lfs2\n", "*.bin myfilter=lfs\n"})
  void ignoresEverythingElse(String attributes) {
    assertThat(Attributes.mentionsLfs(attributes.getBytes(StandardCharsets.UTF_8))).isFalse();
  }
}
