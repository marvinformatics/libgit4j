package com.marvinformatics.libgit4j.jgit.compat;

import static org.assertj.core.api.Assertions.assertThat;

public final class Compat {

  private Compat() {}

  public static Object assertSameResult(Class<?> scenarios, String method, Object... args) {
    Object expected = Implementation.JGIT.run(scenarios, method, args);
    Object actual = Implementation.LIBGIT4J.run(scenarios, method, args);
    assertThat(actual).as("%s.%s against real JGit", scenarios.getSimpleName(), method).isEqualTo(expected);
    return actual;
  }
}
