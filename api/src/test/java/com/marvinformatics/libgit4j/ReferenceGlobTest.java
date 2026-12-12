package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks which reference globs keep libgit2's filesystem walk under {@code refs/}: libgit2 walks
 * from the glob's leading directories up to the first {@code ?}, {@code *}, {@code [} or {@code \}.
 */
class ReferenceGlobTest {

  @ParameterizedTest
  @ValueSource(strings = {"", "*", "main", "refs/heads/*", "refs/tags/v1", "refs/heads/\\*", "..\\/x*"})
  void walksUnderRefs(String glob) {
    assertThat(Repository.literalDirectoriesStayUnderRefs(glob)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"../*", "refs/../../*", "refs/./x*", "/etc/*", "heads/*", "refs/heads/../../x"})
  void refusesLeadingDirectoriesOutsideRefs(String glob) {
    assertThat(Repository.literalDirectoriesStayUnderRefs(glob)).isFalse();
  }
}
