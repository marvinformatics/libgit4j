package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.marvinformatics.libgit4j.CherryPickResult;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.MergeResult;
import com.marvinformatics.libgit4j.MvResult;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.RebaseCommand;
import com.marvinformatics.libgit4j.RebaseResult;
import com.marvinformatics.libgit4j.RemoteResult;
import com.marvinformatics.libgit4j.RevertResult;
import com.marvinformatics.libgit4j.StashResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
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
    commit(work, "b.txt", "1\n", "c1");
    commit(work, "a.txt", "c2\n", "c2");
    copyBranchToTwin("main");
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

  @Test
  void fastForwardsMergesSquashesAndStopsLikeGitMerge() throws IOException {
    git(work, "branch", "t1", "origin/topic~2");
    git(work, "checkout", "-q", "-b", "ahead");
    commit(work, "ahead.txt", "ahead\n", "ahead");
    git(work, "checkout", "-q", "main");
    copyBranchToTwin("t1");
    copyBranchToTwin("ahead");

    try (Git git = Git.local().open(work)) {
      MergeResult fastForward = git.merge("ahead");
      git(twin, "merge", "-q", "ahead");

      assertThat(fastForward.outcome()).isEqualTo(MergeResult.Outcome.FAST_FORWARD);
      assertThat(fastForward.output()).isEqualTo("Updating " + abbreviated(fastForward.before().orElseThrow()) + ".."
          + abbreviated(fastForward.head().orElseThrow()) + "\nFast-forward");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD"));
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(git.merge("ahead").outcome()).isEqualTo(MergeResult.Outcome.UP_TO_DATE);

      MergeResult merged = git.merge("t1");
      git(twin, "merge", "-q", "--no-edit", "t1");
      assertThat(merged.outcome()).isEqualTo(MergeResult.Outcome.MERGED);
      assertThat(merged.output()).isEqualTo("Merge made by the 'ort' strategy.");
      assertThat(git(work, "log", "-1", "--format=%B|%T|%P")).isEqualTo(git(twin, "log", "-1", "--format=%B|%T|%P"))
          .startsWith("Merge branch 't1'");

      git(work, "reset", "-q", "--hard", "HEAD~1");
      git(twin, "reset", "-q", "--hard", "HEAD~1");
      MergeResult squashed = git.merge().squash().revision("t1").call();
      git(twin, "merge", "-q", "--squash", "t1");
      assertThat(squashed.outcome()).isEqualTo(MergeResult.Outcome.SQUASHED);
      assertThat(squashed.command()).isEqualTo("git merge --squash t1");
      assertThat(work.resolve(".git/MERGE_HEAD")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isNotEmpty();
      assertThat(work.resolve(".git/SQUASH_MSG")).hasSameTextualContentAs(twin.resolve(".git/SQUASH_MSG"));
      git(work, "commit", "-q", "--no-edit");
      git(twin, "commit", "-q", "--no-edit");
      assertThat(git(work, "log", "-1", "--format=%B")).isEqualTo(git(twin, "log", "-1", "--format=%B"))
          .startsWith("Squashed commit of the following:");

      git(work, "reset", "-q", "--hard", "HEAD~1");
      git(twin, "reset", "-q", "--hard", "HEAD~1");
      MergeResult stopped = git.merge().noCommit().revision("t1").call();
      git(twin, "merge", "-q", "--no-commit", "t1");
      assertThat(stopped.outcome()).isEqualTo(MergeResult.Outcome.STOPPED_BEFORE_COMMIT);
      assertThat(work.resolve(".git/MERGE_HEAD")).exists();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      git.commit(Files.readString(work.resolve(".git/MERGE_MSG")));
      git(twin, "commit", "-q", "--no-edit");
      assertThat(git(work, "log", "-1", "--format=%s|%T|%P")).isEqualTo(git(twin, "log", "-1", "--format=%s|%T|%P"));

      git(work, "reset", "-q", "--hard", "HEAD~1");
      git(twin, "reset", "-q", "--hard", "HEAD~1");
      git.merge().noCommit().message("Bring in t1").revision("t1").call();
      git(twin, "merge", "-q", "--no-commit", "-m", "Bring in t1", "t1");
      assertThat(work.resolve(".git/MERGE_MSG")).hasSameTextualContentAs(twin.resolve(".git/MERGE_MSG"))
          .hasContent("Bring in t1");
      git(work, "commit", "-q", "--no-edit");
      git(twin, "commit", "-q", "--no-edit");
      assertThat(git(work, "log", "-1", "--format=%s|%T|%P")).isEqualTo(git(twin, "log", "-1", "--format=%s|%T|%P"));

      git(work, "checkout", "-q", "-b", "side", "HEAD~1");
      git(twin, "checkout", "-q", "-b", "side", "HEAD~1");
      MergeResult noFastForward = git.merge().noFastForward().revision("main").call();
      git(twin, "merge", "-q", "--no-ff", "--no-edit", "main");
      assertThat(noFastForward.outcome()).isEqualTo(MergeResult.Outcome.MERGED);
      assertThat(git(work, "log", "-1", "--format=%s|%T")).isEqualTo(git(twin, "log", "-1", "--format=%s|%T"))
          .startsWith("Merge branch 'main' into side|");
      assertThat(git(work, "rev-parse", "HEAD^2")).isEqualTo(git(work, "rev-parse", "main"));

      assertThatInvalid(() -> git.merge().call());
      assertThatInvalid(() -> git.merge().squash().noFastForward().revision("t1").call());
      assertThatInvalid(() -> git.merge().fastForwardOnly().squash().revision("t1").call());
      assertThatInvalid(() -> git.merge().abort().revision("t1").call());
      assertThatThrownBy(() -> git.merge().abort().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void stopsOnConflictsAbortsAndRefusesLocalChangesLikeGitMerge() throws IOException {
    try (Git git = Git.local().open(work)) {
      assertThatThrownBy(() -> git.merge().fastForwardOnly().revision("origin/topic").call())
          .isInstanceOfSatisfying(
              GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD));

      Files.writeString(work.resolve("a.txt"), "local\n");
      assertThatThrownBy(() -> git.merge("origin/topic"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(work.resolve("a.txt")).hasContent("local");
      assertThat(work.resolve(".git/MERGE_HEAD")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(" M a.txt");
      git(work, "checkout", "-q", "--", "a.txt");

      MergeResult squashConflict = git.merge().squash().revision("origin/topic").call();
      assertThat(squashConflict.outcome()).isEqualTo(MergeResult.Outcome.CONFLICTS);
      assertThat(squashConflict.output()).isEqualTo("CONFLICT (content): Merge conflict in a.txt\n"
          + "Squash commit -- not updating HEAD\n"
          + "Automatic merge failed; fix conflicts and then commit the result.");
      assertThat(work.resolve(".git/MERGE_HEAD")).doesNotExist();
      git(work, "reset", "-q", "--hard");

      MergeResult conflicted = git.merge("origin/topic");
      assertThatThrownBy(() -> git(twin, "merge", "origin/topic")).isInstanceOf(IllegalStateException.class);

      assertThat(conflicted.outcome()).isEqualTo(MergeResult.Outcome.CONFLICTS);
      assertThat(conflicted.conflicts()).containsExactly("a.txt");
      assertThat(conflicted.output()).isEqualTo("CONFLICT (content): Merge conflict in a.txt\n"
          + "Automatic merge failed; fix conflicts and then commit the result.");
      assertThat(work.resolve(".git/MERGE_HEAD")).hasContent(git(work, "rev-parse", "origin/topic"));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      assertThat(Files.readString(work.resolve("a.txt")))
          .isEqualTo(Files.readString(twin.resolve("a.txt")).replace(">>>>>>> origin/topic", ">>>>>>> topic"));
      assertThat(Files.readAllLines(work.resolve(".git/MERGE_MSG")).getFirst())
          .isEqualTo(Files.readAllLines(twin.resolve(".git/MERGE_MSG")).getFirst())
          .isEqualTo("Merge remote-tracking branch 'origin/topic'");

      assertThatInvalid(() -> git.merge("origin/topic~2"));
      MergeResult aborted = git.merge().abort().call();
      git(twin, "merge", "--abort");
      assertThat(aborted.command()).isEqualTo("git merge --abort");
      assertThat(aborted.outcome()).isEqualTo(MergeResult.Outcome.ABORTED);
      assertThat(work.resolve(".git/MERGE_HEAD")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isEmpty();
    }
  }

  @Test
  void rebasesFastForwardsAndReportsUpToDateLikeGitRebase() {
    for (Path clone : new Path[] {work, twin}) {
      git(clone, "checkout", "-q", "-b", "feature", "origin/topic~2");
      git(clone, "branch", "behind", "origin/main~1");
      git(clone, "branch", "moved", "origin/topic~2");
    }

    try (Git git = Git.local().open(work)) {
      RebaseResult rebased = git.rebase("main");

      assertThat(rebased.outcome()).isEqualTo(RebaseResult.Outcome.REBASED);
      assertThat(rebased.rewrites()).hasSize(1);
      assertThat(rebased.rewrites().getFirst().original()).hasToString(git(work, "rev-parse", "origin/topic~2"));
      assertThat(rebased.rewrites().getFirst().rewritten()).hasToString(git(work, "rev-parse", "HEAD"));
      assertThat(rebased.output()).isEqualTo(lastLine(git(twin, "rebase", "main")));
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(git(work, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/feature");
      assertThat(git(work, "status", "--porcelain")).isEmpty();

      RebaseResult upToDate = git.rebase("main");
      assertThat(upToDate.outcome()).isEqualTo(RebaseResult.Outcome.UP_TO_DATE);
      assertThat(upToDate.output()).isEqualTo(lastLine(git(twin, "rebase", "main")));

      git(work, "checkout", "-q", "behind");
      git(twin, "checkout", "-q", "behind");
      RebaseResult fastForward = git.rebase("main");
      assertThat(fastForward.outcome()).isEqualTo(RebaseResult.Outcome.FAST_FORWARD);
      assertThat(fastForward.output()).isEqualTo(lastLine(git(twin, "rebase", "main")));
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD"));

      git(work, "checkout", "-q", "moved");
      git(twin, "checkout", "-q", "moved");
      RebaseResult onto = git.rebase().onto("main").upstream("origin/main~1").call();
      git(twin, "rebase", "-q", "--onto", "main", "origin/main~1");
      assertThat(onto.command()).isEqualTo("git rebase --onto main 'origin/main~1'");
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));

      assertThatInvalid(() -> git.rebase().call());
      assertThatInvalid(() -> git.rebase().resume().skip().call());
      assertThatInvalid(() -> git.rebase().abort().upstream("main").call());
      assertThatThrownBy(() -> git.rebase().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void stopsOnAConflictThenResumesSkipsAndAbortsLikeGitRebase() throws IOException {
    for (Path clone : new Path[] {work, twin}) {
      for (String branch : new String[] {"resumed", "skipped", "aborted"}) {
        git(clone, "branch", branch, "origin/topic");
      }
    }

    try (Git git = Git.local().open(work)) {
      git(work, "checkout", "-q", "resumed");
      git(twin, "checkout", "-q", "resumed");
      RebaseResult stopped = git.rebase("main");
      assertThatThrownBy(() -> git(twin, "rebase", "main")).isInstanceOf(IllegalStateException.class);

      assertThat(stopped.outcome()).isEqualTo(RebaseResult.Outcome.CONFLICTS);
      assertThat(stopped.conflicts()).containsExactly("a.txt");
      assertThat(stopped.branch()).isEqualTo("refs/heads/resumed");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      assertThatThrownBy(() -> git.rebase().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNMERGED));
      resolve(work);
      resolve(twin);
      RebaseResult resumed = git.rebase().resume().call();
      git(twin, "rebase", "--continue");
      assertThat(resumed.outcome()).isEqualTo(RebaseResult.Outcome.REBASED);
      assertThat(resumed.command()).isEqualTo("git rebase --continue");
      assertThat(resumed.rewrites()).hasSize(2);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(git(work, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/resumed");

      git(work, "checkout", "-q", "skipped");
      git(twin, "checkout", "-q", "skipped");
      git.rebase("main");
      assertThatThrownBy(() -> git(twin, "rebase", "main")).isInstanceOf(IllegalStateException.class);
      RebaseResult skipped = git.rebase().skip().call();
      git(twin, "rebase", "--skip");
      assertThat(skipped.outcome()).isEqualTo(RebaseResult.Outcome.REBASED);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" "))).doesNotContain("t2|");

      git(work, "checkout", "-q", "aborted");
      git(twin, "checkout", "-q", "aborted");
      git.rebase("main");
      assertThatThrownBy(() -> git(twin, "rebase", "main")).isInstanceOf(IllegalStateException.class);
      assertThatInvalid(() -> git.rebase("main"));
      RebaseResult aborted = git.rebase().abort().call();
      assertThat(aborted.outcome()).isEqualTo(RebaseResult.Outcome.ABORTED);
      assertThat(aborted.branch()).isEqualTo("refs/heads/aborted");
      git(twin, "rebase", "--abort");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD"));
      assertThat(git(work, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/aborted");
      assertThat(git(work, "status", "--porcelain")).isEmpty();
    }
  }

  @Test
  void appliesSeveralCommitsWithoutCommittingOntoTheIndexLikeGitCherryPickAndRevertNoCommit() throws IOException {
    commit(work, "b.txt", "1\n", "c1");
    commit(work, "c.txt", "2\n", "c2");
    copyBranchToTwin("main");

    String reflog = git(work, "reflog", "--format=%H %gs");
    String twinReflog = git(twin, "reflog", "--format=%H %gs");
    String branchReflog = git(work, "reflog", "--format=%H %gs", "main");
    try (Git git = Git.local().open(work)) {
      CherryPickResult picked = git.cherryPick().noCommit().commits("origin/topic~2", "origin/topic").call();
      git(twin, "cherry-pick", "-n", "origin/topic~2", "origin/topic");
      assertThat(git(work, "reflog", "--format=%H %gs")).isEqualTo(reflog);
      assertThat(git(twin, "reflog", "--format=%H %gs")).isEqualTo(twinReflog);
      assertThat(git(work, "reflog", "--format=%H %gs", "main")).isEqualTo(branchReflog);

      assertThat(picked.outcome()).isEqualTo(CherryPickResult.Outcome.PICKED);
      assertThat(picked.commits()).isEmpty();
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("A  f1.txt\nA  f3.txt");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD"));
      assertThat(git(work, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/main");
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).containsExactly("MERGE_MSG");

      git(work, "reset", "-q", "--hard");
      git(twin, "reset", "-q", "--hard");
      RevertResult reverted = git.revert().noCommit().commits("HEAD", "HEAD~1").call();
      git(twin, "revert", "-n", "HEAD", "HEAD~1");

      assertThat(reverted.outcome()).isEqualTo(RevertResult.Outcome.REVERTED);
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("D  b.txt\nD  c.txt");
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).containsExactly("REVERT_HEAD", "MERGE_MSG");

      git(work, "reset", "-q", "--hard");
      git(twin, "reset", "-q", "--hard");
      CherryPickResult conflicted = git.cherryPick().noCommit().commits("origin/topic~1").call();
      assertThatThrownBy(() -> git(twin, "cherry-pick", "-n", "origin/topic~1"))
          .isInstanceOf(IllegalStateException.class);

      assertThat(conflicted.outcome()).isEqualTo(CherryPickResult.Outcome.CONFLICTS);
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).doesNotContain("CHERRY_PICK_HEAD");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
    }
  }

  @Test
  void refusesToContinueTheOtherActionsSequenceLikeGit() throws IOException {
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
          .isInstanceOf(IllegalStateException.class);
      String state = sequenceState(work);

      assertThatThrownBy(() -> git.revert().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageContaining("cannot revert during a cherry-pick.");
      assertThatThrownBy(() -> git.revert().skip().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> git(twin, "revert", "--continue")).isInstanceOf(IllegalStateException.class);
      assertThatThrownBy(() -> git(twin, "revert", "--skip")).isInstanceOf(IllegalStateException.class);
      assertThat(sequenceState(work)).isEqualTo(state);
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin));

      assertThat(git.revert().abort().call().outcome()).isEqualTo(RevertResult.Outcome.ABORTED);
      git(twin, "revert", "--abort");
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).isEmpty();
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD"));
    }

    commit(work, "b.txt", "1\n", "c1");
    commit(work, "b.txt", "2\n", "c2");
    copyBranchToTwin("main");
    try (Git git = Git.local().open(work)) {
      assertThat(git.revert().commits("HEAD~1", "HEAD").call().outcome()).isEqualTo(RevertResult.Outcome.CONFLICTS);
      assertThatThrownBy(() -> git(twin, "revert", "--no-edit", "HEAD~1", "HEAD"))
          .isInstanceOf(IllegalStateException.class);
      String state = sequenceState(work);

      assertThatThrownBy(() -> git.cherryPick().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageContaining("cannot cherry-pick during a revert.");
      assertThatThrownBy(() -> git(twin, "cherry-pick", "--continue")).isInstanceOf(IllegalStateException.class);
      assertThat(sequenceState(work)).isEqualTo(state);
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).contains("REVERT_HEAD", "sequencer");
    }
  }

  @Test
  void refusesToContinueOverStagedChangesOrMissingStateFilesLikeGit() throws IOException {
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
          .isInstanceOf(IllegalStateException.class);
      for (Path clone : new Path[] {work, twin}) {
        resolve(clone);
        git(clone, "commit", "-q", "--no-edit");
        Files.writeString(clone.resolve("staged.txt"), "staged\n");
        git(clone, "add", "staged.txt");
      }
      String state = sequenceState(work);

      assertThatThrownBy(() -> git.cherryPick().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT))
          .hasMessageContaining("your local changes would be overwritten by cherry-pick.");
      assertThatThrownBy(() -> git(twin, "cherry-pick", "--continue")).isInstanceOf(IllegalStateException.class);
      assertThat(sequenceState(work)).isEqualTo(state);
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      git.cherryPick().abort().call();
      git(work, "reset", "-q", "--hard", "origin/main");

      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      resolve(work);
      Files.delete(work.resolve(".git/MERGE_MSG"));
      assertThatInvalid(() -> git.cherryPick().resume().call());
      Files.delete(work.resolve(".git/sequencer/head"));
      assertThatThrownBy(() -> git.cherryPick().resume().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND))
          .hasMessageContaining("could not read '.git/sequencer/head'");
      assertThatThrownBy(() -> git.cherryPick().skip().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void refusesAMainlineParentTheCommitDoesNotHaveLikeGit() throws IOException {
    try (Git git = Git.local().open(work)) {
      String state = sequenceState(work);
      for (ThrowingCallable call : List.<ThrowingCallable>of(
          () -> git.cherryPick().commits("origin/topic").mainline(2).noCommit().call(),
          () -> git.cherryPick().commits("origin/topic").mainline(2).call(),
          () -> git.revert().commits("HEAD").mainline(2).noCommit().call(),
          () -> git.revert().commits("HEAD").mainline(2).call())) {
        assertThatThrownBy(call)
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
            .hasMessageContaining("does not have parent 2");
        assertThat(sequenceState(work)).isEqualTo(state);
      }
      assertThatThrownBy(() -> git(twin, "cherry-pick", "-n", "-m", "2", "origin/topic"))
          .isInstanceOf(IllegalStateException.class);
      assertThatThrownBy(() -> git(twin, "revert", "-n", "-m", "2", "HEAD")).isInstanceOf(IllegalStateException.class);
      assertThat(sequenceState(twin)).isEqualTo(state);
    }
  }

  @Test
  void refusesToContinueFromADamagedOptionsFileLikeGit() throws IOException {
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      resolve(work);
      for (String damaged : List.of("mainline = abc", "no-commit = maybe", "mainline = -1")) {
        Files.writeString(work.resolve(".git/sequencer/opts"), "[options]\n\t" + damaged + "\n");
        String state = sequenceState(work);
        assertThatThrownBy(() -> git.cherryPick().resume().call())
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
            .hasMessageContaining("bad ")
            .hasMessageContaining("in file .git/sequencer/opts");
        if (!damaged.endsWith("-1")) {
          assertThatThrownBy(() -> git(work, "cherry-pick", "--continue")).isInstanceOf(IllegalStateException.class);
        }
        assertThat(sequenceState(work)).isEqualTo(state);
      }
    }
  }

  private static String sequenceState(Path clone) throws IOException {
    StringBuilder state = new StringBuilder(git(clone, "rev-parse", "HEAD")).append('\n')
        .append(git(clone, "status", "--porcelain")).append('\n')
        .append(String.join(",", stateFiles(clone))).append('\n');
    Path todo = clone.resolve(".git/sequencer/todo");
    if (Files.exists(todo)) {
      state.append(Files.readString(todo));
    }
    return state.toString();
  }

  @Test
  void chainsRevertsAndPicksWithoutCommittingLikeGit() throws IOException {
    commit(work, "b.txt", "1\n", "c1");
    commit(work, "c.txt", "2\n", "c2");
    copyBranchToTwin("main");

    try (Git git = Git.local().open(work)) {
      git.revert().noCommit().commits("HEAD").call();
      RevertResult chained = git.revert().noCommit().commits("HEAD~1").call();
      git(twin, "revert", "-n", "HEAD");
      git(twin, "revert", "-n", "HEAD~1");

      assertThat(chained.outcome()).isEqualTo(RevertResult.Outcome.REVERTED);
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).containsExactly("REVERT_HEAD", "MERGE_MSG");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("D  b.txt\nD  c.txt");

      git(work, "reset", "-q", "--hard");
      git(twin, "reset", "-q", "--hard");
      git.cherryPick().noCommit().commits("origin/topic~2").call();
      CherryPickResult picked = git.cherryPick().noCommit().commits("origin/topic").call();
      git(twin, "cherry-pick", "-n", "origin/topic~2");
      git(twin, "cherry-pick", "-n", "origin/topic");

      assertThat(picked.outcome()).isEqualTo(CherryPickResult.Outcome.PICKED);
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).containsExactly("MERGE_MSG");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("A  f1.txt\nA  f3.txt");
    }
  }

  private static List<String> stateFiles(Path clone) {
    return Stream.of("CHERRY_PICK_HEAD", "REVERT_HEAD", "MERGE_HEAD", "MERGE_MSG", "sequencer")
        .filter(name -> Files.exists(clone.resolve(".git").resolve(name)))
        .toList();
  }

  @Test
  void abortsWithoutRewindingWhenHeadMovedSinceTheStopAndRefusesAnEmptyTodoLikeGitSequencer() throws IOException {
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      resolve(work);
      git(work, "commit", "-q", "--no-edit");
      String moved = git(work, "rev-parse", "HEAD");

      assertThat(git.cherryPick().abort().call().outcome())
          .isEqualTo(CherryPickResult.Outcome.ABORTED_WITHOUT_REWINDING);
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(moved);
      assertThat(work.resolve(".git/sequencer")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEmpty();
    }
    assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    resolve(twin);
    git(twin, "commit", "-q", "--no-edit");
    String twinMoved = git(twin, "rev-parse", "HEAD");
    git(twin, "cherry-pick", "--abort");
    assertThat(git(twin, "rev-parse", "HEAD")).isEqualTo(twinMoved);

    git(work, "reset", "-q", "--hard", "origin/main");
    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      String stoppedAt = git(work, "rev-parse", "HEAD");
      Files.delete(work.resolve(".git/sequencer/abort-safety"));
      assertThat(git.revert().abort().call().outcome()).isEqualTo(RevertResult.Outcome.ABORTED_WITHOUT_REWINDING);
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(stoppedAt);
      assertThat(work.resolve(".git/sequencer")).doesNotExist();

      git(work, "reset", "-q", "--hard");
      git.cherryPick().commits("origin/topic~1", "origin/topic").call();
      Files.writeString(work.resolve(".git/sequencer/todo"), "# nothing left\n");
      resolve(work);
      assertThatInvalid(() -> git.cherryPick().resume().call());
    }
  }

  @Test
  void stopsOnACommitThatComesOutEmptyThenAbortsOrSkipsLikeGitCherryPick() throws IOException {
    commit(work, "f1.txt", "one\n", "t1 already applied");
    copyBranchToTwin("main");
    String start = git(work, "rev-parse", "HEAD");
    try (Git git = Git.local().open(work)) {
      CherryPickResult empty = git.cherryPick().commits("origin/topic~2", "origin/topic").call();
      assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic"))
          .isInstanceOf(IllegalStateException.class);

      assertThat(empty.outcome()).isEqualTo(CherryPickResult.Outcome.EMPTY);
      assertThat(empty.commits()).isEmpty();
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin))
          .containsExactly("CHERRY_PICK_HEAD", "MERGE_MSG", "sequencer");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isEmpty();

      assertThat(git.cherryPick().resume().call().outcome()).isEqualTo(CherryPickResult.Outcome.EMPTY);
      assertThatThrownBy(() -> git(twin, "cherry-pick", "--continue")).isInstanceOf(IllegalStateException.class);
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin));

      assertThat(git.cherryPick().abort().call().outcome()).isEqualTo(CherryPickResult.Outcome.ABORTED);
      git(twin, "cherry-pick", "--abort");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD")).isEqualTo(start);
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).isEmpty();

      git.cherryPick().commits("origin/topic~2", "origin/topic").call();
      assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic"))
          .isInstanceOf(IllegalStateException.class);
      CherryPickResult skipped = git.cherryPick().skip().call();
      git(twin, "cherry-pick", "--skip");

      assertThat(skipped.outcome()).isEqualTo(CherryPickResult.Outcome.PICKED);
      assertThat(skipped.command()).isEqualTo("git cherry-pick --skip");
      assertThat(skipped.commits()).hasSize(1);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(stateFiles(work)).isEqualTo(stateFiles(twin)).isEmpty();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isEmpty();
      assertThatThrownBy(() -> git.cherryPick().skip().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void dropsACommitTheUpstreamAlreadyHasEvenWhenLaterEditedLikeGitRebase() throws IOException {
    git(work, "checkout", "-q", "-b", "feature", "origin/main~1");
    commit(work, "shared.txt", "v1\n", "shared change");
    commit(work, "own.txt", "own\n", "own change");
    git(work, "checkout", "-q", "main");
    git(work, "cherry-pick", "feature~1");
    commit(work, "shared.txt", "v2\n", "edits the shared line");
    copyBranchToTwin("main");
    git(twin, "fetch", "-q", work.toString(), "+refs/heads/feature:refs/heads/feature");
    git(work, "checkout", "-q", "feature");
    git(twin, "checkout", "-q", "feature");

    try (Git git = Git.local().open(work)) {
      RebaseResult rebased = git.rebase("main");
      git(twin, "rebase", "main");

      assertThat(rebased.outcome()).isEqualTo(RebaseResult.Outcome.REBASED);
      assertThat(rebased.rewrites()).hasSize(1);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(git(work, "log", "-3", "--format=%s")).isEqualTo("own change\nedits the shared line\nshared change");
      assertThat(work.resolve("shared.txt")).hasContent("v2");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isEmpty();
    }
  }

  @Test
  void keepsDroppingWhatTheUpstreamHasAfterAStopInAnOntoRebaseLikeGitRebase() throws IOException {
    git(work, "checkout", "-q", "-b", "upstream", "origin/main~1");
    commit(work, "c.txt", "c\n", "upstream copy of c");
    git(work, "checkout", "-q", "-b", "target", "origin/main~1");
    commit(work, "conflict.txt", "target\n", "target change");
    git(work, "checkout", "-q", "-b", "feature", "origin/main~1");
    commit(work, "conflict.txt", "feature\n", "feature change");
    commit(work, "c.txt", "c\n", "c");
    for (String branch : new String[] {"upstream", "target", "feature"}) {
      git(twin, "fetch", "-q", work.toString(), "+refs/heads/" + branch + ":refs/heads/" + branch);
    }
    git(twin, "checkout", "-q", "feature");

    try (Git git = Git.local().open(work)) {
      RebaseResult stopped = git.rebase().onto("target").upstream("upstream").call();
      assertThatThrownBy(() -> git(twin, "rebase", "--onto", "target", "upstream"))
          .isInstanceOf(IllegalStateException.class);
      assertThat(stopped.outcome()).isEqualTo(RebaseResult.Outcome.CONFLICTS);

      for (Path clone : new Path[] {work, twin}) {
        Files.writeString(clone.resolve("conflict.txt"), "resolved\n");
        git(clone, "add", "conflict.txt");
      }
      RebaseResult resumed = git.rebase().resume().call();
      git(twin, "-c", "core.editor=true", "rebase", "--continue");

      assertThat(resumed.outcome()).isEqualTo(RebaseResult.Outcome.REBASED);
      assertThat(git(work, HISTORY.split(" "))).isEqualTo(git(twin, HISTORY.split(" ")));
      assertThat(git(work, "log", "-2", "--format=%s")).isEqualTo("feature change\ntarget change");
      assertThat(work.resolve("c.txt")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain")).isEmpty();
    }
  }

  @Test
  void refusesToTakeOverARebaseTheCliStarted() {
    assertThatThrownBy(() -> git(twin, "rebase", "origin/topic")).isInstanceOf(IllegalStateException.class);
    try (Git git = Git.local().open(twin)) {
      String head = git(twin, "rev-parse", "HEAD");
      String status = git(twin, "status", "--porcelain");
      for (RebaseCommand control : List.of(git.rebase().resume(), git.rebase().skip(), git.rebase().abort())) {
        assertThatInvalid(control::call);
      }
      assertThat(git(twin, "rev-parse", "HEAD")).isEqualTo(head);
      assertThat(git(twin, "status", "--porcelain")).isEqualTo(status);
      assertThat(twin.resolve(".git/rebase-merge/git-rebase-todo")).exists();
    }
    git(twin, "rebase", "--abort");
  }

  @Test
  void refusesToRebaseOverAnyLocalChangeLikeGitRebase() throws IOException {
    for (Path clone : new Path[] {work, twin}) {
      git(clone, "checkout", "-q", "-b", "feature", "origin/topic~2");
      Files.writeString(clone.resolve("f1.txt"), "edited, not touched by the rebase\n");
    }
    String head = git(work, "rev-parse", "HEAD");
    try (Git git = Git.local().open(work)) {
      assertThatThrownBy(() -> git.rebase("origin/main"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT))
          .hasMessageContaining("cannot rebase: You have unstaged changes.");
      assertThatThrownBy(() -> git(twin, "rebase", "origin/main")).isInstanceOf(IllegalStateException.class);
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD")).isEqualTo(head);
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo(" M f1.txt");

      git(work, "add", "f1.txt");
      git(twin, "add", "f1.txt");
      assertThatThrownBy(() -> git.rebase("origin/main"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT))
          .hasMessageContaining("cannot rebase: Your index contains uncommitted changes.");
      assertThatThrownBy(() -> git(twin, "rebase", "origin/main")).isInstanceOf(IllegalStateException.class);
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(twin, "rev-parse", "HEAD")).isEqualTo(head);
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("M  f1.txt");
      assertThat(work.resolve(".git/rebase-merge")).doesNotExist();
    }
  }

  @Test
  void abortsKeepALocalChangeToAFileTheOperationNeverTouchedLikeGitResetMerge() throws IOException {
    commit(work, "unrelated.txt", "committed\n", "unrelated");
    copyBranchToTwin("main");
    for (Path clone : new Path[] {work, twin}) {
      Files.writeString(clone.resolve("unrelated.txt"), "local change\n");
    }
    String start = git(work, "rev-parse", "HEAD");

    try (Git git = Git.local().open(work)) {
      assertThat(git.merge("origin/topic").outcome()).isEqualTo(MergeResult.Outcome.CONFLICTS);
      git.merge().abort().call();
    }
    assertThatThrownBy(() -> git(twin, "merge", "origin/topic")).isInstanceOf(IllegalStateException.class);
    git(twin, "merge", "--abort");

    assertThat(work.resolve("unrelated.txt")).hasContent("local change");
    assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
        .isEqualTo(" M unrelated.txt");
    assertThat(work.resolve(".git/MERGE_HEAD")).doesNotExist();

    try (Git git = Git.local().open(work)) {
      CherryPickResult stopped = git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      assertThat(stopped.outcome()).isEqualTo(CherryPickResult.Outcome.CONFLICTS);
      git.cherryPick().abort().call();
    }
    assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    git(twin, "cherry-pick", "--abort");

    assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(start);
    assertThat(work.resolve("unrelated.txt")).hasContent("local change");
    assertThat(work.resolve("f1.txt")).doesNotExist();
    assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
        .isEqualTo(" M unrelated.txt");
    assertThat(work.resolve(".git/sequencer")).doesNotExist();
  }

  @Test
  void refusesToAbortOverAnUnstagedChangeToATouchedPathLikeGitResetMerge() throws IOException {
    try (Git git = Git.local().open(work)) {
      assertThat(git.merge("origin/topic").outcome()).isEqualTo(MergeResult.Outcome.CONFLICTS);
      Files.writeString(work.resolve("f1.txt"), "edited after the merge stopped\n");
      String status = git(work, "status", "--porcelain");

      assertThatThrownBy(() -> git.merge().abort().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(status);
      assertThat(work.resolve("f1.txt")).hasContent("edited after the merge stopped");
      assertThat(work.resolve(".git/MERGE_HEAD")).exists();
    }
    assertThatThrownBy(() -> git(twin, "merge", "origin/topic")).isInstanceOf(IllegalStateException.class);
    Files.writeString(twin.resolve("f1.txt"), "edited after the merge stopped\n");
    assertThatThrownBy(() -> git(twin, "merge", "--abort")).isInstanceOf(IllegalStateException.class);
    assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
    git(work, "reset", "-q", "--hard");
    git(twin, "reset", "-q", "--hard");

    try (Git git = Git.local().open(work)) {
      git.cherryPick().commits("origin/topic~2", "origin/topic~1", "origin/topic").call();
      Files.writeString(work.resolve("f1.txt"), "edited after the pick stopped\n");
      String head = git(work, "rev-parse", "HEAD");

      assertThatThrownBy(() -> git.cherryPick().abort().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(head);
      assertThat(work.resolve("f1.txt")).hasContent("edited after the pick stopped");
      assertThat(work.resolve(".git/sequencer/todo")).exists();
    }
    assertThatThrownBy(() -> git(twin, "cherry-pick", "origin/topic~2", "origin/topic~1", "origin/topic"))
        .isInstanceOf(IllegalStateException.class);
    Files.writeString(twin.resolve("f1.txt"), "edited after the pick stopped\n");
    assertThatThrownBy(() -> git(twin, "cherry-pick", "--abort")).isInstanceOf(IllegalStateException.class);
    assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
    assertThat(twin.resolve(".git/sequencer/todo")).exists();
  }

  @Test
  void movesFilesAndDirectoriesAndRefusesWhatGitMvRefuses() throws IOException {
    Files.createDirectories(work.resolve("dir"));
    Files.createDirectories(work.resolve("sub"));
    Files.writeString(work.resolve("dir/x.txt"), "x\n");
    Files.writeString(work.resolve("sub/keep.txt"), "keep\n");
    Files.writeString(work.resolve("x.txt"), "root x\n");
    commit(work, "c.txt", "c\n", "more files");
    commit(work, "d.txt", "d\n", "and more");
    git(work, "add", "-A");
    git(work, "commit", "-q", "-m", "directories");
    copyBranchToTwin("main");

    try (Git git = Git.local().open(work)) {
      MvResult renamed = git.mv("a.txt", "renamed.txt");
      git.mv("dir", "moved");
      MvResult into = git.mv().paths("c.txt", "d.txt").to("sub").call();

      git(twin, "mv", "a.txt", "renamed.txt");
      git(twin, "mv", "dir", "moved");
      git(twin, "mv", "c.txt", "d.txt", "sub");
      assertThat(renamed.command()).isEqualTo("git mv a.txt renamed.txt");
      assertThat(renamed.output()).isEmpty();
      assertThat(into.moves()).containsExactly(
          new MvResult.Move("c.txt", "sub/c.txt"), new MvResult.Move("d.txt", "sub/d.txt"));
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      assertThat(work.resolve("moved/x.txt")).hasContent("x");
      assertThat(work.resolve("dir")).doesNotExist();

      Files.writeString(work.resolve("untracked.txt"), "u\n");
      String before = git(work, "status", "--porcelain");
      assertThatThrownBy(() -> git.mv("untracked.txt", "elsewhere.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatThrownBy(() -> git.mv("renamed.txt", "sub/keep.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      assertThatThrownBy(() -> git.mv("renamed.txt", "missing/renamed.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThatInvalid(() -> git.mv().paths("renamed.txt", "sub/c.txt").to("renamed2.txt").call());
      assertThatInvalid(() -> git.mv().paths("renamed.txt").call());
      assertThatInvalid(() -> git.mv("renamed.txt", "../escaped.txt"));
      assertThatInvalid(() -> git.mv("renamed.txt", scratch.resolve("absolute.txt").toString()));
      assertThatInvalid(() -> git.mv("renamed.txt", "sub/../../escaped.txt"));
      assertThatInvalid(() -> git.mv("renamed.txt", ".git/hooks/escaped.txt"));
      assertThatInvalid(() -> git.mv("sub", "sub/inner"));
      assertThatInvalid(() -> git.mv().paths("x.txt", "moved/x.txt").to("sub").call());
      assertThatInvalid(() -> git.mv().paths("moved", "moved/x.txt").to("sub").call());
      assertThatInvalid(() -> git.mv().paths("x.txt", "./x.txt").to("sub").call());
      assertThat(work.resolve("moved/x.txt")).exists();
      assertThat(work.resolve("sub/moved")).doesNotExist();
      assertThatThrownBy(() -> git(twin, "mv", "x.txt", "moved/x.txt", "sub"))
          .isInstanceOf(IllegalStateException.class);
      assertThat(work.resolve("x.txt")).hasContent("root x");
      assertThat(work.resolve("moved/x.txt")).hasContent("x");
      assertThat(work.resolve("sub/x.txt")).doesNotExist();
      assertThat(scratch.resolve("escaped.txt")).doesNotExist();
      assertThat(scratch.resolve("absolute.txt")).doesNotExist();
      assertThat(work.resolve("renamed.txt")).exists();

      Files.delete(work.resolve("sub/d.txt"));
      Files.delete(twin.resolve("sub/d.txt"));
      String indexBefore = git(work, "ls-files", "-s");
      assertThatThrownBy(() -> git.mv().paths("sub/c.txt", "sub/d.txt").to("moved").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND))
          .hasMessageContaining("bad source");
      assertThatThrownBy(() -> git(twin, "mv", "sub/c.txt", "sub/d.txt", "moved"))
          .isInstanceOf(IllegalStateException.class);
      assertThat(work.resolve("sub/c.txt")).exists();
      assertThat(work.resolve("moved/c.txt")).doesNotExist();
      assertThat(git(work, "ls-files", "-s")).isEqualTo(indexBefore).isEqualTo(git(twin, "ls-files", "-s"));
      git(work, "checkout", "--", "sub/d.txt");
      git(twin, "checkout", "--", "sub/d.txt");
      assertThatThrownBy(() -> git(twin, "mv", "renamed.txt", "sub/keep.txt"))
          .isInstanceOf(IllegalStateException.class);
      assertThat(git(work, "status", "--porcelain")).isEqualTo(before);

      git.mv().paths("renamed.txt").to("sub/keep.txt").force().call();
      git(twin, "mv", "-f", "renamed.txt", "sub/keep.txt");
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(work.resolve("sub/keep.txt")).hasContent("main");
    }
  }

  @Test
  void treatsASymbolicLinkAsAFileAndRefusesToMoveBeyondOne() throws IOException {
    Path outside = Files.createDirectories(scratch.resolve("outside"));
    try {
      Files.createSymbolicLink(work.resolve("link"), Path.of("../outside"));
    } catch (UnsupportedOperationException | IOException unavailable) {
      assumeTrue(false, "symbolic links are not available: " + unavailable);
    }
    git(work, "add", "link");
    git(work, "commit", "-q", "-m", "link");
    copyBranchToTwin("main");

    try (Git git = Git.local().open(work)) {
      assertThatThrownBy(() -> git.mv("a.txt", "link"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      assertThatThrownBy(() -> git(twin, "mv", "a.txt", "link")).isInstanceOf(IllegalStateException.class);
      assertThatInvalid(() -> git.mv("a.txt", "link/escaped.txt"));
      assertThat(outside).isEmptyDirectory();
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));

      git.mv().paths("a.txt").to("link").force().call();
      git(twin, "mv", "-f", "a.txt", "link");
      assertThat(Files.isSymbolicLink(work.resolve("link"))).isFalse();
      assertThat(work.resolve("link")).hasContent("main");
      assertThat(outside).isEmptyDirectory();
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
    }
  }

  @Test
  void putsBackTheFilesAlreadyMovedWhenAMoveFailsPartWay() throws IOException {
    assumeTrue(Files.getFileStore(work).supportsFileAttributeView(PosixFileAttributeView.class),
        "the file system has no POSIX permissions");
    Path sub = Files.createDirectories(work.resolve("sub"));
    Files.createDirectories(work.resolve("target"));
    commit(work, "sub/c.txt", "c\n", "c");
    Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(sub);
    Files.setPosixFilePermissions(sub, PosixFilePermissions.fromString("r-xr-xr-x"));
    try (Git git = Git.local().open(work)) {
      String indexBefore = git(work, "ls-files", "-s");
      assertThatThrownBy(() -> git.mv().paths("a.txt", "sub/c.txt").to("target").call())
          .isInstanceOf(UncheckedIOException.class);
      assertThat(work.resolve("a.txt")).hasContent("main");
      assertThat(work.resolve("target/a.txt")).doesNotExist();
      assertThat(git(work, "ls-files", "-s")).isEqualTo(indexBefore);
    } finally {
      Files.setPosixFilePermissions(sub, permissions);
    }
  }

  @Test
  void refusesToMoveOntoAHardLinkOfTheSourceAndRemovesTheSourceWhenForced() throws IOException {
    commit(work, "linked.txt", Files.readString(work.resolve("a.txt")), "linked");
    copyBranchToTwin("main");
    for (Path clone : new Path[] {work, twin}) {
      Files.delete(clone.resolve("linked.txt"));
      try {
        Files.createLink(clone.resolve("linked.txt"), clone.resolve("a.txt"));
      } catch (UnsupportedOperationException | IOException unavailable) {
        assumeTrue(false, "hard links are not available: " + unavailable);
      }
    }

    try (Git git = Git.local().open(work)) {
      String indexBefore = git(work, "ls-files", "-s");
      assertThatThrownBy(() -> git.mv("a.txt", "linked.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      assertThatThrownBy(() -> git(twin, "mv", "a.txt", "linked.txt")).isInstanceOf(IllegalStateException.class);
      assertThat(git(work, "ls-files", "-s")).isEqualTo(indexBefore).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(work.resolve("a.txt")).hasContent("main");
      assertThat(work.resolve("linked.txt")).hasContent("main");
      assertThat(git(work, "status", "--porcelain")).isEmpty();

      git.mv().paths("a.txt").to("linked.txt").force().call();
      git(twin, "mv", "-f", "a.txt", "linked.txt");
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
      assertThat(work.resolve("a.txt")).doesNotExist();
      assertThat(work.resolve("linked.txt")).hasContent("main");
      assertThat(git(work, "status", "--porcelain")).isEqualTo("D  a.txt");
    }
  }

  @Test
  void putsBackTheDestinationAForcedMoveReplacedWhenALaterMoveFails() throws IOException {
    assumeTrue(Files.getFileStore(work).supportsFileAttributeView(PosixFileAttributeView.class),
        "the file system has no POSIX permissions");
    Path sub = Files.createDirectories(work.resolve("sub"));
    Path target = Files.createDirectories(work.resolve("target"));
    commit(work, "sub/c.txt", "c\n", "c");
    Files.writeString(target.resolve("a.txt"), "replaced\n");
    Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(sub);
    Files.setPosixFilePermissions(sub, PosixFilePermissions.fromString("r-xr-xr-x"));
    try (Git git = Git.local().open(work)) {
      String indexBefore = git(work, "ls-files", "-s");
      assertThatThrownBy(() -> git.mv().paths("a.txt", "sub/c.txt").to("target").force().call())
          .isInstanceOf(UncheckedIOException.class);
      assertThat(work.resolve("a.txt")).hasContent("main");
      assertThat(target.resolve("a.txt")).hasContent("replaced");
      assertThat(git(work, "ls-files", "-s")).isEqualTo(indexBefore);
      Files.setPosixFilePermissions(sub, permissions);

      git.mv().paths("a.txt", "sub/c.txt").to("target").force().call();
      assertThat(target.resolve("a.txt")).hasContent("main");
      try (Stream<Path> files = Files.list(target)) {
        assertThat(files.map(file -> file.getFileName().toString())).containsExactlyInAnyOrder("a.txt", "c.txt");
      }
    } finally {
      Files.setPosixFilePermissions(sub, permissions);
    }
  }

  @Test
  void forcesAMoveOntoAReadOnlyFileAndLeavesNoSetAsideCopyLikeGitMv() throws IOException {
    for (Path repository : List.of(work, twin)) {
      Path readOnly = Files.writeString(repository.resolve("b.txt"), "read-only\n");
      PosixFileAttributeView posix = Files.getFileAttributeView(readOnly, PosixFileAttributeView.class);
      if (posix != null) {
        posix.setPermissions(PosixFilePermissions.fromString("r--r--r--"));
      } else {
        Files.getFileAttributeView(readOnly, DosFileAttributeView.class).setReadOnly(true);
      }
    }
    try (Git git = Git.local().open(work)) {
      git.mv().paths("a.txt").to("b.txt").force().call();
    }
    git(twin, "mv", "-f", "a.txt", "b.txt");

    assertThat(work.resolve("b.txt")).hasContent(Files.readString(twin.resolve("b.txt")));
    assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s"));
    assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
    try (Stream<Path> files = Files.list(work)) {
      assertThat(files.map(file -> file.getFileName().toString())).noneMatch(name -> name.startsWith(".libgit4j-mv-"));
    }
  }

  @Test
  void renamesOnlyTheCaseOfAFileOnACaseInsensitiveFileSystemLikeGitMv() throws IOException {
    assumeTrue(Files.exists(work.resolve("A.TXT")), "the file system is case-sensitive");
    try (Git git = Git.local().open(work)) {
      MvResult renamed = git.mv("a.txt", "A.txt");
      git(twin, "mv", "a.txt", "A.txt");

      assertThat(renamed.moves()).containsExactly(new MvResult.Move("a.txt", "A.txt"));
      assertThat(git(work, "ls-files", "-s")).isEqualTo(git(twin, "ls-files", "-s")).contains("\tA.txt");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));
      try (Stream<Path> files = Files.list(work)) {
        assertThat(files.map(file -> file.getFileName().toString())).contains("A.txt").doesNotContain("a.txt");
      }
    }
  }

  @Test
  void pushesListsAppliesPopsAndDropsStashesLikeGitStash() throws IOException {
    boolean cliStashes = cliCanStashIn(format);
    try (Git git = Git.local().open(work)) {
      assertThat(git.stash().call().output()).isEqualTo("No local changes to save");
      if (cliStashes) {
        assertThat(git(twin, "stash", "push")).isEqualTo("No local changes to save");
      }

      for (Path clone : new Path[] {work, twin}) {
        Files.writeString(clone.resolve("a.txt"), "changed\n");
        Files.writeString(clone.resolve("new.txt"), "new\n");
        git(clone, "add", "new.txt");
      }
      StashResult saved = git.stash().message("wip").call();

      assertThat(saved.outcome()).isEqualTo(StashResult.Outcome.SAVED);
      assertThat(saved.command()).isEqualTo("git stash push -m wip");
      assertThat(saved.output()).isEqualTo("Saved working directory and index state On main: wip");
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(git.stash().list().call().output()).isEqualTo(git(work, "stash", "list"))
          .isEqualTo("stash@{0}: On main: wip");
      if (cliStashes) {
        assertThat(git(twin, "stash", "push", "-m", "wip")).isEqualTo(saved.output());
      }

      StashResult popped = git.stash().pop().call();
      assertThat(popped.outcome()).isEqualTo(StashResult.Outcome.DROPPED);
      assertThat(popped.output()).isEqualTo("Dropped refs/stash@{0} (" + saved.id().orElseThrow() + ")");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(" M a.txt\nA  new.txt");
      assertThat(git(work, "stash", "list")).isEmpty();
      if (cliStashes) {
        git(twin, "stash", "pop");
        assertThat(git(twin, "status", "--porcelain")).isEqualTo(git(work, "status", "--porcelain"));
      }

      Files.writeString(work.resolve("untracked.txt"), "untracked\n");
      assertThat(git.stash().includeUntracked().call().command()).isEqualTo("git stash push -u");
      assertThat(work.resolve("untracked.txt")).doesNotExist();
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      git.stash().pop().call();
      assertThat(work.resolve("untracked.txt")).hasContent("untracked");
      Files.delete(work.resolve("untracked.txt"));

      git.stash().call();
      commit(work, "a.txt", "committed\n", "conflicting");
      StashResult conflicted = git.stash().pop().call();

      assertThat(conflicted.outcome()).isEqualTo(StashResult.Outcome.CONFLICTS);
      assertThat(conflicted.conflicts()).containsExactly("a.txt");
      assertThat(git(work, "status", "--porcelain")).isEqualTo("UU a.txt\nA  new.txt");
      assertThat(git(work, "stash", "list").lines()).hasSize(1);
      if (cliStashes) {
        git(twin, "stash", "push");
        commit(twin, "a.txt", "committed\n", "conflicting");
        assertThatThrownBy(() -> git(twin, "stash", "pop")).isInstanceOf(IllegalStateException.class);
        assertThat(git(twin, "status", "--porcelain")).isEqualTo(git(work, "status", "--porcelain"));
      }
      git(work, "reset", "-q", "--hard");
      StashResult dropped = git.stash().drop().index(0).call();
      assertThat(dropped.command()).isEqualTo("git stash drop 'stash@{0}'");
      assertThat(git(work, "stash", "list")).isEmpty();

      assertThatInvalid(() -> git.stash().pop().apply().call());
      assertThatInvalid(() -> git.stash().pop().message("m").call());
      assertThatInvalid(() -> git.stash().index(1).call());
      assertThatInvalid(() -> git.stash().list().index(0).call());
      assertThatInvalid(() -> git.stash().drop().restoreIndex().call());
      assertThatInvalid(() -> git.stash().drop().index(-1).call());
      assertThatThrownBy(() -> git.stash().drop().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  private void copyBranchToTwin(String branch) {
    git(twin, "fetch", "-q", "--update-head-ok", work.toString(), "+refs/heads/" + branch + ":refs/heads/" + branch);
    git(twin, "reset", "-q", "--hard");
  }

  private static String lastLine(String progressThenResult) {
    String[] lines = progressThenResult.split("[\r\n]|\u001b\\[K");
    return lines[lines.length - 1];
  }

  private String abbreviated(Oid id) {
    return git(work, "rev-parse", "--short=7", id.toString());
  }

  private boolean cliCanStashIn(ObjectFormat objectFormat) {
    Path probe = scratch.resolve("stash-probe");
    git(scratch, "init", "-q", "--object-format=" + objectFormat.name().toLowerCase(Locale.ROOT), probe.toString());
    try {
      commit(probe, "probe.txt", "1\n", "probe");
      Files.writeString(probe.resolve("probe.txt"), "2\n");
      git(probe, "stash", "push");
      return true;
    } catch (IOException | IllegalStateException gitCannotStashInThisFormat) {
      return false;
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
