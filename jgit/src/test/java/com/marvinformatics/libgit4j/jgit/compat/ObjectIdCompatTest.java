package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.Compat.assertSameResult;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;

import com.marvinformatics.libgit4j.jgit.compat.scenario.ObjectIdScenarios;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectIdCompatTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "0123456789012345678901234567890123456789",
        "abc1234567890123456789012345678901234567",
        "ffffffffffffffffffffffffffffffffffffffff",
        "ABCDEF0123456789abcdef0123456789ABCDEF01",
        "0000000000000000000000000000000000000000",
        "012345678901234567890123456789012345678",
        "g123456789012345678901234567890123456789",
        "",
        "abc1234",
      })
  void givenHex_whenParsedAsObjectId_thenMatchesJGit(String hex) {
    assertSameResult(ObjectIdScenarios.class, "describe", hex);
  }

  @ParameterizedTest
  @CsvSource({
    "abc1234, abc1234567890123456789012345678901234567",
    "abc1235, abc1234567890123456789012345678901234567",
    "abc1233, abc1234567890123456789012345678901234567",
    "a, abc1234567890123456789012345678901234567",
    "ab, 0123456789012345678901234567890123456789",
    "ABC12, abc1234567890123456789012345678901234567",
    "abc1234567890123456789012345678901234567, abc1234567890123456789012345678901234567",
    "zz, abc1234567890123456789012345678901234567",
  })
  void givenAbbreviation_whenComparedToId_thenMatchesJGit(String abbreviation, String id) {
    assertSameResult(ObjectIdScenarios.class, "abbreviated", abbreviation, id);
  }

  @Test
  void givenSha256Hex_whenCheckedAndParsed_thenAcceptedWhereJGitRejects() {
    String sha256 = "abc1234567890123456789012345678901234567890123456789012345678901";

    assertThat(Implementation.JGIT.run(ObjectIdScenarios.class, "isIdAndParse", sha256))
        .isEqualTo("false/throws org.eclipse.jgit.errors.InvalidObjectIdException");
    assertThat(Implementation.LIBGIT4J.run(ObjectIdScenarios.class, "isIdAndParse", sha256))
        .isEqualTo("true/" + sha256);
  }

  @Test
  void givenStaticFactories_whenCalled_thenMatchJGit() {
    assertSameResult(ObjectIdScenarios.class, "statics");
  }

  @Test
  void givenIds_whenSorted_thenOrderMatchesJGit() {
    Object sorted =
        assertSameResult(
            ObjectIdScenarios.class,
            "sorted",
            List.of(
                "ffffffffffffffffffffffffffffffffffffffff",
                "0123456789012345678901234567890123456789",
                "8000000000000000000000000000000000000000",
                "7fffffffffffffffffffffffffffffffffffffff"));

    assertThat(sorted)
        .isEqualTo(
            List.of(
                "0123456789012345678901234567890123456789",
                "7fffffffffffffffffffffffffffffffffffffff",
                "8000000000000000000000000000000000000000",
                "ffffffffffffffffffffffffffffffffffffffff"));
  }

  @Test
  void givenSha1Id_whenDescribed_thenScenarioObservedEveryField() {
    Object described =
        assertSameResult(
            ObjectIdScenarios.class, "describe", "abc1234567890123456789012345678901234567");

    assertThat(described)
        .asInstanceOf(MAP)
        .containsEntry("abbreviate7", "abc1234")
        .containsEntry("toString", "AnyObjectId[abc1234567890123456789012345678901234567]");
  }
}
