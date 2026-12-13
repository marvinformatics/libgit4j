package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.BranchResult;
import com.marvinformatics.libgit4j.CheckoutResult;
import com.marvinformatics.libgit4j.DiffResult;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.LogEntry;
import com.marvinformatics.libgit4j.LogResult;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.ResetResult;
import com.marvinformatics.libgit4j.ShowResult;
import com.marvinformatics.libgit4j.TagResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Drives {@link Git}'s log, show, diff, tag, branch, checkout, restore and reset on a clone of a
 * local repository, comparing each result with what the git CLI prints or leaves behind.
 */
@BothFormats
class GitHistoryIT {

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path work;

  @BeforeEach
  void cloneARepositoryWithThreeCommitsAndAFeatureBranch() throws IOException {
    Path seed = scratch.resolve("seed");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(scratch, "init", "-q", objectFormat, "-b", "main", seed.toString());
    commit(seed, "a.txt", "one\n", "first");
    commit(seed, "b.txt", "two\n", "second");
    commit(seed, "a.txt", "one\nthree\n", "third\n\nWith a body.");
    git(seed, "branch", "feature", "HEAD~1");
    work = scratch.resolve("work");
    git(scratch, "clone", "-q", seed.toString(), work.toString());
    git(work, "config", "user.name", "Jane Doe");
    git(work, "config", "user.email", "jane@example.com");
  }

  @Test
  void logsLikeGitLogOneline() throws IOException {
    git(work, "checkout", "-q", "-b", "topic", "HEAD~1");
    commit(work, "c.txt", "c\n", "on topic");
    git(work, "checkout", "-q", "main");
    git(work, "merge", "-q", "--no-ff", "-m", "merge topic", "topic");
    commit(work, "d.txt", "d\n", "a subject wrapped\nover two lines\n\nand a body");

    try (Git git = Git.local().open(work)) {
      LogResult log = git.log().call();

      assertThat(log.entries().getFirst().summary()).isEqualTo("a subject wrapped over two lines");

      assertThat(log.output()).isEqualTo(git(work, "log", "--oneline"));
      assertThat(log.command()).isEqualTo("git log --oneline");
      LogEntry third =
          log.entries().stream().filter(entry -> entry.summary().equals("third")).findFirst().orElseThrow();
      assertThat(third.message()).isEqualTo("third\n\nWith a body.\n");
      assertThat(git.log().maxCount(2).call().output()).isEqualTo(git(work, "log", "--oneline", "-n", "2"));
      assertThat(git.log().firstParent().call().output()).isEqualTo(git(work, "log", "--oneline", "--first-parent"));
      assertThat(git.log().from("HEAD~1").paths("a.txt").call().output())
          .isEqualTo(git(work, "log", "--oneline", "HEAD~1", "--", "a.txt"));
      assertThat(git.log().from("origin/feature").call().command()).isEqualTo("git log --oneline origin/feature");
      assertThatInvalid(() -> git.log().maxCount(-1).call());
      assertThatInvalid(() -> git.log().maxCount(-2).call());
      assertThat(git.log().maxCount(0).call().entries()).isEmpty();
      assertThatThrownBy(() -> git.log().from("no-such-branch").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void showsACommitOrTheCommitATagNamesLikeGitShow() {
    git(work, "tag", "-a", "-m", "release", "v1", "HEAD~1");

    try (Git git = Git.local().open(work)) {
      ShowResult head = git.show("HEAD");
      ShowResult tagged = git.show("v1");
      ShowResult root = git.show("HEAD~2");

      assertThat(head.output()).isEqualTo(git(work, "show", "HEAD"));
      assertThat(head.stats().insertions()).isEqualTo(1);
      assertThat(tagged.id().toString()).isEqualTo(git(work, "rev-parse", "HEAD~1"));
      assertThat(tagged.patch()).isEqualTo(git(work, "show", "--format=", "v1^{commit}") + "\n");
      assertThat(root.output()).isEqualTo(git(work, "show", "HEAD~2"));
      assertThat(head.command()).isEqualTo("git show HEAD");
      assertThatInvalid(() -> git.show("HEAD^{tree}"));
    }
  }

  @Test
  void diffsTheWorkTreeTheIndexAndACommitLikeGitDiff() throws IOException {
    Files.writeString(work.resolve("a.txt"), "one\nthree\nfour\n");
    Files.writeString(work.resolve("b.txt"), "two\nstaged\n");
    git(work, "add", "b.txt");

    try (Git git = Git.local().open(work)) {
      DiffResult unstaged = git.diff().call();
      DiffResult staged = git.diff().cached().call();
      DiffResult sinceFirst = git.diff().against("HEAD~2").call();

      assertThat(unstaged.output()).isEqualTo(git(work, "diff"));
      assertThat(unstaged.deltas()).hasSize(1);
      assertThat(staged.output()).isEqualTo(git(work, "diff", "--cached"));
      assertThat(sinceFirst.output()).isEqualTo(git(work, "diff", "HEAD~2"));
      assertThat(git.diff().cached().against("HEAD~2").call().output())
          .isEqualTo(git(work, "diff", "--cached", "HEAD~2"));
      assertThat(git.diff().against("HEAD~2").paths("b.txt").call().output())
          .isEqualTo(git(work, "diff", "HEAD~2", "--", "b.txt"));
      assertThat(staged.command()).isEqualTo("git diff --cached");
      assertThat(sinceFirst.stats().filesChanged()).isEqualTo(2);
    }
  }

  @Test
  void diffsAndShowsARenameAsARenameLikeGit() throws IOException {
    commit(work, "long.txt", "line 1\nline 2\nline 3\nline 4\nline 5\nline 6\n", "long file");
    git(work, "mv", "long.txt", "renamed.txt");

    try (Git git = Git.local().open(work)) {
      assertThat(git.diff().cached().call().output())
          .contains("rename from long.txt")
          .isEqualTo(git(work, "diff", "--cached"));
      git(work, "commit", "-q", "-m", "rename");
      assertThat(git.show("HEAD").output()).isEqualTo(git(work, "show", "HEAD"));

      git(work, "mv", "renamed.txt", "edited.txt");
      Files.writeString(work.resolve("edited.txt"), "line 1\nline 2\nline 3\nline 4\nline 5\nline six\n");
      git(work, "add", "edited.txt");
      assertThat(withoutSimilarityScore(git.diff().cached().call().output()))
          .contains("rename to edited.txt")
          .isEqualTo(withoutSimilarityScore(git(work, "diff", "--cached")));
    }
  }

  @Test
  void createsListsAndDeletesTagsAndRefusesContradictionsLikeGitTag() {
    try (Git git = Git.local().open(work)) {
      TagResult lightweight = git.tag("v1");
      TagResult annotated = git.tag().name("v2").message("Release two").target("HEAD~1").call();

      assertThat(git(work, "cat-file", "-t", "v1")).isEqualTo("commit");
      assertThat(lightweight.id().orElseThrow().toString()).isEqualTo(git(work, "rev-parse", "HEAD"));
      assertThat(git(work, "cat-file", "-t", "v2")).isEqualTo("tag");
      assertThat(annotated.id().orElseThrow().toString()).isEqualTo(git(work, "rev-parse", "v2"));
      assertThat(git(work, "rev-parse", "v2^{commit}")).isEqualTo(git(work, "rev-parse", "HEAD~1"));
      assertThat(git(work, "tag", "-l", "--format=%(contents)", "v2")).isEqualTo("Release two");
      assertThat(annotated.command()).isEqualTo("git tag -a -m 'Release two' v2 'HEAD~1'");
      assertThat(git.tag().list().call().output()).isEqualTo(git(work, "tag", "-l"));
      assertThat(git.tag().list().pattern("v2*").call().tags()).containsExactly("v2");

      assertThatThrownBy(() -> git.tag("v1"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      git.tag().name("v1").target("HEAD~2").force().call();
      assertThat(git(work, "rev-parse", "v1")).isEqualTo(git(work, "rev-parse", "HEAD~2"));

      String was = git(work, "rev-parse", "--short=7", "v1");
      TagResult deleted = git.tag().delete().name("v1").call();
      assertThat(deleted.output()).isEqualTo("Deleted tag 'v1' (was " + was + ")");
      assertThat(git(work, "tag", "-l")).isEqualTo("v2");
      assertThatThrownBy(() -> git.tag().delete().name("v1").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      assertThatInvalid(() -> git.tag().list().name("v3").call());
      assertThatInvalid(() -> git.tag().list().delete().call());
      assertThatInvalid(() -> git.tag().delete().name("v2").message("m").call());
      assertThatInvalid(() -> git.tag().pattern("v*").name("v3").call());
      assertThatInvalid(() -> git.tag().message("m").call());
    }
  }

  @Test
  void createsListsAndDeletesBranchesAndRefusesContradictionsLikeGitBranch() throws IOException {
    try (Git git = Git.local().open(work)) {
      BranchResult atHead = git.branch("here");
      BranchResult tracking = git.branch().name("from-origin").startPoint("origin/feature").call();
      git.branch().name("from-main").startPoint("main").track().call();
      git.branch().name("plain").startPoint("HEAD~2").call();

      assertThat(atHead.id().orElseThrow().toString()).isEqualTo(git(work, "rev-parse", "HEAD"));
      assertThat(tracking.command()).isEqualTo("git branch from-origin origin/feature");
      assertThat(git(work, "rev-parse", "--abbrev-ref", "from-origin@{upstream}")).isEqualTo("origin/feature");
      assertThat(git(work, "rev-parse", "--abbrev-ref", "from-main@{upstream}")).isEqualTo("main");
      assertThat(git(work, "config", "--get", "--default", "none", "branch.plain.merge")).isEqualTo("none");
      assertThat(git.branch().list().call().output()).isEqualTo(git(work, "branch", "--list"));
      assertThat(git.branch().list().call().current()).isEqualTo("main");
      git(work, "checkout", "-q", "--detach", "HEAD~1");
      assertThat(git.branch().list().call().output()).isEqualTo(git(work, "branch", "--list"));
      git(work, "checkout", "-q", "main");

      assertThatThrownBy(() -> git.branch("here"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      git.branch().name("here").startPoint("HEAD~1").force().call();
      assertThat(git(work, "rev-parse", "here")).isEqualTo(git(work, "rev-parse", "HEAD~1"));
      assertThatInvalid(() -> git.branch().name("main").startPoint("HEAD~1").force().call());

      git(work, "checkout", "-q", "-b", "unmerged");
      commit(work, "u.txt", "u\n", "unmerged work");
      git(work, "checkout", "-q", "main");
      assertThatInvalid(() -> git.branch().delete().name("unmerged").call());
      assertThat(git(work, "branch", "--list", "unmerged")).isNotEmpty();
      String was = git(work, "rev-parse", "--short=7", "unmerged");
      BranchResult forced = git.branch().delete().force().name("unmerged").call();
      assertThat(forced.output()).isEqualTo("Deleted branch unmerged (was " + was + ").");
      assertThat(forced.command()).isEqualTo("git branch -D unmerged");
      assertThat(git.branch().delete().name("here").call().deleted()).isTrue();
      assertThat(git(work, "branch", "--list", "here", "unmerged")).isEmpty();

      assertThatInvalid(() -> git.branch().delete().name("main").call());
      assertThatInvalid(() -> git.branch().list().name("x").call());
      assertThatInvalid(() -> git.branch().delete().name("plain").startPoint("main").call());
      assertThatInvalid(() -> git.branch().name("x").startPoint("HEAD~1").track().call());
      assertThatInvalid(() -> git.branch().delete().call());
      assertThatThrownBy(() -> git.branch().delete().name("no-such").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void switchesCreatesTracksAndDetachesAndKeepsLocalChangesLikeGitSwitch() throws IOException {
    try (Git git = Git.local().open(work)) {
      CheckoutResult remote = git.checkout("feature");

      assertThat(remote.created()).isTrue();
      assertThat(remote.output()).isEqualTo("Switched to a new branch 'feature'");
      assertThat(git(work, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("feature");
      assertThat(git(work, "rev-parse", "--abbrev-ref", "feature@{upstream}")).isEqualTo("origin/feature");
      assertThat(work.resolve("a.txt")).hasContent("one");
      assertThat(git(work, "status", "--porcelain")).isEmpty();

      CheckoutResult back = git.checkout("main");
      assertThat(back.output()).isEqualTo("Switched to branch 'main'");
      assertThat(back.command()).isEqualTo("git switch main");
      assertThat(work.resolve("a.txt")).hasContent("one\nthree");

      CheckoutResult created = git.checkout().create().name("topic").startPoint("HEAD~2").call();
      assertThat(created.command()).isEqualTo("git switch -c topic 'HEAD~2'");
      assertThat(git(work, "rev-parse", "topic")).isEqualTo(git(work, "rev-parse", "main~2"));
      assertThat(work.resolve("b.txt")).doesNotExist();

      String second = git(work, "rev-parse", "main~1");
      CheckoutResult detached = git.checkout(second);
      assertThat(detached.branch()).isEqualTo("HEAD");
      assertThat(detached.output()).isEqualTo("HEAD is now at " + second.substring(0, 7) + " second");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(second);
      assertThat(git.currentBranch()).isEmpty();
      git.checkout().detach().name("main").call();
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(git(work, "rev-parse", "main"));
      assertThat(git.currentBranch()).isEmpty();

      git.checkout("main");
      Files.writeString(work.resolve("a.txt"), "local\n");
      assertThatThrownBy(() -> git.checkout("topic"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(git(work, "rev-parse", "--abbrev-ref", "HEAD")).isEqualTo("main");
      assertThat(work.resolve("a.txt")).hasContent("local");
      assertThatThrownBy(() -> git.checkout().create().name("blocked").startPoint("HEAD~2").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.CONFLICT));
      assertThat(git(work, "branch", "--list", "blocked")).isEmpty();
      CheckoutResult forced = git.checkout().name("topic").force().call();
      assertThat(forced.command()).isEqualTo("git switch --discard-changes topic");
      assertThat(work.resolve("a.txt")).hasContent("one");

      assertThatInvalid(() -> git.checkout().create().detach().name("x").call());
      assertThatInvalid(() -> git.checkout().name("main").startPoint("HEAD").call());
      assertThatInvalid(() -> git.checkout().call());
      assertThatThrownBy(() -> git.checkout().create().name("main").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.EXISTS));
      assertThatThrownBy(() -> git.checkout("no-such"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void staysOnTheBranchWhenCheckingOutHeadAheadOfOriginLikeGitCheckout() throws IOException {
    commit(work, "local.txt", "local\n", "ahead of origin");
    String ahead = git(work, "rev-parse", "HEAD");

    try (Git git = Git.local().open(work)) {
      CheckoutResult head = git.checkout("HEAD");

      assertThat(head.branch()).isEqualTo("main");
      assertThat(head.created()).isFalse();
      assertThat(head.command()).isEqualTo("git checkout HEAD");
      assertThat(git(work, "symbolic-ref", "HEAD")).isEqualTo("refs/heads/main");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(ahead);
      assertThat(work.resolve("local.txt")).hasContent("local");
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(git(work, "branch", "--list", "HEAD")).isEmpty();
    }
  }

  @Test
  void restoresTheWorkTreeAndTheIndexLikeGitRestore() throws IOException {
    Files.writeString(work.resolve("a.txt"), "changed\n");
    Files.writeString(work.resolve("b.txt"), "staged\n");
    git(work, "add", "b.txt");
    Files.writeString(work.resolve("b.txt"), "staged and changed\n");

    try (Git git = Git.local().open(work)) {
      git.restore("a.txt");
      assertThat(work.resolve("a.txt")).hasContent("one\nthree");

      assertThat(git.restore().staged().paths("b.txt").call().command()).isEqualTo("git restore --staged -- b.txt");
      assertThat(git(work, "diff", "--cached", "--name-only")).isEmpty();
      assertThat(work.resolve("b.txt")).hasContent("staged and changed");

      git.restore().source("HEAD~2").paths("a.txt").call();
      assertThat(work.resolve("a.txt")).hasContent("one");
      assertThat(git(work, "diff", "--cached", "--name-only")).isEmpty();

      git(work, "add", "b.txt");
      git.restore().staged().worktree().paths("b.txt").call();
      assertThat(work.resolve("b.txt")).hasContent("two");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(" M a.txt");

      assertThatInvalid(() -> git.restore().call());
    }
  }

  @Test
  void refusesAPathspecThatMatchesNothingKnownAndRestoresNothingLikeGitRestore() throws IOException {
    Files.writeString(work.resolve("a.txt"), "changed\n");
    Files.writeString(work.resolve("new.txt"), "new\n");
    git(work, "add", "new.txt");

    try (Git git = Git.local().open(work)) {
      assertThatThrownBy(() -> git.restore("a.txt", "missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND))
          .hasMessageContaining("'missing.txt'");
      assertThat(work.resolve("a.txt")).hasContent("changed");
      assertThatThrownBy(() -> git(work, "restore", "a.txt", "missing.txt")).isInstanceOf(IllegalStateException.class);
      assertThat(work.resolve("a.txt")).hasContent("changed");
      git.restore().source("HEAD~2").paths("b.txt").call();
      assertThat(work.resolve("b.txt")).doesNotExist();
      assertThatThrownBy(() -> git.restore().source("HEAD~2").paths("missing.txt").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      git.restore().staged().paths("new.txt").call();
      git.restore("*.txt");

      assertThat(git(work, "status", "--porcelain")).isEqualTo("?? new.txt");
    }
  }

  @Test
  void resetsSoftMixedHardAndPathsLikeGitReset() throws IOException {
    String first = git(work, "rev-parse", "HEAD~2");
    try (Git git = Git.local().open(work)) {
      git.reset().soft().target("HEAD~1").call();
      assertThat(git(work, "status", "--porcelain")).isEqualTo("M  a.txt");

      git.reset().call();
      assertThat(git(work, "status", "--porcelain")).isEqualTo(" M a.txt");

      Files.writeString(work.resolve("b.txt"), "staged\n");
      git(work, "add", "b.txt");
      ResetResult paths = git.reset().paths("b.txt").call();
      assertThat(paths.command()).isEqualTo("git reset -- b.txt");
      assertThat(git(work, "status", "--porcelain")).isEqualTo(" M a.txt\n M b.txt");

      ResetResult hard = git.reset().hard().target(first).call();
      assertThat(hard.output()).isEqualTo("HEAD is now at " + first.substring(0, 7) + " first");
      assertThat(git(work, "rev-parse", "HEAD")).isEqualTo(first);
      assertThat(git(work, "status", "--porcelain")).isEmpty();
      assertThat(work.resolve("b.txt")).doesNotExist();

      assertThatInvalid(() -> git.reset().soft().hard().call());
      assertThatInvalid(() -> git.reset().hard().paths("a.txt").call());
    }
  }

  @Test
  void resetsPathsToATreeLikeGitResetTreeIsh() throws IOException {
    Files.writeString(work.resolve("a.txt"), "staged\n");
    git(work, "add", "a.txt");
    String tree = git(work, "rev-parse", "HEAD~2^{tree}");

    try (Git git = Git.local().open(work)) {
      ResetResult paths = git.reset().target(tree).paths("a.txt").call();

      assertThat(paths.command()).isEqualTo("git reset " + tree + " -- a.txt");
      assertThat(git(work, "ls-files", "-s", "a.txt")).isEqualTo(git(work, "ls-tree", "HEAD~2", "a.txt")
          .replaceFirst("^(\\d+) blob (\\w+)\\t", "$1 $2 0\t"));
      assertThat(work.resolve("a.txt")).hasContent("staged");
      assertThatThrownBy(() -> git.reset().target(tree).call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
    }
  }

  @Test
  void resetsRestoresDiffsAndLogsOnABranchWithNoCommitLikeGit() throws IOException {
    Path unborn = scratch.resolve("unborn");
    git(scratch, "init", "-q", "--object-format=" + format.name().toLowerCase(Locale.ROOT), "-b", "main",
        unborn.toString());
    Path twin = scratch.resolve("twin");
    git(scratch, "init", "-q", "--object-format=" + format.name().toLowerCase(Locale.ROOT), "-b", "main",
        twin.toString());
    for (Path repository : List.of(unborn, twin)) {
      Files.writeString(repository.resolve("a.txt"), "a\n");
      Files.writeString(repository.resolve("b.txt"), "b\n");
      Files.writeString(repository.resolve("c.txt"), "c\n");
      git(repository, "add", "a.txt", "b.txt", "c.txt");
    }

    try (Git git = Git.local().open(unborn)) {
      assertThat(git.diff().cached().call().output()).isEqualTo(git(twin, "diff", "--cached"));
      assertThatThrownBy(() -> git.log().call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNBORN_BRANCH));

      git.reset().paths("a.txt").call();
      git(twin, "reset", "-q", "--", "a.txt");
      assertThat(git(unborn, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));

      String staged = git(unborn, "ls-files", "-s");
      assertThatThrownBy(() -> git.restore().staged().paths("b.txt").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNBORN_BRANCH));
      assertThatThrownBy(() -> git(twin, "restore", "--staged", "b.txt")).isInstanceOf(IllegalStateException.class);
      assertThat(git(unborn, "ls-files", "-s")).isEqualTo(staged).isEqualTo(git(twin, "ls-files", "-s"));

      git.reset().soft().call();
      git(twin, "reset", "-q", "--soft");
      assertThat(git(unborn, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"));

      git.reset().call();
      git(twin, "reset", "-q");
      assertThat(git(unborn, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("?? a.txt\n?? b.txt\n?? c.txt");

      git(unborn, "add", "c.txt");
      git(twin, "add", "c.txt");
      git.reset().hard().call();
      git(twin, "reset", "-q", "--hard");
      assertThat(git(unborn, "status", "--porcelain")).isEqualTo(git(twin, "status", "--porcelain"))
          .isEqualTo("?? a.txt\n?? b.txt");
      assertThat(unborn.resolve("c.txt")).doesNotExist();
    }
  }

  private static String withoutSimilarityScore(String patch) {
    return patch.replaceAll("(?m)^similarity index \\d+%$", "similarity index");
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
