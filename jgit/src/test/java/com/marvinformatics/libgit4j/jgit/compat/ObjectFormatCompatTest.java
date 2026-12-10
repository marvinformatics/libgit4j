package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.Compat.assertSameResult;

import com.marvinformatics.libgit4j.jgit.compat.scenario.ObjectFormatScenarios;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectFormatCompatTest {

  @ParameterizedTest
  @ValueSource(strings = {"SHA1", "SHA256"})
  void givenFormat_whenDescribed_thenMatchesJGit(String format) {
    assertSameResult(ObjectFormatScenarios.class, "describe", format);
  }

  @Test
  void givenSha1_whenWellKnownIdsRead_thenMatchJGit() {
    assertSameResult(ObjectFormatScenarios.class, "sha1Ids");
  }

  @Test
  void givenLookups_whenCalled_thenMatchJGit() {
    assertSameResult(ObjectFormatScenarios.class, "statics");
  }
}
