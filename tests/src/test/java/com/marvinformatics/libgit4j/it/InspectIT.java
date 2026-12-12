package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Revwalk;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Sort;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Reads history and state through the public API, {@link Revwalk} and {@link Commit}'s fields, on
 * SHA-1 and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class InspectIT {

  @TempDir Path directory;

  @Parameter ObjectFormat format;

  private Oid a;
  private Oid b;
  private Oid c;
  private Oid d;
  private Oid merge;

  @BeforeEach
  void createAHistoryWithAMerge() {
    try (Repository repository = init()) {
      a = commit(repository, "refs/heads/main", "a", 1, List.of());
      b = commit(repository, "refs/heads/main", "b", 2, List.of(a));
      c = commit(repository, "refs/heads/main", "c", 3, List.of(b));
      d = commit(repository, "refs/heads/side", "d", 4, List.of(a));
      merge = commit(repository, "refs/heads/main", "merge", 5, List.of(c, d));
    }
  }

  @Test
  void walksFromHeadInTimeOrderReversedAndAlongFirstParents() {
    try (Repository repository = Repository.open(directory)) {
      assertThat(walk(repository, walk -> walk.pushHead().sorting(EnumSet.of(Sort.TIME))))
          .containsExactly(merge, d, c, b, a);
      assertThat(walk(repository, walk -> walk.pushHead().sorting(EnumSet.of(Sort.TIME, Sort.REVERSE))))
          .containsExactly(a, b, c, d, merge);
      assertThat(walk(repository, walk -> walk.pushHead().sorting(EnumSet.of(Sort.TIME)).firstParentOnly()))
          .containsExactly(merge, c, b, a);
    }
    assertThat(git(directory, "rev-list", "--first-parent", "HEAD")).isEqualTo(lines(merge, c, b, a));
  }

  @Test
  void walksRangesAndLeavesOutHiddenCommits() {
    try (Repository repository = Repository.open(directory)) {
      assertThat(walk(repository, walk -> walk.pushRange(a + ".." + c))).containsExactly(c, b);
      assertThat(walk(repository, walk -> walk.push(merge).hide(c).sorting(EnumSet.of(Sort.TIME))))
          .containsExactly(merge, d);
      assertThat(walk(repository, walk -> walk.pushReference("refs/heads/side").hideReference("refs/heads/main")))
          .isEmpty();
      assertThat(walk(repository, walk -> walk.pushGlob("refs/heads/*").hideHead())).isEmpty();
    }
    assertThat(git(directory, "rev-list", a + ".." + c)).isEqualTo(lines(c, b));
  }

  @Test
  void aResetWalkStartsAgainFromScratch() {
    try (Repository repository = Repository.open(directory);
        Revwalk walk = repository.revwalk()) {
      walk.sorting(EnumSet.of(Sort.TIME, Sort.REVERSE)).push(b);
      assertThat(walk.next()).contains(a);
      walk.reset().push(c);

      assertThat(walk).containsExactly(c, b, a);
      assertThat(walk.next()).isEmpty();
    }
  }

  @Test
  void aResetWalkFollowsEveryParentAgain() {
    try (Repository repository = Repository.open(directory);
        Revwalk walk = repository.revwalk()) {
      walk.firstParentOnly().sorting(EnumSet.of(Sort.TIME)).push(merge);
      assertThat(walk).containsExactly(merge, c, b, a);
      walk.reset().sorting(EnumSet.of(Sort.TIME)).push(merge);

      assertThat(walk).containsExactly(merge, d, c, b, a);
    }
  }

  @Test
  void aWalkWithNothingPushedIsEmptyAndAnUnknownReferenceFails() {
    try (Repository repository = Repository.open(directory);
        Revwalk walk = repository.revwalk()) {
      assertThat(walk).isEmpty();
      assertThatThrownBy(() -> walk.pushReference("refs/heads/missing"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.REFERENCE))
          .hasMessageContaining("refs/heads/missing");
    }
  }

  @Test
  void readsACommitsAuthorCommitterParentsAndTree() {
    try (Repository repository = Repository.open(directory);
        Commit commit = repository.findCommit(merge)) {
      assertThat(commit.author()).isEqualTo(signature("Author", 5));
      assertThat(commit.committer()).isEqualTo(signature("Committer", 5));
      assertThat(commit.parentIds()).containsExactly(c, d);
      assertThat(commit.treeId().toString()).isEqualTo(git(directory, "rev-parse", merge + "^{tree}"));
    }
    assertThat(git(directory, "log", "-1", "--format=%an <%ae> %ad|%cn <%ce> %cd|%P", "--date=iso-strict", merge.toString()))
        .isEqualTo(
            "Author <author@example.invalid> 2026-01-05T00:00:00-03:00|Committer <committer@example.invalid>"
                + " 2026-01-05T00:00:00-03:00|" + c + " " + d);
  }

  @Test
  void findCommitFailsForAnUnknownId() {
    try (Repository repository = Repository.open(directory)) {
      Oid unknown = Oid.fromString(format == ObjectFormat.SHA1 ? "1".repeat(40) : "1".repeat(64));

      assertThatThrownBy(() -> repository.findCommit(unknown))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  private Repository init() {
    return Repository.init(directory, new InitOptions().bare(true).objectFormat(format).initialBranch("main"));
  }

  private static Oid commit(Repository repository, String branch, String name, int day, List<Oid> parents) {
    try (TreeBuilder tree = repository.treeBuilder()) {
      tree.insert(name, repository.blob(name.getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      return repository.commit(
          branch, signature("Author", day), signature("Committer", day), name, tree.write(), parents);
    }
  }

  private static Signature signature(String name, int day) {
    return new Signature(
        name,
        name.toLowerCase() + "@example.invalid",
        OffsetDateTime.parse("2026-01-0" + day + "T00:00:00-03:00"));
  }

  private static List<Oid> walk(Repository repository, Consumer<Revwalk> configure) {
    try (Revwalk walk = repository.revwalk()) {
      configure.accept(walk);
      List<Oid> ids = new ArrayList<>();
      walk.forEach(ids::add);
      return ids;
    }
  }

  private static String lines(Oid... ids) {
    return Arrays.stream(ids).map(Oid::toString).collect(Collectors.joining("\n"));
  }
}
