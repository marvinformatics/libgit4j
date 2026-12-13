package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchRuntimeException;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks that {@link Failures#runEach} runs every step and loses none of their failures. */
class FailuresTest {

  @Test
  void runsEveryStepAfterAFailureAndKeepsEachFailure() {
    List<String> ran = new ArrayList<>();
    IllegalStateException moveBack = new IllegalStateException("move back");
    IllegalStateException stillAside = new IllegalStateException("Cannot restore b.txt");
    IllegalStateException reread = new IllegalStateException("index read");

    RuntimeException failure =
        catchRuntimeException(
            () ->
                Failures.runEach(
                    List.of(
                        () -> {
                          ran.add("move back");
                          throw moveBack;
                        },
                        () -> ran.add("second move back"),
                        () -> {
                          ran.add("restore");
                          throw stillAside;
                        },
                        () -> {
                          ran.add("index read");
                          throw reread;
                        })));

    assertThat(ran).containsExactly("move back", "second move back", "restore", "index read");
    assertThat(failure).isSameAs(moveBack);
    assertThat(failure.getSuppressed()).containsExactly(stillAside, reread);
  }
}
