package com.marvinformatics.libgit4j.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Runs {@code .github/scripts/CheckBrain.java}, the one check that {@code brain/} is a well-formed
 * OKF folder, so {@code mvnw test} reports the same problems as CI's {@code brain} job.
 */
class BrainTest {

  private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

  @Test
  void theBrainIsAWellFormedOkfFolder() throws IOException, InterruptedException {
    Path java = Path.of(System.getProperty("java.home"), "bin", "java");
    Process check =
        new ProcessBuilder(java.toString(), Path.of(".github", "scripts", "CheckBrain.java").toString(), "brain")
            .directory(ROOT.toFile())
            .redirectErrorStream(true)
            .start();
    String problems = new String(check.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

    assertThat(check.waitFor()).as(problems).isZero();
    assertThat(problems).isEmpty();
  }
}
