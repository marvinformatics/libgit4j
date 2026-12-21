package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Status;
import com.marvinformatics.libgit4j.StatusEntry;
import com.marvinformatics.libgit4j.StatusOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/** Checks {@link Repository#statuses} and {@link Repository#statusFile} against {@code git status}. */
@BothFormats
class StatusIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  @BeforeEach
  void commitThreeFilesAndAGitignore() throws IOException {
    try (Repository repository =
            Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main"));
        Index index = repository.index()) {
      Files.writeString(workTree.resolve(".gitignore"), "*.log\n");
      for (String name : List.of("modified.txt", "deleted.txt", "staged.txt", "moved.txt")) {
        Files.writeString(workTree.resolve(name), name + "\n".repeat(20) + "the same content\n");
      }
      index.addAll();
      index.write();
      repository.commit("HEAD", AUTHOR, AUTHOR, "files", index.writeTree(), List.of());
    }
  }

  @Test
  void savesTheStatsOfAnUnchangedFileIntoTheIndexLikeGitStatus() throws IOException {
    Path file = workTree.resolve("modified.txt");
    Path indexFile = workTree.resolve(".git/index");
    Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2020-01-01T00:00:00Z")));
    byte[] before = Files.readAllBytes(indexFile);

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statuses()).isEmpty();
    }

    assertThat(Files.readAllBytes(indexFile)).isNotEqualTo(before);
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void followsItsOptionsOverStatusConfigThatWouldShowUntrackedFilesAndRenames() throws IOException {
    changeTheWorkTreeAndIndex();
    git(workTree, "config", "status.showUntrackedFiles", "all");
    git(workTree, "config", "status.renames", "true");
    StatusEntry untracked = entry("untracked/file.txt", Status.WORKTREE_NEW);
    StatusEntry renamed = new StatusEntry("renamed.txt", "moved.txt", Set.of(Status.INDEX_RENAMED));

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statuses(new StatusOptions().includeUntracked(false)))
          .doesNotContain(untracked)
          .contains(entry("renamed.txt", Status.INDEX_NEW), entry("moved.txt", Status.INDEX_DELETED));
      assertThat(repository.statuses(new StatusOptions().detectRenames(true)))
          .contains(untracked, renamed);
    }
  }

  @Test
  void reportsWhatGitStatusReports() throws IOException {
    changeTheWorkTreeAndIndex();

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statuses())
          .containsExactly(
              entry("added.txt", Status.INDEX_NEW),
              entry("deleted.txt", Status.WORKTREE_DELETED),
              entry("modified.txt", Status.WORKTREE_MODIFIED),
              entry("moved.txt", Status.INDEX_DELETED),
              entry("renamed.txt", Status.INDEX_NEW),
              entry("staged.txt", Status.INDEX_MODIFIED, Status.WORKTREE_MODIFIED),
              entry("untracked/file.txt", Status.WORKTREE_NEW));
    }
    assertThat(git(workTree, "status", "--porcelain", "--untracked-files=all", "--no-renames"))
        .isEqualTo(
            """
            A  added.txt
             D deleted.txt
             M modified.txt
            D  moved.txt
            A  renamed.txt
            MM staged.txt
            ?? untracked/file.txt""");
  }

  @Test
  void pairsRenamesIncludesIgnoredFilesAndLimitsToPathspecsWhenAsked() throws IOException {
    changeTheWorkTreeAndIndex();

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statuses(new StatusOptions().detectRenames(true).pathspecs(List.of("*.txt"))))
          .contains(new StatusEntry("renamed.txt", "moved.txt", Set.of(Status.INDEX_RENAMED)))
          .doesNotContain(entry("moved.txt", Status.INDEX_DELETED));
      assertThat(repository.statuses(new StatusOptions().includeIgnored(true).includeUntracked(false)))
          .contains(entry("build.log", Status.IGNORED))
          .doesNotContain(entry("untracked/file.txt", Status.WORKTREE_NEW));
      assertThat(repository.statuses(new StatusOptions().pathspecs(List.of("untracked"))))
          .containsExactly(entry("untracked/file.txt", Status.WORKTREE_NEW));
    }
  }

  @Test
  void readsTheStatusOfOneFile() throws IOException {
    changeTheWorkTreeAndIndex();

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statusFile("staged.txt")).containsExactlyInAnyOrder(Status.INDEX_MODIFIED, Status.WORKTREE_MODIFIED);
      assertThat(repository.statusFile(".gitignore")).isEmpty();
      assertThat(repository.statusShouldIgnore("not/yet/there.log")).isTrue();
      assertThat(repository.statusShouldIgnore("not/yet/there.txt")).isFalse();
      assertThatThrownBy(() -> repository.statusFile("missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void aCleanWorkTreeHasNoStatusAndABareRepositoryHasNone(@TempDir Path bare) {
    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.statuses()).isEmpty();
    }
    try (Repository repository = Repository.init(bare, new InitOptions().bare(true).objectFormat(format))) {
      assertThatThrownBy(repository::statuses)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.BARE_REPO));
    }
  }

  private void changeTheWorkTreeAndIndex() throws IOException {
    try (Repository repository = Repository.open(workTree);
        Index index = repository.index()) {
      Files.writeString(workTree.resolve("staged.txt"), "staged, then\n");
      index.addPath("staged.txt");
      Files.writeString(workTree.resolve("staged.txt"), "staged, then changed again\n");
      Files.writeString(workTree.resolve("added.txt"), "added\n");
      index.addPath("added.txt");
      Files.move(workTree.resolve("moved.txt"), workTree.resolve("renamed.txt"));
      index.removePath("moved.txt");
      index.addPath("renamed.txt");
      index.write();
    }
    Files.writeString(workTree.resolve("modified.txt"), "modified\n");
    Files.delete(workTree.resolve("deleted.txt"));
    Files.createDirectories(workTree.resolve("untracked"));
    Files.writeString(workTree.resolve("untracked").resolve("file.txt"), "untracked\n");
    Files.writeString(workTree.resolve("build.log"), "ignored\n");
  }

  private static StatusEntry entry(String path, Status... status) {
    return new StatusEntry(path, null, Set.of(status));
  }
}
