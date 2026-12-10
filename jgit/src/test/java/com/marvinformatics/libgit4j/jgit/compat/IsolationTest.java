package com.marvinformatics.libgit4j.jgit.compat;

import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.jgit.compat.scenario.IsolationScenarios;
import org.junit.jupiter.api.Test;

class IsolationTest {

  @Test
  void givenReferenceImplementation_whenScenarioRuns_thenItLinksAgainstRealJGitOnly() {
    assertThat(Implementation.JGIT.run(IsolationScenarios.class, "origin"))
        .isEqualTo(
            "org.eclipse.jgit-7.8.1.202611041320-r.jar|org.eclipse.jgit-7.8.1.202611041320-r.jar");
  }

  @Test
  void givenLibgit4jImplementation_whenScenarioRuns_thenItLinksAgainstThisModule() {
    assertThat(Implementation.LIBGIT4J.run(IsolationScenarios.class, "origin"))
        .isEqualTo("classes|classes");
  }
}
