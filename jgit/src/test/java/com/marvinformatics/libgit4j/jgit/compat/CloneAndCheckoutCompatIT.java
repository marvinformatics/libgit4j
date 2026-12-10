package com.marvinformatics.libgit4j.jgit.compat;

import static com.marvinformatics.libgit4j.jgit.compat.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;

import com.marvinformatics.libgit4j.jgit.compat.scenario.PorcelainScenarios;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CloneAndCheckoutCompatIT {

  @TempDir Path tmp;

  private Path origin;
  private String firstCommit;
  private String tipCommit;

  @BeforeEach
  void createOrigin() {
    origin = GitCli.repository(tmp.resolve("fixtures/origin"), "sha1", Map.of("package.json", "{}"));
    firstCommit = git(origin, "rev-parse", "HEAD");
    tipCommit = GitCli.commit(origin, Map.of("src/main.sql", "SELECT 1;"), "second");
    git(origin, "tag", "v1", firstCommit);
  }

  @Test
  void givenTipCommit_whenShallowFetchedAndCheckedOut_thenBothImplementationsAgree() {
    Map<String, Object> results = compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "shallowFetchCommit", url(origin), dir, tipCommit),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "shallowFetchCommit", url(origin), dir, tipCommit));

    assertThat(results).containsEntry("head", tipCommit).containsEntry("shallow", "true");
  }

  @Test
  void givenNonTipCommit_whenShallowFetched_thenBothImplementationsAgree() {
    Map<String, Object> results = compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "shallowFetchCommit", url(origin), dir, firstCommit),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "shallowFetchCommit", url(origin), dir, firstCommit));

    assertThat(results).containsEntry("head", firstCommit);
  }

  @Test
  void givenAbbreviatedCommit_whenClonedAndCheckedOut_thenBothImplementationsAgree() {
    String abbreviated = firstCommit.substring(0, 7);

    Map<String, Object> results = compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, abbreviated),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, abbreviated));

    assertThat(results).containsEntry("head", firstCommit).containsEntry("branch", "(detached)");
  }

  @Test
  void givenBranchName_whenClonedAndCheckedOut_thenBothImplementationsAgree() {
    Map<String, Object> results = compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, "main"),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, "main"));

    assertThat(results).containsEntry("head", tipCommit).containsEntry("branch", "main");
  }

  @Test
  void givenUnknownAbbreviatedCommit_whenCheckedOut_thenBothThrowRefNotFound() {
    Map<String, Object> results = compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, "abc1234"),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "fullCloneCheckout", url(origin), dir, "abc1234"));

    assertThat(results)
        .containsEntry("scenario", Map.of("checkout", "throws org.eclipse.jgit.api.errors.RefNotFoundException"));
  }

  @Test
  void givenMissingRemote_whenCloned_thenBothFailTheSameWay() {
    String missing = tmp.resolve("fixtures/missing").toUri().toString();

    compare(
        dir -> Implementation.JGIT.run(PorcelainScenarios.class, "fullCloneCheckout", missing, dir, "main"),
        dir -> Implementation.LIBGIT4J.run(PorcelainScenarios.class, "fullCloneCheckout", missing, dir, "main"));
  }

  @Test
  void givenSubmodules_whenPopulated_thenBothImplementationsAgree() {
    Path lib = GitCli.repository(tmp.resolve("fixtures/lib"), "sha1", Map.of("lib.sql", "SELECT 2;"));
    String parentTip = GitCli.addSubmodule(origin, url(lib), "vendor/lib");

    Map<String, Object> results = compare(
        dir -> populate(Implementation.JGIT, dir),
        dir -> populate(Implementation.LIBGIT4J, dir));

    assertThat(results).containsEntry("head", parentTip);
    assertThat(results.get("files").toString()).contains("vendor/lib/lib.sql");
  }

  @Test
  void givenUserConfigOverride_whenRepositoryConfigIsRead_thenFetchAutoGcIsOffInBoth() {
    Map<String, Object> results = compare(
        dir -> openAfterClone(Implementation.JGIT, dir),
        dir -> openAfterClone(Implementation.LIBGIT4J, dir));

    assertThat(results).containsEntry("scenario", Map.of("autoGc", false));
  }

  private Object populate(Implementation implementation, String dir) {
    git(tmp, "clone", "-q", url(origin), dir);
    return implementation.run(PorcelainScenarios.class, "populateSubmodules", dir);
  }

  private Object openAfterClone(Implementation implementation, String dir) {
    git(tmp, "clone", "-q", url(origin), dir);
    return implementation.run(PorcelainScenarios.class, "fetchAutoGcDisabledThroughSystemReader", dir);
  }

  private Map<String, Object> compare(Scenario reference, Scenario candidate) {
    Map<String, Object> expected = observe(reference, tmp.resolve("jgit"));
    Map<String, Object> actual = observe(candidate, tmp.resolve("libgit4j"));
    assertThat(actual).isEqualTo(expected);
    return actual;
  }

  private static Map<String, Object> observe(Scenario scenario, Path dir) {
    Map<String, Object> observed = new LinkedHashMap<>();
    observed.put("scenario", scenario.run(dir.toString()));
    if (dir.resolve(".git").toFile().exists()) {
      observed.put("head", git(dir, "rev-parse", "HEAD"));
      GitCli.Result branch = GitCli.run(dir, "symbolic-ref", "-q", "--short", "HEAD");
      observed.put("branch", branch.exitCode() == 0 ? branch.out() : "(detached)");
      observed.put("shallow", git(dir, "rev-parse", "--is-shallow-repository"));
      observed.put("files", GitCli.files(dir));
      observed.put("status", git(dir, "status", "--porcelain", "--ignore-submodules=none"));
      observed.put("marker", GitCli.run(dir, "config", "--get", "libgit4j-test.marker").out());
    } else {
      observed.put("directory", dir.toFile().exists() ? "left behind" : "absent");
    }
    return observed;
  }

  private static String url(Path repository) {
    return repository.toUri().toString();
  }

  @FunctionalInterface
  private interface Scenario {
    Object run(String dir);
  }
}
