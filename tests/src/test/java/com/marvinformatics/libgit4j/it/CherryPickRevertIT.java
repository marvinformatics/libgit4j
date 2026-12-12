package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.CherrypickOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileFavor;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.MergeOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.RepositoryState;
import com.marvinformatics.libgit4j.RevertOptions;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Cherry-picks and reverts commits through the public API, in the work tree and in memory, on SHA-1
 * and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class CherryPickRevertIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid addB;
  private Oid changeOne;
  private Oid mainThree;
  private Oid merge;

  @BeforeEach
  void createFeatureCommitsAMainLineAndAMerge() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    write("a.txt", "one\ntwo\nthree\n");
    commitAll("base");
    git(workTree, "switch", "-q", "-c", "feature");
    write("b.txt", "b\n");
    addB = commitAll("add b");
    write("a.txt", "ONE\ntwo\nthree\n");
    changeOne = commitAll("change one");
    git(workTree, "switch", "-q", "main");
    write("a.txt", "one\ntwo\nTHREE\n");
    mainThree = commitAll("main three");
    write("a.txt", "uno\ntwo\nTHREE\n");
    commitAll("main one");
    git(workTree, "switch", "-q", "-c", "side");
    write("c.txt", "c\n");
    commitAll("add c");
    git(workTree, "switch", "-q", "-c", "merged", "main");
    git(workTree, "merge", "-q", "--no-ff", "-m", "merge side", "side");
    merge = oid("HEAD");
    git(workTree, "switch", "-q", "main");
  }

  @Test
  void cherryPicksACommitAndCommitsItLikeGit() {
    try (Repository repository = Repository.open(workTree)) {
      repository.cherrypick(addB);

      assertThat(repository.state()).isEqualTo(RepositoryState.CHERRY_PICK);
      assertThat(repository.message()).contains("add b\n");
      assertThat(workTree.resolve(".git/CHERRY_PICK_HEAD")).hasContent(addB.toString());
      assertThat(git(workTree, "status", "--porcelain")).isEqualTo("A  b.txt");
      try (Index index = repository.index()) {
        repository.commit(
            "HEAD", AUTHOR, AUTHOR, repository.message().orElseThrow(), index.writeTree(), List.of(oid("HEAD")));
      }
      repository.stateCleanup();

      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(git(workTree, "log", "-1", "--format=%s")).isEqualTo("add b");
    assertThat(git(workTree, "diff", "--name-only", "HEAD~1", "HEAD")).isEqualTo("b.txt");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void leavesAConflictingPickInTheIndex() {
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      repository.cherrypick(changeOne);

      index.read(false);
      assertThat(index.hasConflicts()).isTrue();
      assertThat(repository.state()).isEqualTo(RepositoryState.CHERRY_PICK);
    }
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("UU a.txt");
  }

  @Test
  void settlesAConflictingPickWithMergeOptions() {
    try (Repository repository = Repository.open(workTree)) {
      repository.cherrypick(
          changeOne, new CherrypickOptions().mergeOptions(new MergeOptions().fileFavor(FileFavor.THEIRS)));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("ONE\ntwo\nTHREE");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
  }

  @Test
  void checksOutTheSideTheCheckoutOptionsName() {
    try (Repository repository = Repository.open(workTree)) {
      repository.cherrypick(
          changeOne, new CherrypickOptions().checkoutOptions(new CheckoutOptions().useTheirs(true)));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("ONE\ntwo\nthree");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("UU a.txt");
  }

  @Test
  void refusesToPickOverLocalChangesLikeGit() throws IOException {
    write("a.txt", "local\ntwo\nTHREE\n");

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.cherrypick(changeOne, new CherrypickOptions()))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThatThrownBy(() -> repository.cherrypick(
              changeOne, new CherrypickOptions().checkoutOptions(new CheckoutOptions().force(true))))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));

      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(workTree.resolve("a.txt")).hasContent("local\ntwo\nTHREE");
  }

  @Test
  void cherryPicksAMergeCommitOnlyWithAMainline() {
    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.cherrypick(merge, new CherrypickOptions()))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC));
      assertThatThrownBy(() -> repository.cherrypickCommit(merge, oid("HEAD"), 0, new MergeOptions()))
          .isInstanceOf(GitException.class)
          .hasMessageContaining("mainline branch is not specified");
      assertThatThrownBy(() -> new CherrypickOptions().mainline(-1))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("mainline must be 0, or a 1-based parent number, not -1");
      Oid missing = Oid.fromString("0".repeat(merge.toString().length()));
      assertThatThrownBy(() -> repository.cherrypickCommit(missing, missing, -1, new MergeOptions()))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> repository.revertCommit(missing, missing, -1, new MergeOptions()))
          .isInstanceOf(IllegalArgumentException.class);

      repository.cherrypick(merge, new CherrypickOptions().mainline(1));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("A  c.txt");
  }

  @Test
  void cherryPicksInMemoryWithoutTouchingTheWorkTree() {
    try (Repository repository = Repository.open(workTree);
        Index picked = repository.cherrypickCommit(addB, oid("HEAD"), 0, new MergeOptions())) {
      Oid tree = picked.writeTreeTo(repository);

      assertThat(git(workTree, "ls-tree", "--name-only", tree.toString()).lines()).containsExactly("a.txt", "b.txt");
      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void revertsACommitLikeGitRevertNoCommit() {
    try (Repository repository = Repository.open(workTree)) {
      repository.revert(mainThree);

      assertThat(repository.state()).isEqualTo(RepositoryState.REVERT);
      assertThat(repository.message()).hasValueSatisfying(m -> assertThat(m).startsWith("Revert \"main three\""));
      assertThat(workTree.resolve(".git/REVERT_HEAD")).hasContent(mainThree.toString());
    }

    assertThat(workTree.resolve("a.txt")).hasContent("uno\ntwo\nthree");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
  }

  @Test
  void revertsAConflictWithTheCheckoutOptionsGiven() throws IOException {
    write("a.txt", "uno\ntwo\n3rd\n");
    commitAll("drift");

    try (Repository repository = Repository.open(workTree)) {
      repository.revert(mainThree, new RevertOptions().checkoutOptions(new CheckoutOptions().useOurs(true)));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("uno\ntwo\n3rd");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("UU a.txt");
  }

  @Test
  void settlesAConflictingRevertWithMergeOptions() throws IOException {
    write("a.txt", "uno\ntwo\n3rd\n");
    commitAll("drift");

    try (Repository repository = Repository.open(workTree)) {
      repository.revert(mainThree, new RevertOptions().mergeOptions(new MergeOptions().fileFavor(FileFavor.OURS)));

      assertThat(repository.state()).isEqualTo(RepositoryState.REVERT);
    }

    assertThat(workTree.resolve("a.txt")).hasContent("uno\ntwo\n3rd");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void conflictsWhenRevertingInMemoryUnderLaterChanges() throws IOException {
    write("a.txt", "uno\ntwo\n3rd\n");
    Oid drift = commitAll("drift");

    try (Repository repository = Repository.open(workTree);
        Index conflicted = repository.revertCommit(mainThree, drift, 0, new MergeOptions());
        Index favored = repository.revertCommit(mainThree, drift, 0, new MergeOptions().fileFavor(FileFavor.OURS))) {
      assertThat(conflicted.hasConflicts()).isTrue();
      assertThat(favored.hasConflicts()).isFalse();
      assertThat(favored.writeTreeTo(repository)).isEqualTo(oid(drift + "^{tree}"));
    }
  }

  @Test
  void revertsAMergeInMemoryBackToAParent() {
    try (Repository repository = Repository.open(workTree);
        Index reverted = repository.revertCommit(merge, merge, 1, new MergeOptions())) {
      assertThatThrownBy(() -> repository.revert(merge, new RevertOptions()))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.GENERIC));
      assertThatThrownBy(() -> repository.revertCommit(merge, merge, 0, new MergeOptions()))
          .isInstanceOf(GitException.class)
          .hasMessageContaining("mainline branch is not specified");

      assertThat(reverted.writeTreeTo(repository)).isEqualTo(oid(merge + "^1^{tree}"));
    }
  }

  private Oid oid(String revision) {
    return Oid.fromString(git(workTree, "rev-parse", revision));
  }

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }

  private Oid commitAll(String message) {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", message);
    return oid("HEAD");
  }
}
