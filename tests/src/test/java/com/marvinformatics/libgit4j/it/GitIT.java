package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.CloneOptions;
import com.marvinformatics.libgit4j.CommitOptions;
import com.marvinformatics.libgit4j.CommitResult;
import com.marvinformatics.libgit4j.Config;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.FetchResult;
import com.marvinformatics.libgit4j.Git;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitBuilder;
import com.marvinformatics.libgit4j.Logger;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Operation;
import com.marvinformatics.libgit4j.PullResult;
import com.marvinformatics.libgit4j.PushOptions;
import com.marvinformatics.libgit4j.PushResult;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.RmResult;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Signer;
import com.marvinformatics.libgit4j.StatusResult;
import com.marvinformatics.libgit4j.Submodule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Drives {@link Git} and {@link GitBuilder} through clone, add, rm, commit, push, fetch, pull,
 * status and submodule update against repositories served by {@code git http-backend}, comparing
 * each result with what the git CLI does. A SHA-256 clone pushes to the served repository's path,
 * set with {@code withConfigs}, since libgit2 cannot push SHA-256 over HTTP yet.
 */
@BothFormats
class GitIT {

  private static final Signature JANE =
      new Signature("Jane Doe", "jane@example.com", OffsetDateTime.parse("2000-01-02T03:04:05-03:00"));
  private static final Signature CLI = Signature.now("libgit4j", "libgit4j@example.invalid");
  private static final String TOKEN = "test-token-not-a-secret";

  @TempDir Path scratch;

  @Parameter ObjectFormat format;

  private Path served;
  private Path origin;
  private SshSigner signer;
  private GitHttpBackend server;

  @BeforeEach
  void serveAnOriginWithOneCommit() throws IOException {
    Path seed = scratch.resolve("seed");
    git(scratch, "init", "-q", objectFormat(), "-b", "main", seed.toString());
    Files.writeString(seed.resolve("README"), "readme\n");
    git(seed, "add", "README");
    git(seed, "commit", "-q", "-m", "first");
    served = Files.createDirectories(scratch.resolve("served"));
    origin = served.resolve("origin.git");
    git(scratch, "clone", "-q", "--bare", "--no-local", seed.toString(), origin.toString());
    git(origin, "config", "http.receivepack", "true");
    server = new GitHttpBackend(served, scratch.resolve("http-backend.log"));
    signer = SshSigner.generate(scratch);
  }

  @AfterEach
  void stopServing() {
    server.close();
  }

  @Test
  void clonesAddsCommitsSignedAndPushesLikeTheOwnersFlowWithCredentialsGivenOnce() throws IOException {
    server.requireBasicAuth("origin.git", "x-access-token", TOKEN);
    Path work = scratch.resolve("work");
    Map<String, String> configs = new HashMap<>(pushUrl());
    configs.putAll(Map.of("user.name", JANE.name(), "user.email", JANE.email()));
    CommitResult commit;
    PushResult push;
    try (Git git = Git.builder()
        .withCredentials("x-access-token", TOKEN)
        .withSigner(Signer.ssh(signer.key()))
        .withConfigs(configs)
        .clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "changed\n");
      Files.writeString(work.resolve("abc.txt"), "abc\n");

      git.addAll();
      commit = git.commit().all().signed().message("ABC").call();
      push = git.push();
    }
    if (format == ObjectFormat.SHA1) {
      assertThat(server.authorizedRequests()).anyMatch(request -> request.contains("/origin.git/git-receive-pack"));
    }
    assertThat(push.toString()).doesNotContain(TOKEN);
    assertThat(git(origin, "rev-parse", "main")).isEqualTo(commit.id().toString());
    verifyCommit(origin, "main");
    assertThat(git(origin, "log", "-1", "--format=%an <%ae>|%cn <%ce>|%B", "main"))
        .isEqualTo("Jane Doe <jane@example.com>|Jane Doe <jane@example.com>|ABC");
    assertThat(git(origin, "show", "--name-only", "--format=", "main")).isEqualTo("README\nabc.txt");
    assertThat(git(work, "rev-parse", "origin/main")).isEqualTo(commit.id().toString());
    assertThat(git(work, "reflog", "-1", "--format=%gs", "main")).isEqualTo("commit: ABC");
    assertThat(git(work, "config", "--list", "--local")).doesNotContain("user.name", "pushurl");
    assertThat(commit).hasToString("$ git commit -a -S -m ABC\n[main " + commit.id().toString().substring(0, 7)
        + "] ABC\n 2 files changed, 2 insertions(+), 1 deletion(-)");
    assertThat(push.updates()).singleElement().satisfies(update -> {
      assertThat(update.destinationRefname()).isEqualTo("refs/heads/main");
      assertThat(update.newId()).isEqualTo(commit.id());
    });
    assertThat(push.output()).endsWith("  main -> main");
  }

  @Test
  void keepsTheCloneFetchOptionsForLaterFetchesAndPulls() throws IOException {
    server.requireBasicAuth("origin.git", "x-access-token", TOKEN);
    Path work = scratch.resolve("work");
    Path other = scratch.resolve("other");
    git(scratch, "clone", "-q", origin.toString(), other.toString());
    CloneOptions authenticated =
        new CloneOptions().fetchOptions(new FetchOptions().credentials("x-access-token", TOKEN));
    try (Git git = Git.builder().clone(server.url("origin.git"), work, authenticated)) {
      String fetched = commitAndPush(other, "fetched.txt");

      assertThat(git.fetch().updates()).singleElement()
          .satisfies(update -> assertThat(update.newId().toString()).isEqualTo(fetched));
      assertThat(git.pull().outcome()).isEqualTo(PullResult.Outcome.FAST_FORWARD);
    }
    assertThatThrownBy(() -> Git.builder().clone(server.url("origin.git"), scratch.resolve("anonymous")))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.AUTH));
  }

  @Test
  void commitsAsTheConfiguredUserWithGitLocal() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.local().clone(server.url("origin.git"), work)) {
      git(work, "config", "user.name", JANE.name());
      git(work, "config", "user.email", JANE.email());
      Files.writeString(work.resolve("new.txt"), "new\n");

      git.add("new.txt");
      CommitResult commit = git.commit().message("added").call();

      assertThat(commit.id()).isEqualTo(git.head());
      assertThat(commit.branch()).isEqualTo("main");
      assertThat(commit.filesChanged()).isEqualTo(1);
    }
    assertThat(git(work, "log", "-1", "--format=%an <%ae> %s")).isEqualTo("Jane Doe <jane@example.com> added");
  }

  @Test
  void commitsAsTheGivenIdentityAtTheTimeOfTheCommitAndSignsOnlyWhenAsked() {
    Path work = scratch.resolve("work");
    GitBuilder signing = Git.builder().withIdentity(JANE).withSigner(Signer.ssh(signer.key()));
    try (Git git = signing.clone(server.url("origin.git"), work)) {
      git.commit("signed", new CommitOptions().allowEmpty().signed());
      verifyCommit(work, "HEAD");
      git.commit().allowEmpty().message("unsigned").call();
    }
    assertThat(git(work, "cat-file", "commit", "HEAD")).doesNotContain("gpgsig");
    assertThat(git(work, "log", "-2", "--format=%an <%ae> %cn <%ce> %s"))
        .isEqualTo("Jane Doe <jane@example.com> Jane Doe <jane@example.com> unsigned\n"
            + "Jane Doe <jane@example.com> Jane Doe <jane@example.com> signed");
    assertThat(git(work, "log", "-1", "--format=%ad", "--date=format:%Y")).isNotEqualTo("2000");
  }

  @Test
  void refusesToSignWithoutASignerAndToCommitNothingOrNoMessageLikeGit() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Oid first = git.head();
      assertThatThrownBy(() -> git.commit().allowEmpty().signed().message("x").call())
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("withSigner");
      assertThatThrownBy(() -> git.commit("nothing"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.UNCHANGED));
      Files.writeString(work.resolve("README"), "changed\n");
      git.add("README");
      assertThatThrownBy(() -> git.commit(" \n\n  \n"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("Aborting commit due to empty commit message.");
      assertThat(git.head()).isEqualTo(first);

      git.commit("changed");
      git.commit("empty", new CommitOptions().allowEmpty());
    }
    assertThat(git(work, "log", "--format=%s", "-3")).isEqualTo("empty\nchanged\nfirst");
  }

  @Test
  void cleansUpAndSignsOffTheMessageLikeGitCommitDashS() {
    List<String> messages = List.of(
        "ABC",
        "  ABC  \n\n\n# kept like git -m keeps it\n\n",
        "ABC\n\nReviewed-by: Rev Iewer <rev@example.com>",
        "ABC\n\nSigned-off-by: libgit4j <libgit4j@example.invalid>",
        "ABC\n\nSigned-off-by: libgit4j <libgit4j@example.invalid>\nAcked-by: Someone <a@example.com>");
    Path work = scratch.resolve("work");
    Path byGit = scratch.resolve("by-git");
    git(scratch, "clone", "-q", origin.toString(), byGit.toString());
    List<String> ours = new ArrayList<>();
    List<String> theirs = new ArrayList<>();
    try (Git git = Git.builder().withIdentity(CLI).clone(server.url("origin.git"), work)) {
      for (String message : messages) {
        git.commit().allowEmpty().signOff().message(message).call();
        ours.add(git(work, "log", "-1", "--format=%B"));
        git(byGit, "commit", "-q", "--allow-empty", "-s", "-m", message);
        theirs.add(git(byGit, "log", "-1", "--format=%B"));
      }
    }
    assertThat(ours).isEqualTo(theirs);
  }

  @Test
  void amendsKeepingTheAuthorParentsAndMessageLikeGitCommitAmend() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(CLI).clone(server.url("origin.git"), work)) {
      Oid first = git.head();
      Files.writeString(work.resolve("README"), "one\n");
      git.add("README");
      git.commit().author(JANE).message("one").call();
      Files.writeString(work.resolve("README"), "two\n");
      git.add("README");

      CommitResult amended = git.commit().amend().call();

      assertThat(amended.command()).isEqualTo("git commit --amend --no-edit");
      assertThat(git(work, "rev-parse", "HEAD~1")).isEqualTo(first.toString());
    }
    assertThat(git(work, "log", "-1", "--format=%an <%ae> %ad|%cn|%s", "--date=iso-strict"))
        .isEqualTo("Jane Doe <jane@example.com> 2000-01-02T03:04:05-03:00|libgit4j|one");
    assertThat(git(work, "show", "HEAD:README")).isEqualTo("two");
    assertThat(git(work, "reflog", "-1", "--format=%gs", "main")).isEqualTo("commit (amend): one");
  }

  @Test
  void commitsChangesToTrackedFilesOnlyWithAllLikeGitCommitDashA() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "changed\n");
      Files.writeString(work.resolve("new.txt"), "new\n");

      git.commit().all().message("all").call();
    }
    assertThat(git(work, "show", "HEAD:README")).isEqualTo("changed");
    assertThat(git(work, "status", "--porcelain")).isEqualTo("?? new.txt");
  }

  @Test
  void reportsStatusLikeGitStatus() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.local().clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "changed\n");
      Files.writeString(work.resolve("staged.txt"), "staged\n");
      Files.writeString(work.resolve("new.txt"), "new\n");
      git.add("staged.txt");

      StatusResult status = git.status().call();

      assertThat(status.staged()).containsExactly("staged.txt");
      assertThat(status.unstaged()).containsExactly("README");
      assertThat(status.untracked()).containsExactly("new.txt");
      assertThat(status.output()).isEqualTo("## main\n" + git(work, "status", "--porcelain"));
      assertThat(git.status().untracked(false).call().untracked()).isEmpty();
    }
  }

  @Test
  void removesFilesAndTheDirectoriesTheyLeaveEmptyAndRefusesModifiedOnesLikeGitRm() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.createDirectories(work.resolve("dir"));
      Files.writeString(work.resolve("dir").resolve("a.txt"), "a\n");
      Files.writeString(work.resolve("dir").resolve("b.txt"), "b\n");
      git.addAll();
      git.commit("dir");
      Files.writeString(work.resolve("README"), "modified\n");

      assertThatThrownBy(() -> git.rm("missing.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND))
          .hasMessageStartingWith("pathspec 'missing.txt' did not match any files");
      assertThatThrownBy(() -> git.rm("README", "dir/a.txt"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED))
          .hasMessageContaining("'README'");
      assertThat(work.resolve("dir").resolve("a.txt")).exists();

      assertThat(git.rm("dir/a.txt", "dir/b.txt").output()).isEqualTo("rm 'dir/a.txt'\nrm 'dir/b.txt'");
      git.rm().cached().paths("README").call();
    }
    assertThat(work.resolve("dir")).doesNotExist();
    assertThat(work.resolve("README")).exists();
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  README\nD  dir/a.txt\nD  dir/b.txt\n?? README");
  }

  @Test
  void removesAFileAlreadyDeletedAndADirectoryOnlyWhenRecursiveLikeGitRm() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.createDirectories(work.resolve("dir"));
      Files.writeString(work.resolve("dir").resolve("a.txt"), "a\n");
      Files.writeString(work.resolve("dir").resolve("b.txt"), "b\n");
      git.addAll();
      git.commit("dir");
      Files.delete(work.resolve("README"));

      assertThat(git.rm("README").removed()).containsExactly("README");
      assertThatThrownBy(() -> git.rm("dir"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("not removing 'dir' recursively without -r");
      assertThat(git(work, "status", "--porcelain")).isEqualTo("D  README");

      RmResult removed = git.rm().recursive().paths("dir").call();

      assertThat(removed.command()).isEqualTo("git rm -r -- dir");
      assertThat(removed.removed()).containsExactly("dir/a.txt", "dir/b.txt");
    }
    assertThat(work.resolve("dir")).doesNotExist();
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  README\nD  dir/a.txt\nD  dir/b.txt");
  }

  @Test
  void refusesToMoveABranchThatMovedWhileCommittingLikeGit() {
    Path work = scratch.resolve("work");
    Signer movesMainWhileSigning = content -> {
      git(work, "commit", "-q", "--allow-empty", "-m", "meanwhile");
      return Signer.ssh(signer.key()).sign(content);
    };
    try (Git git = Git.builder().withIdentity(JANE).withSigner(movesMainWhileSigning)
        .clone(server.url("origin.git"), work)) {
      assertThatThrownBy(() -> git.commit().allowEmpty().signed().message("lost").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED));
    }
    assertThat(git(work, "log", "-1", "--format=%s")).isEqualTo("meanwhile");
  }

  @Test
  void keepsCredentialsInTheUrlOutOfTheMergeMessageAndFetchHeadLikeGitPull() throws IOException {
    server.requireBasicAuth("origin.git", "x-access-token", TOKEN);
    String anonymous = server.url("origin.git");
    Path work = scratch.resolve("work");
    Path other = scratch.resolve("other");
    git(scratch, "clone", "-q", origin.toString(), other.toString());
    Map<String, String> configs = new HashMap<>(pushUrl());
    configs.put("pull.rebase", "false");
    try (Git git = Git.builder().withIdentity(CLI).withConfigs(configs)
        .clone(anonymous.replace("://", "://x-access-token:" + TOKEN + "@"), work)) {
      commitAndPush(other, "theirs.txt");
      git.commit().allowEmpty().message("ours").call();

      PullResult pull = git.pull();

      assertThat(pull.outcome()).isEqualTo(PullResult.Outcome.MERGE);
      assertThat(pull.toString()).doesNotContain(TOKEN);
    }
    assertThat(git(work, "log", "-1", "--format=%B")).isEqualTo("Merge branch 'main' of " + anonymous);
    assertThat(Files.readString(work.resolve(".git").resolve("FETCH_HEAD")))
        .contains("branch 'main' of " + anonymous)
        .doesNotContain(TOKEN);
  }

  @Test
  void refusesToFastForwardABranchThatMovedWhileFetchingLikeGitPull() throws IOException {
    Path work = scratch.resolve("work");
    Path other = scratch.resolve("other");
    git(scratch, "clone", "-q", origin.toString(), other.toString());
    commitAndPush(other, "second.txt");
    AtomicBoolean armed = new AtomicBoolean();
    Logger movesMainBackWhileFetching = new Logger() {
      @Override
      protected void log(Operation operation, String format, Object... args) {}

      @Override
      protected void logStart(Operation operation) {
        if (armed.getAndSet(false)) {
          git(work, "update-ref", "refs/heads/main", "HEAD~1");
        }
      }
    };
    FetchOptions fetchOptions = new FetchOptions().logger(movesMainBackWhileFetching);
    try (Git git = Git.builder().withIdentity(CLI).withFetchOptions(fetchOptions)
        .clone(server.url("origin.git"), work)) {
      commitAndPush(other, "third.txt");
      armed.set(true);

      assertThatThrownBy(git::pull)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED));
    }
    assertThat(work.resolve("third.txt")).doesNotExist();
    assertThat(git(work, "log", "-1", "--format=%s", "main")).isEqualTo("first");
  }

  @Test
  void leavesTheIndexAsItWasWhenCommitAllFindsNoIdentity() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "changed\n");

      assertThatThrownBy(() -> git.commit().all().message("no identity").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));

      assertThat(git.status().call().staged()).isEmpty();
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo(" M README");
  }

  @Test
  void leavesTheIndexAsItWasWhenCommitAllFailsToSign() throws IOException {
    Path work = scratch.resolve("work");
    IllegalStateException refused = new IllegalStateException("the signer refused");
    Signer refusing = content -> {
      throw refused;
    };
    try (Git git = Git.builder().withIdentity(JANE).withSigner(refusing).clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "changed\n");

      assertThatThrownBy(() -> git.commit().all().signed().message("unsigned").call()).isSameAs(refused);

      assertThat(git.status().call().staged()).isEmpty();
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo(" M README");
  }

  @Test
  void refusesToCommitAllWhileTheIndexIsLockedLikeGit() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Oid before = git.head();
      Files.writeString(work.resolve("README"), "changed\n");
      Path lock = Files.writeString(work.resolve(".git").resolve("index.lock"), "");

      assertThatThrownBy(() -> git.commit().all().message("locked").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.LOCKED))
          .hasMessageContaining("index.lock': File exists.");
      assertThatThrownBy(() -> git.commit().allowEmpty().message("locked").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.LOCKED));

      assertThat(git.head()).isEqualTo(before);
      assertThat(lock).exists();
      Files.delete(lock);
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo(" M README");
  }

  @Test
  void refusesToUnstageContentFoundNowhereElseLikeGitRmCached() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "staged\n");
      git.add("README");
      Files.writeString(work.resolve("README"), "in the work tree\n");

      assertThatThrownBy(() -> git.rm().cached().paths("README").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MODIFIED))
          .hasMessageStartingWith("'README' has staged content different from both the file and the HEAD");
      assertThat(git(work, "show", ":README")).isEqualTo("staged");

      Files.writeString(work.resolve("README"), "staged\n");
      assertThat(git.rm().cached().paths("README").call().removed()).containsExactly("README");
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  README\n?? README");
  }

  @Test
  void keepsWhatAnotherProcessStagedBetweenCommandsLikeGit() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("a.txt"), "a\n");
      git.add("a.txt");
      git.commit("a");
      Files.writeString(work.resolve("b.txt"), "b\n");
      git(work, "add", "b.txt");
      Files.writeString(work.resolve("c.txt"), "c\n");
      git.add("c.txt");
      Files.writeString(work.resolve("d.txt"), "d\n");
      git(work, "add", "d.txt");
      git.commit("b, c and d");
      Files.writeString(work.resolve("e.txt"), "e\n");
      git(work, "add", "e.txt");

      assertThat(git.status().call().staged()).containsExactly("e.txt");
    }
    assertThat(git(work, "ls-tree", "--name-only", "HEAD")).isEqualTo("README\na.txt\nb.txt\nc.txt\nd.txt");
    assertThat(git(work, "status", "--porcelain")).isEqualTo("A  e.txt");
  }

  @Test
  void removesAFileWithStagedChangesOnceDeletedFromTheWorkTreeLikeGitRm() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.writeString(work.resolve("README"), "staged\n");
      git.add("README");
      Files.delete(work.resolve("README"));

      assertThat(git.rm().paths("README").call().removed()).containsExactly("README");
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  README");
  }

  @Test
  void refusesToPushToTheNamedUpstreamRemoteUnderAnotherNameLikeGitPushSimple() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).withConfigs(pushUrl()).clone(server.url("origin.git"), work)) {
      git(work, "checkout", "-q", "-b", "topic", "--track", "origin/main");
      git.commit().allowEmpty().message("on topic").call();

      assertThatThrownBy(() -> git.push(new PushOptions().remote("origin")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("The upstream branch of your current branch does not match");
    }
    assertThat(git(origin, "branch", "--list", "topic")).isEmpty();
  }

  @Test
  void removesADirectoryAfterOneOfItsFilesWasRemovedLikeGitRm() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.createDirectories(work.resolve("dir"));
      Files.writeString(work.resolve("dir").resolve("a.txt"), "a\n");
      Files.writeString(work.resolve("dir").resolve("b.txt"), "b\n");
      git.addAll();
      git.commit("dir");

      assertThat(git.rm("dir/a.txt").removed()).containsExactly("dir/a.txt");
      assertThat(git.rm().recursive().paths("dir").call().removed()).containsExactly("dir/b.txt");
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  dir/a.txt\nD  dir/b.txt");
  }

  @Test
  void removesFilesWhoseDirectoriesAreAlreadyGoneLikeGitRm() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Files.createDirectories(work.resolve("dir"));
      Files.writeString(work.resolve("dir").resolve("a.txt"), "a\n");
      Files.createDirectories(work.resolve("sub"));
      Files.writeString(work.resolve("sub").resolve("f"), "f\n");
      git.addAll();
      git.commit("dir and sub");
      for (Path file : List.of(work.resolve("dir").resolve("a.txt"), work.resolve("dir"),
          work.resolve("sub").resolve("f"), work.resolve("sub"))) {
        Files.delete(file);
      }

      assertThat(git.rm().recursive().paths("dir").call().removed()).containsExactly("dir/a.txt");
      assertThat(git.rm().paths("sub/f").call().removed()).containsExactly("sub/f");
    }
    assertThat(git(work, "status", "--porcelain")).isEqualTo("D  dir/a.txt\nD  sub/f");
  }

  @Test
  void pushesATagByItsShortNameAndRefusesACommitIdLikeGitPushWithReferencesOnly() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).withConfigs(pushUrl()).clone(server.url("origin.git"), work)) {
      git.commit().allowEmpty().message("release").call();
      git(work, "tag", "v1.0");

      PushResult pushed = git.push(new PushOptions().refspecs("v1.0"));

      assertThat(pushed.updates()).singleElement()
          .satisfies(update -> assertThat(update.destinationRefname()).isEqualTo("refs/tags/v1.0"));
      assertThat(git(origin, "rev-parse", "refs/tags/v1.0")).isEqualTo(git.head().toString());
      assertThat(git(origin, "rev-parse", "main")).isNotEqualTo(git.head().toString());
      assertThatThrownBy(() -> git.push(new PushOptions().refspecs(git.head() + ":main")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("src refspec '" + git.head() + "' does not match any");
      assertThatThrownBy(() -> git.push(new PushOptions().refspecs("origin/main:copy")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("The destination you provided is not a full refname");
    }
  }

  @Test
  void refusesToPullFromALocalBranchUpstream() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      git(work, "branch", "side");
      git(work, "config", "branch.main.remote", ".");
      git(work, "config", "branch.main.merge", "refs/heads/side");

      assertThatThrownBy(git::pull)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED))
          .hasMessageStartingWith("'main' tracks the local branch 'side' (remote '.')");
    }
  }

  @Test
  void refusesToAmendDuringAMergeLikeGit() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      git(work, "checkout", "-q", "-b", "side");
      git.commit().allowEmpty().message("side").call();
      git(work, "checkout", "-q", "main");
      git.commit().allowEmpty().message("main").call();
      git(work, "merge", "-q", "--no-ff", "--no-commit", "side");

      assertThatThrownBy(() -> git.commit().amend().message("amended").call())
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("You are in the middle of a merge -- cannot amend.");
    }
    assertThat(git(work, "log", "-1", "--format=%s")).isEqualTo("main");
  }

  @Test
  void pushesHeadUnderTheBranchNameOrToANamedBranchLikeGitPush() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).withConfigs(pushUrl()).clone(server.url("origin.git"), work)) {
      git.commit().allowEmpty().message("on main").call();
      assertThat(git.push(new PushOptions().refspecs("HEAD")).command()).isEqualTo("git push origin HEAD");
      assertThat(git(origin, "rev-parse", "main")).isEqualTo(git.head().toString());

      git(work, "checkout", "-q", "--detach");
      git.commit().allowEmpty().message("detached").call();
      git.push(new PushOptions().refspecs("HEAD:main"));
      assertThat(git(origin, "rev-parse", "main")).isEqualTo(git.head().toString());
    }
  }

  @Test
  void reloadsTheIndexWhenRmCannotWriteIt() throws IOException {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).clone(server.url("origin.git"), work)) {
      Path lock = Files.writeString(work.resolve(".git").resolve("index.lock"), "");

      assertThatThrownBy(() -> git.rm("README"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.LOCKED));
      Files.delete(lock);

      assertThat(git.status().call().staged()).isEmpty();
    }
    assertThat(work.resolve("README")).exists();
  }

  @Test
  void fetchesAndPullsByFastForwardAndMergesDivergedBranchesOnlyWhenConfiguredLikeGitPull() throws IOException {
    Path work = scratch.resolve("work");
    Path other = scratch.resolve("other");
    git(scratch, "clone", "-q", server.url("origin.git"), other.toString());
    String diverged;
    try (Git git = Git.builder().withIdentity(CLI).withConfigs(pushUrl()).clone(server.url("origin.git"), work)) {
      String fetched = commitAndPush(other, "fetched.txt");
      FetchResult fetch = git.fetch();
      assertThat(fetch.updates()).singleElement().satisfies(update -> {
        assertThat(update.name()).isEqualTo("refs/remotes/origin/main");
        assertThat(update.newId().toString()).isEqualTo(fetched);
      });

      PullResult pull = git.pull();
      assertThat(pull.outcome()).isEqualTo(PullResult.Outcome.FAST_FORWARD);
      assertThat(git.head().toString()).isEqualTo(fetched);
      assertThat(work.resolve("fetched.txt")).exists();
      assertThat(git(work, "reflog", "-1", "--format=%gs", "main")).isEqualTo("pull: Fast-forward");
      assertThat(git.pull().outcome()).isEqualTo(PullResult.Outcome.UP_TO_DATE);

      diverged = commitAndPush(other, "diverged.txt");
      Files.writeString(work.resolve("ours.txt"), "ours\n");
      git.add("ours.txt");
      Oid ours = git.commit("ours").id();
      assertThatThrownBy(git::pull)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageContaining("Need to specify how to reconcile divergent branches");
      git(work, "config", "pull.ff", "only");
      assertThatThrownBy(git::pull)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD));
      assertThat(git.head()).isEqualTo(ours);
      git(work, "config", "--unset", "pull.ff");
      git(work, "config", "pull.rebase", "no");

      assertThat(git.pull().outcome()).isEqualTo(PullResult.Outcome.MERGE);
      git.push();
    }
    assertThat(git(work, "log", "-1", "--format=%P|%s")).isEqualTo(git(work, "rev-parse", "HEAD~1") + " " + diverged
        + "|Merge branch 'main' of " + server.url("origin.git"));
    assertThat(git(origin, "rev-parse", "main")).isEqualTo(git(work, "rev-parse", "HEAD"));
    assertThat(git(work, "ls-files")).isEqualTo("README\ndiverged.txt\nfetched.txt\nours.txt");
  }

  @Test
  void pushesABranchWithoutAnUpstreamToOriginUnderItsNameAndRefusesADetachedHead() {
    Path work = scratch.resolve("work");
    try (Git git = Git.builder().withIdentity(JANE).withConfigs(pushUrl()).clone(server.url("origin.git"), work)) {
      git(work, "checkout", "-q", "-b", "topic");
      git.commit().allowEmpty().message("topic").call();

      PushResult pushed = git.push();

      assertThat(pushed.command()).isEqualTo("git push origin topic");
      assertThat(pushed.output()).contains(" * [new branch]      topic -> topic");
      git.commit().amend().message("topic, amended").call();
      assertThatThrownBy(git::push)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FAST_FORWARD));
      assertThat(git.push(new PushOptions().refspecs("+topic")).command()).isEqualTo("git push origin +topic");
      git.commit().amend().message("topic, amended again").call();
      PushResult forced = git.push(new PushOptions().force().refspecs("topic", "topic:renamed"));
      assertThat(forced.command()).isEqualTo("git push --force origin topic topic:renamed");
      git(work, "checkout", "-q", "--detach");
      assertThatThrownBy(git::push)
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID))
          .hasMessageStartingWith("You are not currently on a branch to push.");
    }
    assertThat(git(origin, "rev-parse", "topic")).isEqualTo(git(work, "rev-parse", "topic"));
    assertThat(git(origin, "rev-parse", "renamed")).isEqualTo(git(work, "rev-parse", "topic"));
  }

  @Test
  void clonesAtAnAbbreviatedIdThenInitsRewritesAndUpdatesASubmoduleInSeparateSteps() throws IOException {
    Path libSeed = scratch.resolve("lib-seed");
    git(scratch, "init", "-q", objectFormat(), "-b", "main", libSeed.toString());
    Files.writeString(libSeed.resolve("lib.txt"), "lib\n");
    git(libSeed, "add", "lib.txt");
    git(libSeed, "commit", "-q", "-m", "lib");
    for (String name : List.of("lib.git", "lib-mirror.git")) {
      git(scratch, "clone", "-q", "--bare", "--no-local", libSeed.toString(), served.resolve(name).toString());
    }
    Path parentSeed = scratch.resolve("parent-seed");
    git(scratch, "clone", "-q", origin.toString(), parentSeed.toString());
    git(parentSeed, "submodule", "add", "-q", server.url("lib.git"), "lib");
    git(parentSeed, "commit", "-q", "-m", "add lib");
    String withLib = git(parentSeed, "rev-parse", "HEAD");
    git(parentSeed, "commit", "-q", "--allow-empty", "-m", "later");
    git(parentSeed, "push", "-q", origin.toString(), "main");
    Path work = scratch.resolve("work");
    int requestsBefore = server.requests().size();

    CloneOptions atLib = new CloneOptions().revision(withLib.substring(0, 12));
    try (Git git = Git.local().clone(server.url("origin.git"), work, atLib)) {
      assertThat(git.head().toString()).isEqualTo(withLib);
      assertThat(git.currentBranch()).isEmpty();
      assertThat(git.objectFormat()).isEqualTo(format);
      assertThat(git.isShallow()).isFalse();
      Submodule lib = git.submodules().getFirst();
      String declared = git(work, "config", "--file", ".gitmodules", "submodule.lib.url");
      lib.setUrl(server.url("lib-mirror.git"));

      assertThat(git.submoduleUpdate().updates()).singleElement()
          .satisfies(update -> assertThat(update.path()).isEqualTo("lib"));

      assertThat(lib.headId()).isPresent().isEqualTo(lib.workTreeId());
      assertThat(lib.url()).isEqualTo(server.url("lib-mirror.git"));
      assertThat(git(work, "config", "--file", ".gitmodules", "submodule.lib.url")).isEqualTo(declared);
      lib.init(false);
      lib.setUrl(server.url("lib-other.git"));
      lib.init(false);
      assertThat(lib.url()).isEqualTo(server.url("lib-other.git"));
    }
    Path removed = scratch.resolve("removed");
    try (Git git = Git.local().withIdentity(JANE).clone(server.url("origin.git"), removed, atLib)) {
      Submodule lib = git.submodules().getFirst();
      lib.setUrl(server.url("lib-mirror.git"));
      git(removed, "rm", "-q", "lib");
      git(removed, "commit", "-q", "-m", "drop lib");

      assertThatThrownBy(() -> lib.setUrl(server.url("lib-other.git")))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      assertThat(git(removed, "config", "submodule.lib.url")).isEqualTo(server.url("lib-mirror.git"));
    }
    List<String> requests = server.requests();
    assertThat(requests.subList(requestsBefore, requests.size()))
        .anyMatch(request -> request.contains("/lib-mirror.git/"))
        .noneMatch(request -> request.contains("/lib.git/"));
    CloneOptions missing = new CloneOptions().revision("0123456789ab");
    assertThatThrownBy(() -> Git.local().clone(server.url("origin.git"), scratch.resolve("missing"), missing))
        .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
  }

  @Test
  void closesTheRepositoryItOpenedAndKeepsConfigsInMemory() {
    Path work = scratch.resolve("work");
    git(scratch, "clone", "-q", origin.toString(), work.toString());
    Repository opened;
    try (Git git = Git.builder().withConfigs(Map.of("user.name", "From Configs")).open(work);
        Config config = git.repo().config()) {
      opened = git.repo();
      assertThat(config.get("user.name")).contains("From Configs");
    }
    assertThatThrownBy(opened::isBare).isInstanceOf(IllegalStateException.class);
    assertThat(git(work, "config", "--list", "--local")).doesNotContain("From Configs");
  }

  @Test
  void buildsIndependentGitsFromOneBuilderWithWhatWasSetAtTheTime() {
    Path work = scratch.resolve("work");
    git(scratch, "clone", "-q", origin.toString(), work.toString());
    GitBuilder builder = Git.builder().withIdentity(JANE);

    try (Git first = builder.open(work)) {
      builder.withIdentity(CLI).withConfigs(Map.of("user.name", "Later"));
      try (Git second = builder.open(work);
          Config secondConfig = second.repo().config()) {
        assertThat(first.repo()).isNotSameAs(second.repo());
        assertThat(secondConfig.get("user.name")).contains("Later");
        first.commit().allowEmpty().message("first").call();
      }
      first.commit().allowEmpty().message("after the second closed").call();
    }
    assertThat(git(work, "log", "-2", "--format=%an %s"))
        .isEqualTo("Jane Doe after the second closed\nJane Doe first");
    try (Git later = builder.open(work)) {
      assertThat(later.commit().allowEmpty().message("later").call().id()).isEqualTo(later.head());
    }
    assertThat(git(work, "log", "-1", "--format=%an")).isEqualTo(CLI.name());
  }

  private Map<String, String> pushUrl() {
    return format == ObjectFormat.SHA256 ? Map.of("remote.origin.pushurl", origin.toString()) : Map.of();
  }

  private String objectFormat() {
    return "--object-format=" + format.name().toLowerCase(Locale.ROOT);
  }

  private String commitAndPush(Path workTree, String file) throws IOException {
    Files.writeString(workTree.resolve(file), file + "\n");
    git(workTree, "add", file);
    git(workTree, "commit", "-q", "-m", file);
    git(workTree, "push", "-q");
    return git(workTree, "rev-parse", "HEAD");
  }

  private void verifyCommit(Path repository, String revision) {
    List<String> command = new ArrayList<>(List.of(signer.gitConfig()));
    command.addAll(List.of("verify-commit", revision));
    git(repository, command.toArray(String[]::new));
  }
}
