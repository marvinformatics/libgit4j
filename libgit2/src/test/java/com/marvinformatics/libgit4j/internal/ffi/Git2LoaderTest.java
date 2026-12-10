package com.marvinformatics.libgit4j.internal.ffi;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class Git2LoaderTest {

  @Test
  void reportsTheLoadFailureOnEveryCall() {
    UnsatisfiedLinkError cause = new UnsatisfiedLinkError("libgit2.so: cannot open shared object file");
    Git2Loader.Loaded failed = new Git2Loader.Loaded(null, cause);

    for (int call = 0; call < 2; call++) {
      assertThatThrownBy(failed::git2)
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("cannot open shared object file")
          .hasCause(cause);
    }
  }

  @Test
  void reportsAMissingBindingsSet() {
    assertThatThrownBy(() -> Git2Loader.load("solaris"))
        .isInstanceOf(UnsupportedOperationException.class)
        .hasMessage("libgit4j-libgit2 has no bindings for solaris");
  }
}
