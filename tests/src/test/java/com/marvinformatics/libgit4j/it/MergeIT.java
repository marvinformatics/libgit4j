package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.AnnotatedCommit;
import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileFavor;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.IndexConflict;
import com.marvinformatics.libgit4j.IndexEntry;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.MergeAnalysis;
import com.marvinformatics.libgit4j.MergeAnalysisResult;
import com.marvinformatics.libgit4j.MergeOptions;
import com.marvinformatics.libgit4j.MergePreference;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.RepositoryState;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Analyses, performs and resolves merges through the public API, in the work tree and in memory, on
 * SHA-1 and SHA-256 repositories, checking each result against the git CLI.
 */
@BothFormats
class MergeIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid base;

  @BeforeEach
  void branchCleanConflictingAndAheadFromACommonBase() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    write("file.txt", "one\ntwo\nthree\n");
    write("other.txt", "other\n");
    commitAll("base");
    base = Oid.fromString(git(workTree, "rev-parse", "HEAD"));
    git(workTree, "branch", "ahead");
    git(workTree, "switch", "-q", "-c", "clean");
    write("file.txt", "one\ntwo\nTHREE\n");
    commitAll("clean");
    git(workTree, "switch", "-q", "-c", "conflict", "main");
    write("file.txt", "theirs\ntwo\nthree\n");
    commitAll("conflict");
    git(workTree, "switch", "-q", "main");
    write("file.txt", "ours\ntwo\nthree\n");
    commitAll("ours");
    git(workTree, "switch", "-q", "ahead");
    write("other.txt", "ahead\n");
    commitAll("ahead");
    git(workTree, "switch", "-q", "main");
  }

  @Test
  void analysesUpToDateFastForwardAndDivergedMerges() {
    git(workTree, "config", "merge.ff", "only");
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit baseCommit = repository.findAnnotatedCommit(base);
        AnnotatedCommit clean = repository.annotatedCommitFromRevspec("clean");
        AnnotatedCommit main = repository.annotatedCommitFromRevspec("main");
        Reference ahead = repository.findReference("refs/heads/ahead")) {
      assertThat(repository.mergeAnalysis(List.of(baseCommit)))
          .isEqualTo(new MergeAnalysisResult(Set.of(MergeAnalysis.UP_TO_DATE), MergePreference.FASTFORWARD_ONLY));
      assertThat(repository.mergeAnalysis(List.of(clean)).analysis()).containsExactly(MergeAnalysis.NORMAL);
      assertThat(repository.mergeAnalysis(List.of(main)).analysis()).containsExactly(MergeAnalysis.UP_TO_DATE);
      assertThat(repository.mergeAnalysisForRef(ahead, List.of(main)).analysis())
          .containsExactly(MergeAnalysis.NORMAL);
      git(workTree, "switch", "-q", "ahead");
      git(workTree, "reset", "-q", "--hard", base.toString());
      assertThat(repository.mergeAnalysis(List.of(main)).analysis())
          .containsExactlyInAnyOrder(MergeAnalysis.FASTFORWARD, MergeAnalysis.NORMAL);
      git(workTree, "config", "merge.ff", "false");
      assertThat(repository.mergeAnalysis(List.of(main)).preference()).isEqualTo(MergePreference.NO_FASTFORWARD);
    }
  }

  @Test
  void namesAnnotatedCommitsByHowTheyWereFound() {
    try (Repository repository = Repository.open(workTree);
        Reference clean = repository.findReference("refs/heads/clean");
        AnnotatedCommit fromRef = repository.annotatedCommitFromRef(clean);
        AnnotatedCommit fromId = repository.findAnnotatedCommit(base);
        AnnotatedCommit fromFetchHead =
            repository.annotatedCommitFromFetchHead("main", "https://example.invalid/r.git", base)) {
      assertThat(fromRef.id()).hasToString(git(workTree, "rev-parse", "clean"));
      assertThat(fromRef.refName()).contains("refs/heads/clean");
      assertThat(fromId.id()).isEqualTo(base);
      assertThat(fromId.refName()).isEmpty();
      assertThat(fromFetchHead.id()).isEqualTo(base);
      assertThat(fromFetchHead.refName()).contains("main");
      assertThatThrownBy(() -> repository.annotatedCommitFromRevspec("missing"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void mergesCleanlyAndCommitsWithBothParents() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Reference clean = repository.findReference("refs/heads/clean");
        AnnotatedCommit theirs = repository.annotatedCommitFromRef(clean)) {
      repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());

      assertThat(repository.state()).isEqualTo(RepositoryState.MERGE);
      assertThat(repository.message()).hasValueSatisfying(m -> assertThat(m).startsWith("Merge branch 'clean'"));
      assertThat(workTree.resolve("file.txt")).hasContent("ours\ntwo\nTHREE");
      try (Index index = repository.index()) {
        assertThat(index.hasConflicts()).isFalse();
        Oid head = repository.referenceNameToId("HEAD");
        repository.commit(
            "HEAD", AUTHOR, AUTHOR, repository.message().orElseThrow(), index.writeTree(), List.of(head, theirs.id()));
      }
      repository.stateCleanup();

      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
      assertThat(repository.message()).isEmpty();
    }
    assertThat(git(workTree, "log", "-1", "--format=%P")).isEqualTo(oid("HEAD~1") + " " + oid("clean"));
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void leavesConflictsInTheIndexAndMarkersInTheWorkTree() throws IOException {
    mergeConflict();

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("UU file.txt");
    assertThat(Files.readString(workTree.resolve("file.txt")))
        .contains("<<<<<<< ", "ours", "=======", "theirs", ">>>>>>> ");
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      assertThat(index.hasConflicts()).isTrue();
      List<IndexConflict> conflicts = index.conflicts();
      assertThat(conflicts).hasSize(1);
      IndexConflict conflict = conflicts.getFirst();
      assertThat(conflict.path()).isEqualTo("file.txt");
      assertThat(conflict.ancestor().map(IndexEntry::id)).contains(oid(":1:file.txt"));
      assertThat(conflict.ours().map(IndexEntry::id)).contains(oid(":2:file.txt"));
      assertThat(conflict.theirs().map(IndexEntry::id)).contains(oid(":3:file.txt"));
      assertThat(index.conflict("file.txt")).contains(conflict);
      assertThat(index.conflict("other.txt")).isEmpty();
    }
  }

  @Test
  void resolvesAConflictByStagingTheFile() throws IOException {
    mergeConflict();
    write("file.txt", "resolved\ntwo\nthree\n");

    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      index.conflictRemove("file.txt");
      assertThat(index.hasConflicts()).isFalse();
      assertThat(index.conflict("file.txt")).isEmpty();
      index.addPath("file.txt");
      index.write();

      assertThat(index.hasConflicts()).isFalse();
      index.conflictRemove("file.txt");
      assertThatThrownBy(() -> index.conflictRemove("missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  file.txt");
  }

  @Test
  void removesTheMergeMessageButStaysInTheMerge() {
    mergeConflict();

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.message()).isPresent();

      repository.messageRemove();

      assertThat(repository.message()).isEmpty();
      assertThat(repository.state()).isEqualTo(RepositoryState.MERGE);
    }
    assertThat(workTree.resolve(".git/MERGE_MSG")).doesNotExist();
    assertThat(workTree.resolve(".git/MERGE_HEAD")).exists();
  }

  @Test
  void rereadsTheIndexAfterTheCliChangedIt() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      Oid before = index.writeTree();
      write("new.txt", "new\n");
      git(workTree, "add", "new.txt");
      assertThat(index.writeTree()).isEqualTo(before);

      index.read(false);

      assertThat(index.writeTree()).hasToString(git(workTree, "write-tree"));
    }
  }

  @Test
  void refusesToMergeNothing() {
    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.mergeAnalysis(List.of()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A merge needs at least one commit to merge");
      assertThatThrownBy(() -> repository.merge(List.of(), new MergeOptions(), new CheckoutOptions()))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A merge needs at least one commit to merge");
    }
  }

  @Test
  void checksOutOneSideOfAConflict() throws IOException {
    mergeConflict();

    try (Repository repository = Repository.open(workTree)) {
      repository.checkoutIndex(null, new CheckoutOptions().force(true).useOurs(true));
      assertThat(workTree.resolve("file.txt")).hasContent("ours\ntwo\nthree");

      repository.checkoutIndex(null, new CheckoutOptions().force(true).useTheirs(true));
      assertThat(workTree.resolve("file.txt")).hasContent("theirs\ntwo\nthree");
    }
  }

  @Test
  void checksOutAroundLocalChangesOnlyWhenConflictsAreAllowed() throws IOException {
    write("other.txt", "local\n");

    try (Repository repository = Repository.open(workTree);
        GitObject ahead = repository.revParse("ahead")) {
      assertThatThrownBy(() -> repository.checkoutTree(ahead))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(workTree.resolve("file.txt")).hasContent("ours\ntwo\nthree");

      repository.checkoutTree(ahead, new CheckoutOptions().allowConflicts(true));
    }

    assertThat(workTree.resolve("file.txt")).hasContent("one\ntwo\nthree");
    assertThat(workTree.resolve("other.txt")).hasContent("local");
  }

  @Test
  void failsAtTheFirstConflictWhenAsked() {
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit theirs = repository.annotatedCommitFromRevspec("conflict")) {
      assertThatThrownBy(
              () -> repository.merge(List.of(theirs), new MergeOptions().failOnConflict(true), new CheckoutOptions()))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MERGE_CONFLICT));
      assertThatThrownBy(() -> repository.mergeCommits(head(), theirs.id(), new MergeOptions().failOnConflict(true)))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MERGE_CONFLICT));
    }
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void mergesCommitsInMemoryWithoutTouchingTheWorkTree() {
    try (Repository repository = Repository.open(workTree);
        Index merged = repository.mergeCommits(head(), oid("conflict"), new MergeOptions())) {
      assertThat(merged.hasConflicts()).isTrue();
      merged.conflictCleanup();
      assertThat(merged.hasConflicts()).isFalse();
    }
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void settlesOverlappingChangesByFileFavor() {
    assertThat(mergedFile(FileFavor.OURS)).isEqualTo("ours\ntwo\nthree");
    assertThat(mergedFile(FileFavor.THEIRS)).isEqualTo("theirs\ntwo\nthree");
    assertThat(mergedFile(FileFavor.UNION)).isEqualTo("ours\ntheirs\ntwo\nthree");
  }

  @Test
  void mergesTreesWithAGivenBase() {
    try (Repository repository = Repository.open(workTree);
        Index merged =
            repository.mergeTrees(tree(base.toString()), tree("main"), tree("clean"), new MergeOptions())) {
      Oid tree = merged.writeTreeTo(repository);
      assertThat(git(workTree, "show", tree + ":file.txt")).isEqualTo("ours\ntwo\nTHREE");
    }
  }

  @Test
  void mergesUnrelatedTreesWithoutABase() throws IOException {
    git(workTree, "switch", "-q", "--orphan", "unrelated");
    write("new.txt", "new\n");
    commitAll("unrelated");
    git(workTree, "switch", "-q", "main");

    try (Repository repository = Repository.open(workTree);
        Index merged = repository.mergeTrees(null, tree("main"), tree("unrelated"), new MergeOptions())) {
      assertThat(merged.hasConflicts()).isFalse();
      assertThat(merged.writeTreeTo(repository))
          .hasToString(
              git(workTree, "merge-tree", "--write-tree", "--allow-unrelated-histories", "main", "unrelated"));
    }
  }

  @Test
  void followsRenamesUnlessToldNotTo() throws IOException {
    git(workTree, "switch", "-q", "-c", "renamed", base.toString());
    git(workTree, "mv", "file.txt", "moved.txt");
    commitAll("renamed");
    git(workTree, "switch", "-q", "main");

    try (Repository repository = Repository.open(workTree);
        Index withRenames = repository.mergeCommits(head(), oid("renamed"), new MergeOptions());
        Index withoutRenames = repository.mergeCommits(head(), oid("renamed"), new MergeOptions().findRenames(false))) {
      assertThat(withRenames.hasConflicts()).isFalse();
      Oid tree = withRenames.writeTreeTo(repository);
      assertThat(git(workTree, "show", tree + ":moved.txt")).isEqualTo("ours\ntwo\nthree");
      assertThat(withoutRenames.conflicts()).extracting(IndexConflict::path).containsExactly("file.txt");
    }
  }

  private String mergedFile(FileFavor favor) {
    try (Repository repository = Repository.open(workTree);
        Index merged = repository.mergeCommits(head(), oid("conflict"), new MergeOptions().fileFavor(favor))) {
      assertThat(merged.hasConflicts()).isFalse();
      return git(workTree, "show", merged.writeTreeTo(repository) + ":file.txt");
    }
  }

  private void mergeConflict() {
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit theirs = repository.annotatedCommitFromRevspec("conflict")) {
      repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());
      assertThat(repository.state()).isEqualTo(RepositoryState.MERGE);
    }
  }

  private Oid head() {
    return oid("HEAD");
  }

  private Oid oid(String revision) {
    return Oid.fromString(git(workTree, "rev-parse", revision));
  }

  private Oid tree(String revision) {
    return oid(revision + "^{tree}");
  }

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }

  private void commitAll(String message) {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", message);
  }
}
