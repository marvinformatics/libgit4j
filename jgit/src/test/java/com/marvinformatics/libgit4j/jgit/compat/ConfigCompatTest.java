package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.Compat.assertSameResult;

import com.marvinformatics.libgit4j.jgit.compat.scenario.ConfigScenarios;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigCompatTest {

  @Test
  void givenSubmoduleEntries_whenRewritten_thenLookupsMatchJGit() {
    assertSameResult(ConfigScenarios.class, "submoduleUrlRewrite");
  }

  @Test
  void givenEntries_whenUnset_thenSubsectionsMatchJGit() {
    assertSameResult(ConfigScenarios.class, "unsetAndSections");
  }

  @Test
  void givenBaseConfig_whenChildOverrides_thenResolutionMatchesJGit() {
    assertSameResult(ConfigScenarios.class, "baseChain");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {"true", "TRUE", "yes", "on", "1", "false", "No", "off", "0", "", "maybe", " true"})
  void givenBooleanValue_whenRead_thenMatchesJGit(String value) {
    assertSameResult(ConfigScenarios.class, "booleanValue", value);
  }

  @Test
  void givenSetBoolean_whenRead_thenMatchesJGit() {
    assertSameResult(ConfigScenarios.class, "setBoolean");
  }

  @ParameterizedTest
  @ValueSource(strings = {"5", " 7 ", "1k", "2m", "1g", "-3", "x", "", "3000000000"})
  void givenIntegerValue_whenRead_thenMatchesJGit(String value) {
    assertSameResult(ConfigScenarios.class, "intValue", value);
  }

  @Test
  void givenConstants_whenRead_thenMatchJGit() {
    assertSameResult(ConfigScenarios.class, "constants");
  }
}
