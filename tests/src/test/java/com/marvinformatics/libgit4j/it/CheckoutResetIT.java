package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.ResetType;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.TreeBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Checks out, discards, cleans, resets and finds merge bases through the public API in a work tree
 * on SHA-1 and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class CheckoutResetIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid first;
  private Oid second;

  @BeforeEach
  void commitTwiceOnMainAndBranchFeatureFromTheFirst() throws IOException {
    try (Repository repository =
            Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
        Index index = repository.index()) {
      Files.writeString(workTree.resolve(".gitignore"), "*.log\n");
      Files.writeString(workTree.resolve("a.txt"), "one\n");
      Files.writeString(workTree.resolve("b.txt"), "b\n");
      index.addAll();
      index.write();
      first = repository.commit("HEAD", AUTHOR, AUTHOR, "first", index.writeTree(), List.of());
      Files.writeString(workTree.resolve("a.txt"), "two\n");
      index.addPath("a.txt");
      index.write();
      second = repository.commit("HEAD", AUTHOR, AUTHOR, "second", index.writeTree(), List.of(first));
      repository.branch("feature", first, false).close();
    }
  }

  @Test
  void discardsLocalChangesToSomePathsOnly() throws IOException {
    Files.writeString(workTree.resolve("a.txt"), "changed\n");
    Files.writeString(workTree.resolve("b.txt"), "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().force(true).paths(List.of("a.txt")));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("two");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M b.txt");
  }

  @Test
  void cleansUntrackedFilesButKeepsIgnoredOnesAndTrackedChanges() throws IOException {
    Files.writeString(workTree.resolve("b.txt"), "changed\n");
    Files.writeString(workTree.resolve("untracked.txt"), "untracked\n");
    Files.writeString(workTree.resolve("build.log"), "ignored\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().removeUntracked(true));
    }

    assertThat(workTree.resolve("untracked.txt")).doesNotExist();
    assertThat(git(workTree, "status", "--porcelain", "--ignored").lines()).containsExactly(" M b.txt", "!! build.log");
  }

  @Test
  void cleansIgnoredFilesOnlyLikeGitCleanCapitalX() throws IOException {
    Files.writeString(workTree.resolve("untracked.txt"), "untracked\n");
    Files.writeString(workTree.resolve("build.log"), "ignored\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().removeIgnored(true));
    }

    assertThat(workTree.resolve("build.log")).doesNotExist();
    assertThat(git(workTree, "status", "--porcelain", "--ignored")).isEqualTo("?? untracked.txt");
  }

  @Test
  void recreatesDeletedFilesInASafeCheckoutOnlyWhenAsked() throws IOException {
    Files.delete(workTree.resolve("b.txt"));

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions());
      assertThat(workTree.resolve("b.txt")).doesNotExist();

      repository.checkoutHead(new CheckoutOptions().recreateMissing(true));
    }

    assertThat(workTree.resolve("b.txt")).hasContent("b");
  }

  @Test
  void readsPathsLiterallyWithPathspecMatchingDisabled() throws IOException {
    Files.writeString(workTree.resolve("a.txt"), "changed\n");
    Files.writeString(workTree.resolve("b.txt"), "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutHead(new CheckoutOptions().force(true).paths(List.of("*.txt")).disablePathspecMatch(true));
      assertThat(git(workTree, "status", "--porcelain").lines()).containsExactly(" M a.txt", " M b.txt");

      repository.checkoutHead(new CheckoutOptions().force(true).paths(List.of("*.txt")));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void restoresTheWorkTreeFromTheStagedContent() throws IOException {
    stageAndThenChangeA();

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutIndex(null, new CheckoutOptions().force(true));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("staged");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
  }

  @Test
  void restoresTheWorkTreeFromAnIndexPassedExplicitly() throws IOException {
    stageAndThenChangeA();

    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      repository.checkoutIndex(index, new CheckoutOptions().force(true));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("staged");
  }

  private void stageAndThenChangeA() throws IOException {
    Files.writeString(workTree.resolve("a.txt"), "staged\n");
    git(workTree, "add", "a.txt");
    Files.writeString(workTree.resolve("a.txt"), "changed\n");
  }

  @Test
  void checksOutABranchLikeGitSwitch() {
    try (Repository repository = Repository.open(workTree);
        GitObject feature = repository.revParse("refs/heads/feature")) {
      repository.checkoutTree(feature);
      repository.setHead("refs/heads/feature");
    }

    assertThat(git(workTree, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/feature");
    assertThat(workTree.resolve("a.txt")).hasContent("one");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void softResetMovesTheBranchAndKeepsTheIndex() {
    reset(ResetType.SOFT);

    assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(first.toString());
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
  }

  @Test
  void mixedResetAlsoResetsTheIndex() {
    reset(ResetType.MIXED);

    assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(first.toString());
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M a.txt");
  }

  @Test
  void hardResetAlsoResetsTheWorkTree() {
    reset(ResetType.HARD);

    assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(first.toString());
    assertThat(workTree.resolve("a.txt")).hasContent("one");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void unstagesAPathLikeGitResetPath() throws IOException {
    Files.writeString(workTree.resolve("a.txt"), "staged\n");
    git(workTree, "add", "a.txt");

    try (Repository repository = Repository.open(workTree);
        GitObject head = repository.revParse("HEAD")) {
      repository.resetDefault(head, List.of("a.txt"));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M a.txt");
    assertThat(workTree.resolve("a.txt")).hasContent("staged");
  }

  @Test
  void removesAPathFromTheIndexWithoutATarget() throws IOException {
    Files.writeString(workTree.resolve("new.txt"), "new\n");
    git(workTree, "add", "new.txt");

    try (Repository repository = Repository.open(workTree)) {
      repository.resetDefault(null, List.of("new.txt"));

      assertThatThrownBy(() -> repository.resetDefault(null, List.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("resetDefault needs at least one pathspec");
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("?? new.txt");
  }

  @Test
  void findsMergeBasesLikeGitMergeBase() {
    try (Repository repository = Repository.open(workTree)) {
      Oid side = commit(repository, "refs/heads/side", "side", List.of(first));
      Oid orphan = commit(repository, "refs/heads/orphan", "orphan", List.of());

      assertThat(repository.mergeBase(second, side))
          .contains(first)
          .hasValueSatisfying(base -> assertThat(base).hasToString(git(workTree, "merge-base", "main", "side")));
      assertThat(repository.mergeBases(second, side)).containsExactly(first);
      assertThat(repository.mergeBaseMany(List.of(second, side))).contains(first);
      assertThat(repository.mergeBasesMany(List.of(second, side))).containsExactly(first);
      String octopus = git(workTree, "merge-base", "--octopus", "main", "side", "feature");
      assertThat(repository.mergeBaseOctopus(List.of(second, side, first)))
          .hasValueSatisfying(base -> assertThat(base).hasToString(octopus));
      assertThat(repository.mergeBase(second, orphan)).isEmpty();
      assertThat(repository.mergeBases(second, orphan)).isEmpty();
      assertThat(repository.mergeBaseOctopus(List.of(second, side, orphan))).isEmpty();
      assertThatThrownBy(() -> repository.mergeBaseMany(List.of(second)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A merge base needs at least two commits, not 1");
    }
  }

  private void reset(ResetType type) {
    try (Repository repository = Repository.open(workTree);
        GitObject target = repository.revParse(first.toString())) {
      repository.reset(target, type);
    }
  }

  private static Oid commit(Repository repository, String branch, String name, List<Oid> parents) {
    try (TreeBuilder tree = repository.treeBuilder()) {
      tree.insert(name, repository.blob(name.getBytes(StandardCharsets.UTF_8)), FileMode.BLOB);
      return repository.commit(branch, AUTHOR, AUTHOR, name, tree.write(), parents);
    }
  }
}
