package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CherryPickResult;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.RemoteResult;
import com.marvinformatics.libgit4j.RevertResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Drives {@link Git}'s remote, cherry-pick, revert, merge, rebase, stash and mv on one clone and the
 * git CLI on a twin clone, comparing what each leaves behind, and lets each finish a sequence the
 * other stopped.
 */
@BothFormats
class GitIntegrationIT {

  private static final String HISTORY = "log --format=%s|%an|%T";

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path work;
  private Path twin;

  @BeforeEach
  void cloneTwoCopiesOfARepositoryWithADivergedTopicBranch() throws IOException {
    Path seed = scratch.resolve("seed");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", seed.toString());
    commit(seed, "a.txt", "base\n", "base");
    git(seed, "checkout", "-q", "-b", "topic");
    commit(seed, "f1.txt", "one\n", "t1");
    commit(seed, "a.txt", "topic\n", "t2");
    commit(seed, "f3.txt", "three\n", "t3");
    git(seed, "checkout", "-q", "main");
    commit(seed, "a.txt", "main\n", "m1");
    work = cloneOf(seed, "work");
    twin = cloneOf(seed, "twin");
  }

  @Test
  void listsAddsRenamesChangesAndRemovesRemotesLikeGitRemote() {
    try (Git git = Git.local().open(work)) {
      assertThat(git.remote().call().output()).isEqualTo(git(work, "remote", "-v"));

      RemoteResult added = git.remote("upstream", "https://user:secret@example.com/repo.git");
      assertThat(added.command()).isEqualTo("git remote add upstream 'https://user:***@example.com/repo.git'");
      assertThat(added.output()).isEmpty();
      assertThat(added.toString()).doesNotContain("secret");
      git.remote().setUrl().push().name("upstream").url("https://example.com/push.git").call();
      git.remote().rename().name("upstream").newName("mirror").call();

      git(twin, "remote", "add", "upstream", "https://user:secret@example.com/repo.git");
      git(twin, "remote", "set-url", "--push", "upstream", "https://example.com/push.git");
      git(twin, "remote", "rename", "upstream", "mirror");
      assertThat(git(work, "config", "--get-regexp", "^remote\\.mirror\\.").lines().sorted())
          .containsExactlyElementsOf(git(twin, "config", "--get-regexp", "^remote\\.mirror\\.").lines().sorted()
              .toList());
      assertThat(git.remote().call().output())
          .isEqualTo(git(work, "remote", "-v").replace("user:secret@", "user:***@"))
          .doesNotContain("secret");

      git.remote().remove().name("mirror").call();
      git(twin, "remote", "remove", "mirror");
      assertThat(git(work, "remote", "-v")).isEqualTo(git(twin, "remote", "-v"));

      assertThatInvalid(() -> git.remote().add().remove().name("x").url("u").call());
      assertThatInvalid(() -> git.remote().add().name("x").call());
      assertThatInvalid(() -> git.remote().remove().name("origin").url("u").call());
      assertThatInvalid(() -> git.remote().setUrl().name("origin").newName("y").url("u").call());
      assertThatInvalid(() -> git.remote().push().name("origin").call());
      assertThatInvalid(() -> git.remote().name("origin").call());
      assertThatThrownBy(() -> git.remote().remove().name("missing").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> git.remote("origin", "https://example.com/other.git"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
    }
  }

  @Test
  void cherryPicksCommitsWithTheirAuthorAndMessageLikeGitCherryPick() {
    try (Git git = Git.local().open(work)) {
      git.cherryPick().noCommit().commits("origin/topic").call();
      git(twin, "cherry-pick", "-n", "origin/topic");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isNotEmpty();
      assertThat(work.resolve(".git/CHERRY_PICK_HEAD")).doesNotExist();
      git(work, "reset", "-q", "--hard");
      git(twin, "reset", "-q", "--hard");

      CherryPickResult picked = git.cherryPick().commits("origin/topic~2", "origin/topic").call();

      git(twin, "cherry-pick", "origin/topic~2", "origin/topic");
      assertThat(picked.outcome()).isEqualTo(CherryPickResult.Outcome.PICKED);
      assertThat(picked.command()).isEqualTo("git cherry-pick 'origin/topic~2' origin/topic");
      assertThat(picked.commits()).hasSize(2);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(git(work, "log", "-1", "--format=%an %ae")).isEqualTo("libgit4j libgit4j@example.invalid");
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(work.resolve(".git/sequencer")).doesNotExist();

      assertThatInvalid(() -> git.cherryPick().call());
      assertThatInvalid(() -> git.cherryPick().commits("HEAD").resume().call());
      assertThatInvalid(() -> git.cherryPick().resume().abort().call());
      assertThatInvalid(() -> git.cherryPick().commits("HEAD").mainline(0).call());
      assertThatThrownBy(() -> git.cherryPick().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void stopsAtAConflictInGitsSequencerFormatSoGitContinuesWhatLibgit4jStarted() throws IOException {
    try (Git git = Git.local().open(work)) {
      CherryPickResult stopped = git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();

      assertThat(stopped.outcome()).isEqualTo(CherryPickResult.Outcome.CONFLICTS);
      assertThat(stopped.conflicts()).containsExactly("a.txt");
      assertThat(stopped.commits()).hasSize(1);
      assertThat(stopped.output()).endsWith("CONFLICT (content): Merge conflict in a.txt");
      assertThat(work.resolve(".git/CHERRY_PICK_HEAD")).exists();
      assertThat(Files.readAllLines(work.resolve(".git/sequencer/todo")))
          .containsExactly(
              "pick " + git(work, "rev-parse", "origin/topic~1") + " t2",
              "pick " + git(work, "rev-parse", "origin/topic") + " t3");
      assertThat(Files.readString(work.resolve(".git/sequencer/head")))
          .isEqualTo(git(work, "rev-parse", "origin/main") + "\n");
      assertThat(Files.readString(work.resolve(".git/sequencer/abort-safety")))
          .isEqualTo(git(work, "rev-parse", "HEAD") + "\n");
      assertThat(work.resolve(".git/sequencer/opts")).doesNotExist();
    }
    resolve(work);
    git(work, "cherry-pick", "--continue");

    assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    resolve(twin);
    git(twin, "cherry-pick", "--continue");
    assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
    assertThat(work.resolve(".git/sequencer")).doesNotExist();
  }

  @Test
  void resumesAndAbortsACherryPickTheGitCliStopped() throws IOException {
    assertThatThrownBy(() -> git(work, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    try (Git git = Git.local().open(work)) {
      assertThatThrownBy(() -> git.cherryPick().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNMERGED));
      resolve(work);
      CherryPickResult resumed = git.cherryPick().resume().call();

      assertThat(resumed.outcome()).isEqualTo(CherryPickResult.Outcome.PICKED);
      assertThat(resumed.command()).isEqualTo("git cherry-pick --continue");
      assertThat(resumed.commits()).hasSize(2);
    }
    assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    resolve(twin);
    git(twin, "cherry-pick", "--continue");
    assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
    assertThat(work.resolve(".git/sequencer")).doesNotExist();
    assertThat(git(work, "status", "--porcelain")).isEmpty();

    String start = git(work, "rev-parse", "HEAD");
    assertThatThrownBy(() -> git(work, "cherry-pick", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    try (Git git = Git.local().open(work)) {
      assertThat(git.cherryPick().abort().call().outcome()).isEqualTo(CherryPickResult.Outcome.ABORTED);
    }
    assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(start);
    assertThat(git(work, "status", "--porcelain")).isEmpty();
    assertThat(work.resolve(".git/sequencer")).doesNotExist();
    assertThat(work.resolve(".git/CHERRY_PICK_HEAD")).doesNotExist();
  }

  @Test
  void abortsACherryPickSequenceBackToWhereItStarted() {
    String start = git(work, "rev-parse", "HEAD");
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      CherryPickResult aborted = git.cherryPick().abort().call();

      assertThat(aborted.command()).isEqualTo("git cherry-pick --abort");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(start);
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(work.resolve(".git/sequencer")).doesNotExist();
    }
  }

  @Test
  void revertsWithGitsMessageAndEachSideContinuesWhatTheOtherStoppedLikeGitRevert() throws IOException {
    for (Path clone : new Path[] {work, twin}) {
      commit(clone, "b.txt", "1\n", "c1");
      commit(clone, "a.txt", "c2\n", "c2");
    }
    String m1 = git(work, "rev-parse", "origin/main");

    try (Git git = Git.local().open(work)) {
      RevertResult stopped = git.revert().commits("HEAD~1", "origin/main").call();

      assertThat(stopped.outcome()).isEqualTo(RevertResult.Outcome.CONFLICTS);
      assertThat(stopped.command()).isEqualTo("git revert --no-edit 'HEAD~1' origin/main");
      assertThat(stopped.conflicts()).containsExactly("a.txt");
      assertThat(work.resolve(".git/REVERT_HEAD")).exists();
      assertThat(Files.readString(work.resolve(".git/sequencer/todo"))).isEqualTo("revert " + m1 + " m1\n");
      assertThat(Files.readString(work.resolve(".git/sequencer/opts"))).isEqualTo("[options]\n\tedit = false\n");
    }
    resolve(work);
    git(work, "revert", "--continue");

    assertThatThrownBy(() -> git(twin, "revert", "--no-edit", "HEAD~1", "origin/main"))
        .isInstanceOf(IllegalStateException.class);
    resolve(twin);
    try (Git git = Git.local().open(twin)) {
      RevertResult resumed = git.revert().resume().call();

      assertThat(resumed.outcome()).isEqualTo(RevertResult.Outcome.REVERTED);
      assertThat(resumed.commits()).hasSize(1);
    }
    assertThat(git(work, "log", "--format=%s|%T")).isEqualTo(git(twin, "log", "--format=%s|%T"));
    assertThat(git(work, "log", "-2", "--format=%B")).isEqualTo(git(twin, "log", "-2", "--format=%B"));
    assertThat(twin.resolve(".git/sequencer")).doesNotExist();

    try (Git git = Git.local().open(work)) {
      RevertResult reverted = git.revert("HEAD");

      git(twin, "revert", "--no-edit", "HEAD");
      assertThat(reverted.command()).isEqualTo("git revert --no-edit HEAD");
      assertThat(git(work, "log", "-1", "--format=%B"))
          .startsWith("Reapply \"m1\"")
          .isEqualTo(git(twin, "log", "-1", "--format=%B").replace(git(twin, "rev-parse", "HEAD~1"),
              git(work, "rev-parse", "HEAD~1")));
      assertThat(git(work, "log", "-1", "--format=%T")).isEqualTo(git(twin, "log", "-1", "--format=%T"));
    }
  }

  private static void resolve(Path repository) throws IOException {
    Files.writeString(repository.resolve("a.txt"), "resolved\n");
    git(repository, "add", "a.txt");
  }

  private Path cloneOf(Path seed, String name) {
    Path clone = scratch.resolve(name);
    git(scratch, "clone", "-q", seed.toString(), clone.toString());
    git(clone, "config", "user.name", "Jane Doe");
    git(clone, "config", "user.email", "jane@example.com");
    return clone;
  }

  private static void assertThatInvalid(ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID));
  }

  private static void commit(Path repository, String file, String content, String message) throws IOException {
    Files.writeString(repository.resolve(file), content);
    git(repository, "add", file);
    git(repository, "commit", "-q", "-m", message);
  }
}
