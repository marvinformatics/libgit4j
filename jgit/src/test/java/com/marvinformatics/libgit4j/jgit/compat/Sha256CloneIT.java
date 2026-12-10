package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.jgit.compat.scenario.PorcelainScenarios;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// SHA-256 repositories: real JGit cannot read them, so only libgit4j-jgit runs these scenarios
/// and the git CLI provides the expected results.
class Sha256CloneIT {

  @TempDir Path tmp;

  private Path origin;
  private String firstCommit;
  private String tipCommit;

  @BeforeEach
  void createOrigin() {
    origin = GitCli.repository(tmp.resolve("fixtures/origin"), "sha256", Map.of("package.json", "{}"));
    firstCommit = git(origin, "rev-parse", "HEAD");
    tipCommit = GitCli.commit(origin, Map.of("src/main.sql", "SELECT 1;"), "second");
  }

  @Test
  void givenSha256Commit_whenShallowFetchedIntoFreshInit_thenRepositoryBecomesSha256() {
    Path dir = tmp.resolve("clone");

    Object result = Implementation.LIBGIT4J.run(PorcelainScenarios.class, "shallowFetchCommit", url(origin), dir.toString(), tipCommit);

    assertThat(tipCommit).hasSize(64);
    assertThat(result).isEqualTo(Map.of("isId", true, "checkout", "(detached)"));
    assertThat(git(dir, "rev-parse", "--show-object-format")).isEqualTo("sha256");
    assertThat(git(dir, "rev-parse", "HEAD")).isEqualTo(tipCommit);
    assertThat(git(dir, "rev-parse", "--is-shallow-repository")).isEqualTo("true");
    assertThat(GitCli.files(dir)).containsExactly("package.json", "src/main.sql");
  }

  @Test
  void givenAbbreviatedSha256Commit_whenClonedAndCheckedOut_thenResolvesLocally() {
    Path dir = tmp.resolve("clone");

    Object result = Implementation.LIBGIT4J.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir.toString(), firstCommit.substring(0, 7));

    assertThat(result).isEqualTo(Map.of("checkout", "(detached)"));
    assertThat(git(dir, "rev-parse", "HEAD")).isEqualTo(firstCommit);
    assertThat(GitCli.files(dir)).containsExactly("package.json");
  }

  @Test
  void givenSha256ParentAndChild_whenSubmodulesPopulated_thenChildIsInitialized() {
    Path lib = GitCli.repository(tmp.resolve("fixtures/lib"), "sha256", Map.of("lib.sql", "SELECT 2;"));
    String libCommit = git(lib, "rev-parse", "HEAD");
    GitCli.addSubmodule(origin, url(lib), "vendor/lib");
    Path dir = tmp.resolve("clone");
    git(tmp, "clone", "-q", url(origin), dir.toString());

    Object result = Implementation.LIBGIT4J.run(PorcelainScenarios.class, "populateSubmodules", dir.toString());

    assertThat(result)
        .isEqualTo(
            Map.of(
                "init", List.of("vendor/lib"),
                "subsections", List.of("vendor/lib"),
                "url.vendor/lib", url(lib),
                "update", List.of("vendor/lib"),
                "status", Map.of("vendor/lib", "vendor/lib " + libCommit.substring(0, 7) + " [INITIALIZED]")));
    assertThat(git(dir.resolve("vendor/lib"), "rev-parse", "HEAD")).isEqualTo(libCommit);
    assertThat(git(dir, "config", "--get", "libgit4j-test.marker")).isEqualTo("saved");
  }

  private static String url(Path repository) {
    return repository.toUri().toString();
  }
}
