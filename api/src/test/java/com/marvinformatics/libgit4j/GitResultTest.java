package com.marvinformatics.libgit4j;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Checks how each {@link GitResult} prints as git would, quoted for a shell and without secrets. */
class GitResultTest {

  private static final Oid OLD = Oid.fromString("1a2b3c4d5e6f708192a3b4c5d6e7f8091a2b3c4d");
  private static final Oid NEW = Oid.fromString("9f8e7d6c5b4a39281706f5e4d3c2b1a0f9e8d7c6");
  private static final Oid ZERO = Oid.fromString("0".repeat(40));

  @Test
  void quotesArgumentsForAPosixShellAndRedactsUrls() {
    assertThat(GitCommandLine.git(List.of("commit", "-a", "-S", "-m", "it's done!")))
        .isEqualTo("git commit -a -S -m 'it'\\''s done'\\!''");
    assertThat(GitCommandLine.git(List.of("clone", "https://x-access-token:s3cret-token@host/repo.git")))
        .isEqualTo("git clone 'https://x-access-token:***@host/repo.git'")
        .doesNotContain("s3cret");
  }

  @Test
  void keepsAMessageThatMentionsAUrlAndAnEmailAsWritten() {
    assertThat(GitCommandLine.git(List.of("commit", "-m", "Fix https://example.com/issue/7, thanks jane@example.com")))
        .isEqualTo("git commit -m 'Fix https://example.com/issue/7, thanks jane@example.com'");
  }

  @Test
  void printsACommitLikeGitCommit() {
    CommitResult result = new CommitResult("git commit -m ABC", NEW, "main", "ABC", new DiffStats(2, 3, 1), false);

    assertThat(result.filesChanged()).isEqualTo(2);
    assertThat(result).hasToString(
        "$ git commit -m ABC\n[main 9f8e7d6] ABC\n 2 files changed, 3 insertions(+), 1 deletion(-)");
    assertThat(new CommitResult("git commit -m ABC", NEW, "HEAD", "ABC", new DiffStats(1, 0, 0), true).output())
        .isEqualTo("[detached HEAD (root-commit) 9f8e7d6] ABC\n 1 file changed");
  }

  @Test
  void printsAPushLikeGitPushWithoutTheToken() {
    PushResult result = new PushResult(
        "git push",
        Urls.redact("https://x-access-token:s3cret-token@host/repo.git"),
        List.of(
            new PushUpdate("refs/heads/main", "refs/heads/main", OLD, NEW),
            new PushUpdate("refs/heads/topic", "refs/heads/topic", ZERO, NEW),
            new PushUpdate("", "refs/heads/gone", OLD, ZERO)));

    assertThat(result).hasToString(
        """
        $ git push
        To https://x-access-token:***@host/repo.git
           1a2b3c4..9f8e7d6  main -> main
         * [new branch]      topic -> topic
         - [deleted]         gone""");
    assertThat(result.toString()).doesNotContain("s3cret");
    assertThat(new PushResult("git push", "https://host/r", List.of()).output()).isEqualTo("Everything up-to-date");
  }

  @Test
  void printsAFetchAndAPullLikeGit() {
    FetchResult fetch = new FetchResult(
        "git fetch",
        "https://host/repo.git",
        List.of(
            new FetchResult.Update("refs/remotes/origin/main", Optional.of(OLD), NEW),
            new FetchResult.Update("refs/remotes/origin/topic", Optional.empty(), NEW)));

    assertThat(fetch).hasToString(
        """
        $ git fetch
        From https://host/repo.git
           1a2b3c4..9f8e7d6  main -> origin/main
         * [new branch]      topic -> origin/topic""");
    assertThat(new PullResult("git pull", fetch, PullResult.Outcome.FAST_FORWARD, Optional.of(OLD), NEW).output())
        .endsWith("\nUpdating 1a2b3c4..9f8e7d6\nFast-forward");
    FetchResult nothing = new FetchResult("git fetch", "https://host/repo.git", List.of());
    assertThat(new PullResult("git pull", nothing, PullResult.Outcome.UP_TO_DATE, Optional.of(OLD), OLD))
        .hasToString("$ git pull\nAlready up to date.");
  }

  @Test
  void printsAStatusLikeGitStatusShortAndSplitsItByState() {
    StatusResult result = new StatusResult(
        "git status",
        "main",
        List.of(
            new StatusEntry("staged.txt", null, Set.of(Status.INDEX_MODIFIED)),
            new StatusEntry("both.txt", null, Set.of(Status.INDEX_NEW, Status.WORKTREE_MODIFIED)),
            new StatusEntry("changed.txt", null, Set.of(Status.WORKTREE_DELETED)),
            new StatusEntry("new.txt", null, Set.of(Status.WORKTREE_NEW))));

    assertThat(result).hasToString(
        "$ git status\n## main\nM  staged.txt\nAM both.txt\n D changed.txt\n?? new.txt");
    assertThat(result.staged()).containsExactly("staged.txt", "both.txt");
    assertThat(result.unstaged()).containsExactly("both.txt", "changed.txt");
    assertThat(result.untracked()).containsExactly("new.txt");
    assertThat(result.isClean()).isFalse();
    assertThat(new StatusResult("git status", "main", List.of()).isClean()).isTrue();
  }

  @Test
  void printsWhatAddRmAndSubmoduleUpdateDid() {
    assertThat(new AddResult("git add -A", List.of())).hasToString("$ git add -A");
    assertThat(new RmResult("git rm -- a b", List.of("a", "b"))).hasToString("$ git rm -- a b\nrm 'a'\nrm 'b'");
    assertThat(new SubmoduleUpdateResult(
            "git submodule update --init", List.of(new SubmoduleUpdateResult.Update("lib", "lib", NEW))))
        .hasToString("$ git submodule update --init\nSubmodule path 'lib': checked out '" + NEW + "'");
  }
}
