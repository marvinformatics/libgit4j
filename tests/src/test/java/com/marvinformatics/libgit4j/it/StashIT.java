package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.ErrorClass;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.StashApplyOptions;
import com.marvinformatics.libgit4j.StashApplyProgress;
import com.marvinformatics.libgit4j.StashEntry;
import com.marvinformatics.libgit4j.StashSaveOptions;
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
 * Saves, lists, applies, pops and drops stashes through the public API on SHA-1 and SHA-256
 * repositories, checking each result against {@code git stash}.
 */
@BothFormats
class StashIT {

  private static final Signature STASHER =
      new Signature("stasher", "stasher@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path workTree;

  @Parameter ObjectFormat format;

  @BeforeEach
  void commitTwoFiles() throws IOException {
    Repository.init(workTree, new InitOptions().objectFormat(format).initialBranch("main")).close();
    write(".gitignore", "*.log\n");
    write("a.txt", "a\n");
    write("c.txt", "c\n");
    git(workTree, "add", "-A");
    git(workTree, "commit", "-q", "-m", "base");
  }

  @Test
  void savesLocalChangesAndListsThemLikeGit() throws IOException {
    write("a.txt", "changed\n");
    write("b.txt", "new\n");
    git(workTree, "add", "b.txt");

    try (Repository repository = Repository.open(workTree)) {
      Oid stash = repository.stashSave(STASHER).orElseThrow();

      assertThat(stash).hasToString(git(workTree, "rev-parse", "stash@{0}"));
      assertThat(repository.stashes())
          .containsExactly(new StashEntry(0, git(workTree, "log", "-g", "--format=%gs", "refs/stash"), stash));
    }
    assertThat(git(workTree, "stash", "list")).startsWith("stash@{0}: WIP on main: ");
    assertThat(git(workTree, "log", "-1", "--format=%an %ae", "stash@{0}"))
        .isEqualTo("stasher stasher@example.invalid");
    assertThat(git(workTree, "show", "stash@{0}:a.txt")).isEqualTo("changed");
    assertThat(git(workTree, "show", "stash@{0}^2:b.txt")).isEqualTo("new");
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  @Test
  void savesNothingWhenNothingChanged() {
    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.stashSave(STASHER)).isEmpty();
      assertThat(repository.stashes()).isEmpty();
    }
  }

  @Test
  void refusesToStashBeforeTheFirstCommit(@TempDir Path empty) throws IOException {
    Files.writeString(empty.resolve("a.txt"), "a\n");

    try (Repository repository = Repository.init(empty, new InitOptions().objectFormat(format))) {
      git(empty, "add", "a.txt");
      assertThatThrownBy(() -> repository.stashSave(STASHER))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNBORN_BRANCH));
    }
  }

  @Test
  void savesWithAMessageLikeGitStashPushM() throws IOException {
    write("a.txt", "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().message("halfway"));

      assertThat(repository.stashes().getFirst().message()).isEqualTo("On main: halfway");
    }
    assertThat(git(workTree, "stash", "list")).isEqualTo("stash@{0}: On main: halfway");
  }

  @Test
  void keepsStagedChangesWithKeepIndex() throws IOException {
    write("a.txt", "staged\n");
    git(workTree, "add", "a.txt");
    write("c.txt", "unstaged\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().keepIndex(true));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
    assertThat(git(workTree, "show", "stash@{0}:c.txt")).isEqualTo("unstaged");
  }

  @Test
  void savesUntrackedAndIgnoredFilesOnlyWhenAsked() throws IOException {
    write("new.txt", "untracked\n");
    write("build.log", "ignored\n");

    try (Repository repository = Repository.open(workTree)) {
      assertThat(repository.stashSave(STASHER)).isEmpty();

      repository.stashSave(STASHER, new StashSaveOptions().includeUntracked(true));
      assertThat(workTree.resolve("new.txt")).doesNotExist();
      assertThat(workTree.resolve("build.log")).exists();
      assertThat(git(workTree, "show", "stash@{0}^3:new.txt")).isEqualTo("untracked");

      repository.stashSave(STASHER, new StashSaveOptions().includeIgnored(true));
      assertThat(workTree.resolve("build.log")).doesNotExist();
      assertThat(git(workTree, "show", "stash@{0}^3:build.log")).isEqualTo("ignored");
    }
  }

  @Test
  void savesWithoutTouchingTheWorkTreeWithKeepAll() throws IOException {
    write("a.txt", "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().keepAll(true));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M a.txt");
    assertThat(git(workTree, "show", "stash@{0}:a.txt")).isEqualTo("changed");
  }

  @Test
  void namesTheSavedStashWhenResettingItsPathsFails() throws IOException {
    write("a.txt", "changed\n");
    Files.createFile(workTree.resolve(".git/index.lock"));

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("a.txt"))))
          .isInstanceOfSatisfying(GitException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.LOCKED);
            String stash = git(workTree, "rev-parse", "stash@{0}");
            assertThat(e.getMessage()).startsWith("saved stash " + stash + " but could not reset its paths: ");
          })
          .hasCauseInstanceOf(GitException.class);
    }
    assertThat(git(workTree, "show", "stash@{0}:a.txt")).isEqualTo("changed");
  }

  @Test
  void savesOnlyTheGivenPathsLikeGitStashPushPathspec() throws IOException {
    write("a.txt", "changed\n");
    write("c.txt", "changed too\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("a.txt")));
      assertThat(repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("a.txt")))).isEmpty();
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M c.txt");
    assertThat(git(workTree, "diff", "--name-only", "stash@{0}^1", "stash@{0}")).isEqualTo("a.txt");
  }

  @Test
  void resetsStagedChangesAndNewFilesOfTheGivenPathsLikeGit() throws IOException {
    write("a.txt", "staged\n");
    write("b.txt", "new\n");
    git(workTree, "add", "a.txt", "b.txt");
    write("c.txt", "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("a.txt")));
    }
    assertThat(git(workTree, "status", "--porcelain").lines()).containsExactly("A  b.txt", " M c.txt");
    assertThat(workTree.resolve("a.txt")).hasContent("a");
    assertThat(git(workTree, "show", "stash@{0}:a.txt")).isEqualTo("staged");
    assertThat(git(workTree, "show", "stash@{0}^2:a.txt")).isEqualTo("staged");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("b.txt")));
    }
    assertThat(git(workTree, "status", "--porcelain")).isEqualTo(" M c.txt");
    assertThat(workTree.resolve("b.txt")).doesNotExist();
    assertThat(git(workTree, "show", "stash@{0}:b.txt")).isEqualTo("new");
  }

  @Test
  void keepsTheIndexOfTheGivenPathsWithKeepIndex() throws IOException {
    write("a.txt", "staged\n");
    git(workTree, "add", "a.txt");
    write("a.txt", "staged and more\n");
    write("c.txt", "changed\n");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER, new StashSaveOptions().paths(List.of("a.txt")).keepIndex(true));
    }

    assertThat(workTree.resolve("a.txt")).hasContent("staged");
    assertThat(git(workTree, "status", "--porcelain").lines()).containsExactly("M  a.txt", " M c.txt");
    assertThat(git(workTree, "show", "stash@{0}:a.txt")).isEqualTo("staged and more");
  }

  @Test
  void refusesPathsWithUntrackedOrIgnoredFiles() throws IOException {
    write("new.txt", "untracked\n");

    try (Repository repository = Repository.open(workTree)) {
      for (StashSaveOptions options :
          List.of(
              new StashSaveOptions().paths(List.of("new.txt")).includeUntracked(true),
              new StashSaveOptions().paths(List.of("new.txt")).includeIgnored(true))) {
        assertThatThrownBy(() -> repository.stashSave(STASHER, options))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(
                "libgit2 stashes every untracked or ignored file whatever the paths, so they cannot be combined");
      }
      assertThat(repository.stashes()).isEmpty();
    }
    assertThat(workTree.resolve("new.txt")).hasContent("untracked");
  }

  @Test
  void appliesAStashBackAndKeepsIt() throws IOException {
    write("a.txt", "staged\n");
    write("b.txt", "new\n");
    git(workTree, "add", "a.txt", "b.txt");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER);
      repository.stashApply(0);

      assertThat(repository.stashes()).hasSize(1);
    }
    assertThat(git(workTree, "status", "--porcelain").lines()).containsExactly(" M a.txt", "A  b.txt");
    assertThat(workTree.resolve("a.txt")).hasContent("staged");
  }

  @Test
  void reinstatesTheIndexLikeGitStashApplyIndex() throws IOException {
    write("a.txt", "staged\n");
    git(workTree, "add", "a.txt");

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER);
      repository.stashApply(0, new StashApplyOptions().reinstateIndex(true));
    }

    assertThat(git(workTree, "status", "--porcelain")).isEqualTo("M  a.txt");
  }

  @Test
  void popsAppliesAndDropsTheStash() throws IOException {
    write("a.txt", "first\n");
    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER);
      write("c.txt", "second\n");
      Oid second = repository.stashSave(STASHER).orElseThrow();

      repository.stashPop(1);

      assertThat(repository.stashes()).singleElement().satisfies(entry -> {
        assertThat(entry.index()).isZero();
        assertThat(entry.id()).isEqualTo(second);
      });
    }
    assertThat(workTree.resolve("a.txt")).hasContent("first");
    assertThat(git(workTree, "stash", "list").lines()).hasSize(1);
  }

  @Test
  void dropsAStashAndMovesTheLaterOnesUp() throws IOException {
    try (Repository repository = Repository.open(workTree)) {
      write("a.txt", "first\n");
      Oid first = repository.stashSave(STASHER).orElseThrow();
      write("a.txt", "second\n");
      repository.stashSave(STASHER);

      repository.stashDrop(0);

      assertThat(repository.stashes()).singleElement().extracting(StashEntry::id).isEqualTo(first);
      assertThatThrownBy(() -> repository.stashDrop(1))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> repository.stashApply(1))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> repository.stashDrop(-1))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("A stash index counts from 0, not -1");
      assertThat(git(workTree, "rev-parse", "stash@{0}")).isEqualTo(first.toString());
    }
  }

  @Test
  void refusesToApplyOverChangesAndKeepsTheStashOnAFailedPop() throws IOException {
    write("a.txt", "stashed\n");
    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER);
    }
    write("c.txt", "staged\n");
    git(workTree, "add", "c.txt");

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.stashPop(0))
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNCOMMITTED));
    }
    git(workTree, "reset", "-q", "--hard");
    write("a.txt", "local\n");

    try (Repository repository = Repository.open(workTree)) {
      assertThatThrownBy(() -> repository.stashPop(0))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));

      assertThat(repository.stashes()).hasSize(1);
    }
    assertThat(workTree.resolve("a.txt")).hasContent("local");
  }

  @Test
  void reportsProgressAndStopsWhenTheListenerThrows() throws IOException {
    write("a.txt", "changed\n");
    List<StashApplyProgress> stages = new ArrayList<>();

    try (Repository repository = Repository.open(workTree)) {
      repository.stashSave(STASHER);
      repository.stashApply(0, new StashApplyOptions().progress(stages::add));
      git(workTree, "reset", "-q", "--hard");

      IllegalStateException stop = new IllegalStateException("stop");
      assertThatThrownBy(() -> repository.stashPop(
              0,
              new StashApplyOptions().progress(stage -> {
                throw stop;
              })))
          .isInstanceOfSatisfying(GitException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.USER);
            assertThat(e.errorClass()).isEqualTo(ErrorClass.CALLBACK);
          })
          .hasCause(stop);
      assertThat(repository.stashes()).hasSize(1);
    }
    assertThat(stages)
        .containsExactly(
            StashApplyProgress.LOADING_STASH,
            StashApplyProgress.ANALYZE_INDEX,
            StashApplyProgress.ANALYZE_MODIFIED,
            StashApplyProgress.CHECKOUT_MODIFIED,
            StashApplyProgress.DONE);
    assertThat(git(workTree, "status", "--porcelain")).isEmpty();
  }

  private void write(String path, String content) throws IOException {
    Files.writeString(workTree.resolve(path), content);
  }
}
