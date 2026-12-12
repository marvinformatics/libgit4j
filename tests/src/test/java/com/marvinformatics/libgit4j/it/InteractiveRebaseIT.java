package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.AnnotatedCommit;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Rebase;
import com.marvinformatics.libgit4j.RebaseOptions;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Rewords, edits, squashes and fixes up SHA-1 and SHA-256 commits with {@link Rebase} and compares
 * each rewritten history, trees, authors and messages, with what {@code git rebase -i} writes for
 * the same todo list.
 */
@BothFormats
class InteractiveRebaseIT {

  private static final Signature COMMITTER =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @TempDir Path todoDirectory;

  @Parameter ObjectFormat format;

  private final List<Oid> feature = new ArrayList<>();

  @BeforeEach
  void createAFeatureBehindMain() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    write("a.txt", "a\n");
    commitAll("base");
    git(workTree, "switch", "-q", "-c", "feature");
    write("b.txt", "b\n");
    feature.add(commitAll("add b\n\n#123 keep"));
    write("b.txt", "b\nmore\n");
    feature.add(commitAll("more b\n\nWith a body that\nspans lines.\n;a comment only where core.commentChar is ;"));
    write("b.txt", "b\nmore\nfixed\n");
    feature.add(commitAll("fix b"));
    write("c.txt", "c\n");
    feature.add(commitAll("add c"));
    git(workTree, "switch", "-q", "main");
    write("a.txt", "A\n");
    commitAll("main change");
  }

  @Test
  void squashesAndFixesUpLikeGitRebaseInteractive() throws IOException {
    String expected = gitRebaseInteractive("pick 0\nsquash 1\nfixup 2\npick 3\n");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.squash(COMMITTER, null);
      rebase.next();
      rebase.fixup(COMMITTER);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      assertThat(rebase.next()).isEmpty();
      rebase.finish(null);
    }

    assertThat(history("main..feature")).isEqualTo(expected);
    assertThat(git(workTree, "log", "--format=%s", "main..feature").lines()).containsExactly("add c", "add b");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void rewordsAndEditsLikeGitRebaseInteractive() throws IOException {
    startGitRebaseInteractive("edit 0\nedit 1\npick 2\npick 3\n");
    git(workTree, "commit", "-q", "--amend", "-m", "reworded");
    git(workTree, "rebase", "--continue");
    write("d.txt", "added while editing\n");
    git(workTree, "add", "d.txt");
    git(workTree, "commit", "-q", "--amend", "--no-edit");
    git(workTree, "rebase", "--continue");
    String expected = history("main..by-git");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null);
        Index index = repository.index()) {
      rebase.next();
      rebase.commit(null, COMMITTER, "reworded\n");
      rebase.next();
      write("d.txt", "added while editing\n");
      index.read(true);
      index.addPath("d.txt");
      index.write();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.finish(null);
    }

    assertThat(history("main..feature")).isEqualTo(expected);
  }

  @Test
  void squashesInMemoryLikeGitRebaseInteractive() throws IOException {
    String expected = gitRebaseInteractive("pick 0\nfixup 1\nsquash 2\nsquash 3\n");

    Oid last;
    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit branch = annotated(repository, "feature");
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(branch, upstream, null, new RebaseOptions().inMemory(true))) {
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.fixup(COMMITTER);
      rebase.next();
      rebase.squash(COMMITTER, null);
      rebase.next();
      last = rebase.squash(COMMITTER, null);
      rebase.finish(null);
    }

    assertThat(history("main.." + last)).isEqualTo(expected);
    assertThat(git(workTree, "rev-parse", "feature")).isEqualTo(feature.getLast().toString());
  }

  @Test
  void fixesUpKeepingThePreviousMessageAsItIsLikeGitRebaseInteractive() throws IOException {
    String expected = gitRebaseInteractive("pick 0\nfixup 1\npick 2\npick 3\n");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.fixup(COMMITTER);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.finish(null);
    }

    assertThat(history("main..feature")).isEqualTo(expected).contains("#123 keep");
  }

  @Test
  void squashesWithoutTheLinesOfTheConfiguredCommentCharLikeGitRebaseInteractive() throws IOException {
    git(workTree, "config", "core.commentChar", ";");
    String expected = gitRebaseInteractive("pick 0\nsquash 1\npick 2\npick 3\n");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.squash(COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.finish(null);
    }

    assertThat(history("main..feature")).isEqualTo(expected).doesNotContain(";a comment").contains("#123 keep");
  }

  @Test
  void squashesKeepingEveryLineWithAnAutoCommentCharLikeGitRebaseInteractive() throws IOException {
    git(workTree, "config", "core.commentChar", "auto");
    String byGit = gitRebaseInteractive("pick 0\nsquash 1\npick 2\npick 3\n");
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.squash(COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.next();
      rebase.commit(null, COMMITTER, null);
      rebase.finish(null);
    }

    String ours = history("main..feature");
    assertThat(ours).contains("#123 keep", ";a comment");
    assertThat(withoutGitHeadersAndBlankLines(ours)).isEqualTo(withoutGitHeadersAndBlankLines(byGit));
  }

  private static List<String> withoutGitHeadersAndBlankLines(String history) {
    return history.lines().filter(line -> !line.isBlank() && !line.startsWith("# This is")).toList();
  }

  @Test
  void refusesALeadingSquashInMemoryWhileHeadIsOnTheBranch() {
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit branch = annotated(repository, "feature");
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(branch, upstream, null, new RebaseOptions().inMemory(true))) {
      rebase.next();

      assertThatThrownBy(() -> rebase.squash(COMMITTER, null))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("without a previous commit");
      assertThatThrownBy(() -> rebase.fixup(COMMITTER))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("without a previous commit");
    }
    assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(feature.getLast().toString());
  }

  @Test
  void squashesWithTheMessageGiven() {
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      rebase.next();
      Oid first = rebase.commit(null, COMMITTER, null);
      rebase.next();
      Oid squashed = rebase.squash(COMMITTER, "b in one\n");

      assertThat(git(workTree, "log", "-1", "--format=%B%P", squashed.toString()))
          .isEqualTo("b in one\n" + git(workTree, "rev-parse", first + "^"));
      assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(squashed.toString());
      rebase.abort();
    }
  }

  @Test
  void refusesToSquashBeforeAnyCommitOrStepLikeGit() {
    git(workTree, "switch", "-q", "feature");

    try (Repository repository = Repository.open(workTree);
        AnnotatedCommit upstream = annotated(repository, "main");
        Rebase rebase = repository.rebase(null, upstream, null)) {
      assertThatThrownBy(() -> rebase.fixup(COMMITTER))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("next()");
      rebase.next();
      assertThatThrownBy(() -> rebase.squash(COMMITTER, null))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("without a previous commit");
      assertThat(git(workTree, "rev-parse", "HEAD")).isEqualTo(git(workTree, "rev-parse", "main"));
      rebase.abort();
    }
  }

  private String gitRebaseInteractive(String todo) throws IOException {
    startGitRebaseInteractive(todo);
    return history("main..by-git");
  }

  private void startGitRebaseInteractive(String todo) throws IOException {
    String lines = todo;
    for (int i = 0; i < feature.size(); i++) {
      lines = lines.replace(" " + i + "\n", " " + feature.get(i) + "\n");
    }
    Path todoFile = Files.writeString(todoDirectory.resolve("todo"), lines);
    git(workTree, "branch", "by-git", "feature");
    git(
        workTree,
        "-c",
        "sequence.editor=cp '" + todoFile.toString().replace('\\', '/') + "'",
        "rebase",
        "-q",
        "-i",
        "main",
        "by-git");
  }

  private String history(String range) {
    return git(workTree, "log", "--format=%T %an <%ae> %ad%n%B--", range);
  }

  private static AnnotatedCommit annotated(Repository repository, String branch) {
    try (Reference reference = repository.findReference("refs/heads/" + branch)) {
      return repository.annotatedCommitFromRef(reference);
    }
  }

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }

  private Oid commitAll(String message) {
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", message);
    return Oid.fromString(git(workTree, "rev-parse", "HEAD"));
  }
}
