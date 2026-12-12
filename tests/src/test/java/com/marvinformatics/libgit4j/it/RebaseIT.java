package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.AnnotatedCommit;
import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FileFavor;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.MergeOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Rebase;
import com.marvinformatics.libgit4j.RebaseOperation;
import com.marvinformatics.libgit4j.RebaseOperationType;
import com.marvinformatics.libgit4j.RebaseOptions;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.RepositoryState;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Rebases branches through the public API, in the work tree and in memory, on SHA-1 and SHA-256
 * repositories, checking each result against {@code git rebase}.
 */
@BothFormats
class RebaseIT {

  private static final Signature COMMITTER =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  private Oid addB;
  private Oid changeOne;

  @BeforeEach
  void createAMainLineAFeatureAndAClash() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    write("a.txt", "one\ntwo\nthree\n");
    commitAll("base");
    git(workTree, "switch", "-q", "-c", "feature");
    write("b.txt", "b\n");
    addB = commitAll("add b");
    write("a.txt", "ONE\ntwo\nthree\n");
    changeOne = commitAll("change one");
    git(workTree, "switch", "-q", "-c", "clash", "main");
    write("a.txt", "one\ntwo\n3rd\n");
    commitAll("clash three");
    git(workTree, "switch", "-q", "main");
    write("a.txt", "one\ntwo\nTHREE\n");
    commitAll("main three");
  }

  @Test
  void rebasesABranchOntoItsUpstreamLikeGit() {
    List<String> expectedTrees = treesAfterGitRebase("feature", "main", "main");
    git(workTree, "switch", "-q", "feature");
    Oid main = oid("main");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      assertThat(rebase.operationCount()).isEqualTo(2);
      assertThat(rebase.operation(0)).isEqualTo(new RebaseOperation(RebaseOperationType.PICK, addB, Optional.empty()));
      assertThat(rebase.operation(1).id()).isEqualTo(changeOne);
      assertThatThrownBy(() -> rebase.operation(2)).isInstanceOf(IndexOutOfBoundsException.class);
      assertThat(rebase.currentOperation()).isEmpty();
      assertThat(rebase.originalHeadName()).contains("refs/heads/feature");
      assertThat(rebase.originalHeadId()).contains(changeOne);
      assertThat(rebase.ontoName()).contains("main");
      assertThat(rebase.ontoId()).contains(main);
      assertThat(repository.state()).isEqualTo(RepositoryState.REBASE_MERGE);

      List<Oid> rebased = applyAll(rebase);
      rebase.finish(null);

      assertThat(rebase.currentOperation()).hasValue(1);
      assertThat(rebased).hasSize(2);
      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(git(workTree, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("feature");
    assertThat(git(workTree, "rev-parse", "feature~2")).isEqualTo(main.toString());
    assertThat(trees("main..feature")).isEqualTo(expectedTrees);
    assertThat(git(workTree, "log", "--format=%s by %cn", "main..feature").lines())
        .containsExactly("change one by libgit4j", "add b by libgit4j");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void stopsAtAConflictAndResumesWhereItStopped() throws IOException {
    git(workTree, "switch", "-q", "clash");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      assertThat(rebase.next()).isPresent();
      assertThatThrownBy(() -> rebase.commit(null, COMMITTER, null))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNMERGED));
    }
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("UU a.txt");
    write("a.txt", "one\ntwo\nresolved\n");
    git(workTree, "add", "a.txt");

    try (Repository repository = Repository.open(workTree);
        Rebase rebase = repository.openRebase()) {
      assertThat(rebase.currentOperation()).hasValue(0);
      assertThat(rebase.originalHeadName()).contains("refs/heads/clash");
      rebase.commit(null, COMMITTER, "clash resolved");
      assertThat(rebase.next()).isEmpty();
      rebase.finish(COMMITTER);
    }
    assertThat(git(workTree, "log", "--format=%s", "main..clash")).isEqualTo("clash resolved");
    assertThat(git(workTree, "show", "clash:a.txt")).isEqualTo("one\ntwo\nresolved");
  }

  @Test
  void settlesConflictsWithTheMergeOptionsGiven() {
    git(workTree, "switch", "-q", "clash");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(
            null,
            upstream,
            null,
            new RebaseOptions().mergeOptions(new MergeOptions().fileFavor(FileFavor.THEIRS)))) {
      applyAll(rebase);
      rebase.finish(null);
    }

    assertThat(git(workTree, "show", "clash:a.txt")).isEqualTo("one\ntwo\n3rd");
    assertThat(git(workTree, "rev-parse", "clash~1")).isEqualTo(git(workTree, "rev-parse", "main"));
  }

  @Test
  void recordsQuietForToolsThatResumeTheRebase() throws IOException {
    git(workTree, "switch", "-q", "feature");
    Path quiet = workTree.resolve(".git/rebase-merge/quiet");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main")) {
      try (Rebase rebase = repository.rebase(null, upstream, null)) {
        assertThat(Files.readString(quiet)).isEqualTo("\n");
        rebase.abort();
      }
      try (Rebase rebase = repository.rebase(null, upstream, null, new RebaseOptions().quiet(true))) {
        assertThat(Files.readString(quiet)).isEqualTo("t\n");
        rebase.abort();
      }
    }
  }

  @Test
  void carriesNotesOverOnlyToTheNotesRefGiven() {
    git(workTree, "notes", "add", "-m", "reviewed", "feature");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      applyAll(rebase);
      rebase.finish(COMMITTER);
    }
    assertThat(git(workTree, "log", "-1", "--format=%N", "feature")).isEmpty();

    git(workTree, "reset", "-q", "--hard", changeOne.toString());
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase =
            repository.rebase(null, upstream, null, new RebaseOptions().rewriteNotesRef("refs/notes/commits"))) {
      applyAll(rebase);
      rebase.finish(COMMITTER);
    }
    assertThat(git(workTree, "log", "-1", "--format=%N", "feature")).isEqualTo("reviewed");
  }

  @Test
  void refusesTheNextStepOverAnUncommittedOneOnTheSameFile() throws IOException {
    git(workTree, "switch", "-q", "-c", "twice", "main~1");
    write("a.txt", "one\ntwo\nthree\nfour\n");
    commitAll("add four");
    write("a.txt", "one\ntwo\nthree\nfour\nfive\n");
    commitAll("add five");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      assertThat(rebase.next()).isPresent();
      assertThatThrownBy(rebase::next)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(rebase.currentOperation()).hasValue(1);

      rebase.abort();
    }
    assertThat(git(workTree, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("twice");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void requiresACommitter() {
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      assertThatThrownBy(() -> rebase.commit(null, null, null))
          .isInstanceOf(NullPointerException.class)
          .hasMessage("committer");
      rebase.abort();
    }
  }

  @Test
  void abortPutsTheBranchAndWorkTreeBack() {
    git(workTree, "switch", "-q", "clash");
    Oid clash = oid("clash");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.abort();

      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(git(workTree, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("clash");
    assertThat(oid("HEAD")).isEqualTo(clash);
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void rebasesOntoAnotherBaseLikeGitRebaseOnto() {
    List<String> expectedTrees = treesAfterGitRebase("feature", "clash", "--onto", "clash", "feature~1");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit branch = annotated(repository, "feature");
        AnnotatedCommit upstream = repository.findAnnotatedCommit(addB);
        AnnotatedCommit onto = annotated(repository, "clash");
        Rebase rebase = repository.rebase(branch, upstream, onto)) {
      assertThat(rebase.operationCount()).isEqualTo(1);
      assertThat(rebase.ontoName()).contains("clash");
      applyAll(rebase);
      rebase.finish(null);
    }

    assertThat(trees("clash..feature")).isEqualTo(expectedTrees);
    assertThat(git(workTree, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("feature");
  }

  @Test
  void rebasesInMemoryWithoutTouchingTheRepository() {
    List<String> expectedTrees = treesAfterGitRebase("feature", "main", "main");
    String status = git(workTree, "status", "--porcelain");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit branch = annotated(repository, "feature");
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(branch, upstream, null, new RebaseOptions().inMemory(true))) {
      List<String> trees = new ArrayList<>();
      while (rebase.next().isPresent()) {
        try (Index index = rebase.inMemoryIndex()) {
          assertThat(index.hasConflicts()).isFalse();
        }
        trees.add(git(workTree, "rev-parse", rebase.commit(null, COMMITTER, null) + "^{tree}"));
      }

      assertThat(trees).isEqualTo(expectedTrees.reversed());
      assertThat(rebase.originalHeadName()).isEmpty();
      assertThat(rebase.originalHeadId()).isEmpty();
      assertThat(repository.state()).isEqualTo(RepositoryState.CLEAN);
    }
    assertThat(oid("feature")).isEqualTo(changeOne);
    assertThat(git(workTree, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("main");
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(status);
  }

  @Test
  void leavesConflictsInTheInMemoryIndex() {
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit branch = annotated(repository, "clash");
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(branch, upstream, null, new RebaseOptions().inMemory(true))) {
      rebase.next();

      try (Index index = rebase.inMemoryIndex()) {
        assertThat(index.conflict("a.txt")).isPresent();
      }
      assertThatThrownBy(() -> rebase.commit(null, COMMITTER, null))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNMERGED));
    }
  }

  @Test
  void reportsACommitUpstreamAlreadyHasAsApplied() throws IOException {
    git(workTree, "switch", "-q", "-c", "again", "main~1");
    write("a.txt", "one\ntwo\nTHREE\n");
    commitAll("main three again");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      assertThatThrownBy(() -> rebase.commit(null, COMMITTER, null))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.APPLIED));
      assertThat(rebase.next()).isEmpty();
      rebase.finish(null);
    }
    assertThat(oid("again")).isEqualTo(oid("main"));
  }

  @Test
  void refusesToStartWhereGitWouldNot() throws IOException {
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit feature = annotated(repository, "feature")) {
      assertThatThrownBy(() -> repository.rebase(feature, null, null))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A rebase needs an upstream or a commit to rebase onto");
      assertThatThrownBy(repository::openRebase)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      write("a.txt", "dirty\n");
      assertThatThrownBy(() -> repository.rebase(null, feature, null))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.REBASE));
      git(workTree, "checkout", "--", "a.txt");

      try (Rebase rebase = repository.rebase(null, feature, null)) {
        assertThatThrownBy(() -> repository.rebase(null, feature, null))
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.errorClass()).isEqualTo(ErrorClass.REBASE));
        assertThatThrownBy(rebase::inMemoryIndex).isInstanceOf(GitException.class);
        rebase.abort();
      }
    }
  }

  private List<Oid> applyAll(Rebase rebase) {
    List<Oid> commits = new ArrayList<>();
    while (rebase.next().isPresent()) {
      commits.add(rebase.commit(null, COMMITTER, null));
    }
    return commits;
  }

  private List<String> treesAfterGitRebase(String branch, String onto, String... rebaseArguments) {
    String copy = branch + "-by-git";
    git(workTree, "branch", copy, branch);
    List<String> command = new ArrayList<>(List.of("rebase", "-q"));
    command.addAll(List.of(rebaseArguments));
    command.add(copy);
    git(workTree, command.toArray(String[]::new));
    List<String> trees = trees(onto + ".." + copy);
    git(workTree, "switch", "-q", "main");
    return trees;
  }

  private List<String> trees(String range) {
    return git(workTree, "log", "--format=%T", range).lines().toList();
  }

  private static AnnotatedCommit annotated(Repository repository, String branch) {
    try (Reference reference = repository.findReference("refs/heads/" + branch)) {
      return repository.annotatedCommitFromRef(reference);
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
