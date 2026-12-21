package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static com.marvinformatics.libgit4j.it.GitCli.gitWithInput;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.Delta;
import com.marvinformatics.libgit4j.Diff;
import com.marvinformatics.libgit4j.DiffDelta;
import com.marvinformatics.libgit4j.DiffFindOptions;
import com.marvinformatics.libgit4j.DiffFormat;
import com.marvinformatics.libgit4j.DiffOptions;
import com.marvinformatics.libgit4j.DiffStats;
import com.marvinformatics.libgit4j.FileMode;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks the {@code Repository.diff*} methods and {@link Diff} against {@code git diff}. */
@BothFormats
class DiffIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));
  private static final String LONG = IntStream.rangeClosed(1, 20).mapToObj(i -> "line " + i + "\n").collect(Collectors.joining());

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid firstTree;
  private Oid secondTree;
  private String first;
  private String second;

  @BeforeEach
  void commitAModifyARenameAnAddAndADelete() throws IOException {
    try (Repository repository =
            Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
        Index index = repository.index()) {
      Files.writeString(workTree.resolve("modified.txt"), "one\ntwo\nthree\n");
      Files.writeString(workTree.resolve("long.txt"), LONG);
      Files.writeString(workTree.resolve("gone.txt"), "gone\n");
      index.addAll();
      index.write();
      firstTree = index.writeTree();
      Oid firstCommit = repository.commit("HEAD", AUTHOR, AUTHOR, "first", firstTree, List.of());

      Files.writeString(workTree.resolve("modified.txt"), "one\n2\nthree\nfour\n");
      Files.move(workTree.resolve("long.txt"), workTree.resolve("moved.txt"));
      Files.delete(workTree.resolve("gone.txt"));
      Files.writeString(workTree.resolve("new.txt"), "new\n");
      index.addAll();
      index.write();
      secondTree = index.writeTree();
      Oid secondCommit = repository.commit("HEAD", AUTHOR, AUTHOR, "second", secondTree, List.of(firstCommit));
      first = firstCommit.toString();
      second = secondCommit.toString();
    }
  }

  @Test
  void savesTheStatsOfAnUnchangedFileIntoTheIndexLikeGitDiffUnlessTheIndexIsIgnored() throws IOException {
    try (Repository repository = Repository.open(workTree)) {
      assertThat(indexChangedBy(
              "2020-01-01T00:00:00Z", () -> repository.diffIndexToWorkTree(new DiffOptions())))
          .isTrue();
      assertThat(indexChangedBy(
              "2021-01-01T00:00:00Z", () -> repository.diffTreeToWorkTreeWithIndex(secondTree, new DiffOptions())))
          .isTrue();
      assertThat(indexChangedBy(
              "2022-01-01T00:00:00Z", () -> repository.diffTreeToWorkTree(secondTree, new DiffOptions())))
          .isFalse();
    }
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  private boolean indexChangedBy(String unchangedFileModified, Supplier<Diff> diffing) throws IOException {
    Path indexFile = workTree.resolve(".git/index");
    Files.setLastModifiedTime(workTree.resolve("modified.txt"), FileTime.from(Instant.parse(unchangedFileModified)));
    byte[] before = Files.readAllBytes(indexFile);
    try (Diff diff = diffing.get()) {
      assertThat(diff.deltas()).isEmpty();
    }
    return !Arrays.equals(Files.readAllBytes(indexFile), before);
  }

  @Test
  void diffsTwoTreesLikeGitDiff() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(firstTree, secondTree, new DiffOptions())) {
      assertThat(diff.deltas())
          .extracting(DiffDelta::status, delta -> delta.newFile().path())
          .containsExactly(
              tuple(Delta.DELETED, "gone.txt"),
              tuple(Delta.DELETED, "long.txt"),
              tuple(Delta.MODIFIED, "modified.txt"),
              tuple(Delta.ADDED, "moved.txt"),
              tuple(Delta.ADDED, "new.txt"));
      assertThat(diff.toText(DiffFormat.NAME_STATUS)).isEqualTo(git(workTree, "diff", "--name-status", "--no-renames", first, second) + "\n");
      assertThat(diff.toText(DiffFormat.PATCH))
          .isEqualTo(git(workTree, "diff", "--no-renames", "--abbrev=7", first, second) + "\n");
      assertThat(diff.stats()).isEqualTo(new DiffStats(5, 23, 22));
    }
    assertThat(git(workTree, "diff", "--shortstat", "--no-renames", first, second))
        .isEqualTo(" 5 files changed, 23 insertions(+), 22 deletions(-)");
  }

  @Test
  void findsRenamesAndReadsBothSidesOfADelta() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(firstTree, secondTree, new DiffOptions()).findSimilar()) {
      DiffDelta renamed = diff.deltas().stream().filter(delta -> delta.status() == Delta.RENAMED).findFirst().orElseThrow();

      assertThat(renamed.oldFile().path()).isEqualTo("long.txt");
      assertThat(renamed.newFile().path()).isEqualTo("moved.txt");
      assertThat(renamed.oldFile().id()).isEqualTo(renamed.newFile().id());
      assertThat(renamed.newFile().id().toString()).isEqualTo(git(workTree, "rev-parse", second + ":moved.txt"));
      assertThat(renamed.newFile().mode()).isEqualTo(FileMode.BLOB);
      assertThat(renamed.similarity()).isEqualTo(100);
      assertThat(diff.stats().filesChanged()).isEqualTo(4);
    }
  }

  @Test
  void patchIdMatchesGitPatchIdAndIsSetForAnEmptyDiff() {
    try (Repository repository = Repository.open(workTree);
        Diff diff = repository.diffTreeToTree(firstTree, secondTree, new DiffOptions());
        Diff empty = repository.diffTreeToTree(firstTree, firstTree, new DiffOptions())) {
      String cli = gitWithInput(workTree, git(workTree, "diff-tree", "-p", "--no-renames", first, second) + "\n",
          "patch-id", "--stable");

      assertThat(diff.patchId()).hasToString(cli.substring(0, cli.indexOf(' ')));
      assertThat(empty.patchId()).isNotNull().isNotEqualTo(diff.patchId());
    }
  }

  @Test
  void anEmptyTreeSideAddsOrDeletesEverythingAndReverseSwapsSides() {
    try (Repository repository = Repository.open(workTree);
        Diff added = repository.diffTreeToTree(null, firstTree, new DiffOptions());
        Diff reversed = repository.diffTreeToTree(firstTree, null, new DiffOptions().reverse(true))) {
      assertThat(added.deltas()).extracting(DiffDelta::status).containsOnly(Delta.ADDED).hasSize(3);
      assertThat(added.deltas().getFirst().oldFile().mode()).isEqualTo(FileMode.UNREADABLE);
      assertThat(reversed.toText(DiffFormat.RAW)).isEqualTo(added.toText(DiffFormat.RAW));
    }
  }

  @Test
  void diffsTheIndexAndTheWorkTree() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      Files.writeString(workTree.resolve("new.txt"), "staged\n");
      index.addPath("new.txt");
      index.write();
      Files.writeString(workTree.resolve("modified.txt"), "unstaged\n");
      Files.writeString(workTree.resolve("untracked.txt"), "untracked\n");
    }

    try (Repository repository = Repository.open(workTree);
        Diff staged = repository.diffTreeToIndex(secondTree, new DiffOptions());
        Diff unstaged = repository.diffIndexToWorkTree(new DiffOptions());
        Diff withUntracked = repository.diffIndexToWorkTree(new DiffOptions().includeUntracked(true));
        Diff both = repository.diffTreeToWorkTreeWithIndex(secondTree, new DiffOptions());
        Diff onlyNew = repository.diffTreeToWorkTreeWithIndex(secondTree, new DiffOptions().pathspecs(List.of("new.txt")))) {
      assertThat(staged.toText(DiffFormat.NAME_STATUS)).isEqualTo(git(workTree, "diff", "--cached", "--name-status") + "\n");
      assertThat(unstaged.toText(DiffFormat.NAME_STATUS)).isEqualTo(git(workTree, "diff", "--name-status") + "\n");
      assertThat(withUntracked.deltas()).extracting(DiffDelta::status).containsExactly(Delta.MODIFIED, Delta.UNTRACKED);
      assertThat(both.toText(DiffFormat.NAME_STATUS)).isEqualTo(git(workTree, "diff", "--name-status", "HEAD") + "\n");
      assertThat(onlyNew.toText(DiffFormat.NAME_ONLY)).isEqualTo("new.txt\n");
      assertThat(staged.merge(unstaged).toText(DiffFormat.NAME_STATUS)).isEqualTo(both.toText(DiffFormat.NAME_STATUS));
    }
  }

  @Test
  void theWorkTreeAgainstATreeIgnoresTheIndex() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.removePath("new.txt");
      index.write();
    }

    try (Repository repository = Repository.open(workTree);
        Commit head = repository.findCommit(Oid.fromString(second));
        Diff withoutIndex = repository.diffTreeToWorkTree(head.treeId(), new DiffOptions());
        Diff withIndex = repository.diffTreeToWorkTreeWithIndex(head.treeId(), new DiffOptions())) {
      assertThat(withoutIndex.deltas()).isEmpty();
      assertThat(withIndex.toText(DiffFormat.NAME_STATUS)).isEqualTo("D\tnew.txt\n");
    }
  }

  @Test
  void ignoresWhitespaceAndLimitsContextWhenAsked() throws IOException {
    Files.writeString(workTree.resolve("modified.txt"), "one\n2  \nthree\nFOUR\n");

    try (Repository repository = Repository.open(workTree);
        Diff ignoring = repository.diffIndexToWorkTree(new DiffOptions().ignoreWhitespaceEol(true));
        Diff noContext = repository.diffIndexToWorkTree(new DiffOptions().contextLines(0))) {
      assertThat(ignoring.stats()).isEqualTo(new DiffStats(1, 1, 1));
      assertThat(noContext.stats()).isEqualTo(new DiffStats(1, 2, 2));
      assertThat(noContext.toText(DiffFormat.PATCH)).isEqualTo(git(workTree, "diff", "-U0", "--abbrev=7") + "\n");
    }
  }
}
