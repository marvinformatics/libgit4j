package com.marvinformatics.libgit4j.it;

import static com.marvinformatics.libgit4j.it.GitCli.git;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.marvinformatics.libgit4j.AnnotatedCommit;
import com.marvinformatics.libgit4j.CheckoutOptions;
import com.marvinformatics.libgit4j.Commit;
import com.marvinformatics.libgit4j.ErrorCode;
import com.marvinformatics.libgit4j.FetchOptions;
import com.marvinformatics.libgit4j.GitException;
import com.marvinformatics.libgit4j.GitObject;
import com.marvinformatics.libgit4j.Index;
import com.marvinformatics.libgit4j.InitOptions;
import com.marvinformatics.libgit4j.MergeAnalysis;
import com.marvinformatics.libgit4j.MergeAnalysisResult;
import com.marvinformatics.libgit4j.MergeOptions;
import com.marvinformatics.libgit4j.ObjectFormat;
import com.marvinformatics.libgit4j.Oid;
import com.marvinformatics.libgit4j.Reference;
import com.marvinformatics.libgit4j.Remote;
import com.marvinformatics.libgit4j.Repository;
import com.marvinformatics.libgit4j.Signature;
import com.marvinformatics.libgit4j.Tags;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;

/**
 * Lists, edits, removes and renames remotes, fetches with prune and tag options, and pulls by
 * composing fetch, merge analysis and merge, through the public API on SHA-1 and SHA-256
 * repositories, checking each result against the git CLI.
 */
@BothFormats
class RemotesIT {

  private static final Signature AUTHOR =
      new Signature("libgit4j", "libgit4j@example.invalid", OffsetDateTime.parse("2026-01-02T03:04:05-03:00"));

  @TempDir Path root;

  @Parameter ObjectFormat format;

  private Path upstream;
  private Path clone;
  private Path gitClone;

  @BeforeEach
  void createUpstreamWithTwoBranches() throws IOException {
    root = root.toRealPath();
    upstream = root.resolve("upstream");
    clone = root.resolve("clone");
    gitClone = root.resolve("git-clone");
    String objectFormat = "--object-format=" + format.name().toLowerCase(Locale.ROOT);
    git(root, "init", "-q", objectFormat, "-b", "main", upstream.toString());
    commitNewFile(upstream, "one");
    git(upstream, "branch", "gone");
  }

  @Test
  void listsChangesAndRemovesRemotesLikeGitRemote() {
    try (Repository repository = Repository.init(clone, new InitOptions().objectFormat(format))) {
      repository.addRemote("origin", upstream.toString()).close();
      repository.addRemote("backup", "https://example.invalid/backup.git").close();

      assertThat(repository.remotes()).containsExactly("backup", "origin").isEqualTo(gitLines(clone, "remote"));

      repository.remoteSetUrl("backup", "https://example.invalid/moved.git");
      repository.remoteSetPushUrl("backup", "https://example.invalid/push.git");
      assertThat(git(clone, "remote", "get-url", "backup")).isEqualTo("https://example.invalid/moved.git");
      assertThat(git(clone, "remote", "get-url", "--push", "backup")).isEqualTo("https://example.invalid/push.git");
      try (Remote backup = repository.findRemote("backup")) {
        assertThat(backup.url()).isEqualTo("https://example.invalid/moved.git");
        assertThat(backup.pushUrl()).isEqualTo("https://example.invalid/push.git");
      }

      repository.remoteSetPushUrl("backup", null);
      assertThat(git(clone, "remote", "get-url", "--push", "backup")).isEqualTo("https://example.invalid/moved.git");
      repository.remoteSetPushUrl("backup", null);
      assertThat(git(clone, "config", "--get-regexp", "remote\\.backup\\.")).doesNotContain("pushurl");

      repository.remoteAddFetch("origin", "+refs/heads/gone:refs/heads/gone-copy");
      repository.remoteAddPush("origin", "refs/heads/main:refs/heads/published");
      try (Remote origin = repository.findRemote("origin")) {
        assertThat(origin.fetchRefspecs()).isEqualTo(gitLines(clone, "config", "--get-all", "remote.origin.fetch"));
        assertThat(origin.pushRefspecs()).containsExactly("refs/heads/main:refs/heads/published");
        origin.fetch();
      }
      assertThat(gitLines(clone, "for-each-ref", "--format=%(refname)", "refs/remotes"))
          .containsExactly("refs/remotes/origin/gone", "refs/remotes/origin/main");

      repository.remoteDelete("origin");

      assertThat(repository.remotes()).containsExactly("backup").isEqualTo(gitLines(clone, "remote"));
      assertThat(git(clone, "for-each-ref", "refs/remotes")).isEmpty();
      assertThatThrownBy(() -> repository.remoteDelete("origin"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
  }

  @Test
  void renamesARemoteAndItsTrackingBranchesLikeGitRemoteRename() {
    String url = upstream.toUri().toString();
    git(root, "clone", "-q", url, gitClone.toString());
    try (Repository repository = Repository.clone(url, clone)) {
      assertThat(repository.remoteRename("origin", "upstream")).isEmpty();
      git(gitClone, "remote", "rename", "origin", "upstream");

      assertThat(repository.remotes()).containsExactly("upstream").isEqualTo(gitLines(clone, "remote"));
      assertThat(remoteTrackingBranches(clone))
          .contains("refs/remotes/upstream/main")
          .isEqualTo(remoteTrackingBranches(gitClone));
      assertThat(git(clone, "symbolic-ref", "refs/remotes/upstream/HEAD"))
          .isEqualTo(git(gitClone, "symbolic-ref", "refs/remotes/upstream/HEAD"));
      assertThat(git(clone, "config", "branch.main.remote")).isEqualTo("upstream");
      try (Remote renamed = repository.findRemote("upstream")) {
        assertThat(renamed.fetchRefspecs()).containsExactly("+refs/heads/*:refs/remotes/upstream/*");
      }
      assertThatThrownBy(() -> repository.remoteRename("upstream", "bad name"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
    }
  }

  @Test
  void leavesARemoteWithoutItsDefaultRefspecAsItWasAndReturnsTheRefspecs() {
    try (Repository repository = Repository.init(clone, new InitOptions().objectFormat(format))) {
      repository.addRemote("mirror", upstream.toUri().toString()).close();
      git(clone, "config", "--replace-all", "remote.mirror.fetch", "+refs/heads/main:refs/heads/mirrored");

      assertThat(repository.remoteRename("mirror", "copy")).containsExactly("+refs/heads/main:refs/heads/mirrored");
      assertThat(gitLines(clone, "config", "--get-all", "remote.copy.fetch"))
          .containsExactly("+refs/heads/main:refs/heads/mirrored");
    }
  }

  @Test
  void refusesToRenameARemoteWithItsDefaultRefspecAndOthersBeforeChangingAnything() {
    try (Repository repository = Repository.clone(upstream.toUri().toString(), clone)) {
      repository.remoteAddFetch("origin", "+refs/heads/gone:refs/heads/gone-copy");
      String configBefore = git(clone, "config", "--list", "--local");

      assertThatThrownBy(() -> repository.remoteRename("origin", "upstream"))
          .hasMessageContaining("default fetch refspec and others")
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      assertThat(git(clone, "config", "--list", "--local")).isEqualTo(configBefore);
      assertThat(remoteTrackingBranches(clone)).contains("refs/remotes/origin/main");
    }
  }

  @Test
  void refusesToRenameARemoteWhoseConfigLibgit2WouldWriteUnescaped() {
    try (Repository repository = Repository.init(clone, new InitOptions().objectFormat(format))) {
      repository.addRemote("windows", "C:\\repositories\\project").close();
      String configBefore = git(clone, "config", "--list", "--local");

      assertThatThrownBy(() -> repository.remoteRename("windows", "renamed"))
          .hasMessageContaining("unescaped")
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_SUPPORTED));
      assertThat(git(clone, "config", "--list", "--local")).isEqualTo(configBefore);
      assertThat(git(clone, "remote", "get-url", "windows")).isEqualTo("C:\\repositories\\project");
    }
  }

  @Test
  void changingAMissingRemoteFailsWithNotFoundLikeGitRemote() {
    try (Repository repository = Repository.init(clone, new InitOptions().objectFormat(format))) {
      String configBefore = git(clone, "config", "--list", "--local");

      List<ThrowingCallable> changes =
          List.of(
              () -> repository.remoteSetUrl("missing", "https://example.invalid/x.git"),
              () -> repository.remoteSetPushUrl("missing", "https://example.invalid/x.git"),
              () -> repository.remoteSetPushUrl("missing", null),
              () -> repository.remoteAddFetch("missing", "+refs/heads/*:refs/remotes/missing/*"),
              () -> repository.remoteAddPush("missing", "refs/heads/main:refs/heads/main"),
              () -> repository.remoteSetAutotag("missing", Tags.NONE));
      for (ThrowingCallable change : changes) {
        assertThatThrownBy(change)
            .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.NOT_FOUND));
      }
      assertThatThrownBy(() -> repository.remoteSetUrl("in..valid", "https://example.invalid/x.git"))
          .isInstanceOfSatisfying(GitException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_SPEC));
      assertThat(git(clone, "config", "--list", "--local")).isEqualTo(configBefore);
    }
  }

  @Test
  void checksRemoteNamesLikeGitRemoteAdd() {
    assertThat(Remote.nameIsValid("origin")).isTrue();
    assertThat(Remote.nameIsValid("bad name")).isFalse();
    assertThat(Remote.nameIsValid("")).isFalse();
  }

  @Test
  void prunesOnlyWhenAskedOrConfiguredLikeGitFetchPrune() {
    git(root, "clone", "-q", upstream.toString(), gitClone.toString());
    try (Repository repository = Repository.clone(upstream.toString(), clone);
        Remote origin = repository.findRemote("origin")) {
      git(upstream, "branch", "-D", "gone");

      origin.fetch();
      git(gitClone, "fetch", "-q");
      assertThat(remoteTrackingBranches(clone))
          .contains("refs/remotes/origin/gone")
          .isEqualTo(remoteTrackingBranches(gitClone));

      origin.fetch(new FetchOptions().prune(true));
      git(gitClone, "fetch", "-q", "--prune");
      assertThat(remoteTrackingBranches(clone))
          .doesNotContain("refs/remotes/origin/gone")
          .isEqualTo(remoteTrackingBranches(gitClone));
    }
  }

  @Test
  void followsFetchPruneConfigUnlessToldOtherwise() {
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      git(upstream, "branch", "-D", "gone");
      git(clone, "config", "remote.origin.prune", "true");

      try (Remote origin = repository.findRemote("origin")) {
        origin.fetch(new FetchOptions().prune(false));
        assertThat(remoteTrackingBranches(clone)).contains("refs/remotes/origin/gone");

        origin.fetch();
        assertThat(remoteTrackingBranches(clone)).doesNotContain("refs/remotes/origin/gone");
      }
    }
  }

  @Test
  void fallsBackToFetchPruneLikeGitFetch() {
    git(root, "clone", "-q", upstream.toString(), gitClone.toString());
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      git(upstream, "branch", "-D", "gone");
      git(clone, "config", "fetch.prune", "true");
      git(gitClone, "config", "fetch.prune", "true");

      try (Remote origin = repository.findRemote("origin")) {
        origin.fetch();
      }
      git(gitClone, "fetch", "-q");

      assertThat(remoteTrackingBranches(clone))
          .doesNotContain("refs/remotes/origin/gone")
          .isEqualTo(remoteTrackingBranches(gitClone));
    }
  }

  @Test
  void theRemotesPruneSettingWinsOverFetchPruneLikeGitFetch() {
    git(root, "clone", "-q", upstream.toString(), gitClone.toString());
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      git(upstream, "branch", "-D", "gone");
      for (Path workTree : List.of(clone, gitClone)) {
        git(workTree, "config", "fetch.prune", "true");
        git(workTree, "config", "remote.origin.prune", "false");
      }

      try (Remote origin = repository.findRemote("origin")) {
        origin.fetch();
      }
      git(gitClone, "fetch", "-q");

      assertThat(remoteTrackingBranches(clone))
          .contains("refs/remotes/origin/gone")
          .isEqualTo(remoteTrackingBranches(gitClone));
    }
  }

  @Test
  void followsTheRemoteTagOptionUnlessToldOtherwise() {
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      repository.remoteSetAutotag("origin", Tags.NONE);
      assertThat(git(clone, "config", "remote.origin.tagOpt")).isEqualTo("--no-tags");
      commitNewFile(upstream, "two");
      git(upstream, "tag", "v2");

      try (Remote origin = repository.findRemote("origin")) {
        assertThat(origin.autotag()).isEqualTo(Tags.NONE);
        origin.fetch();
        assertThat(repository.tagNames(null)).isEmpty();

        origin.fetch(new FetchOptions().tags(Tags.AUTO));
        assertThat(repository.tagNames(null)).containsExactly("v2");
      }
      repository.remoteSetAutotag("origin", Tags.AUTO);
      assertThat(gitLines(clone, "config", "--get-regexp", "remote\\.origin\\."))
          .noneMatch(line -> line.contains("tagopt"));
    }
  }

  @Test
  void pullFastForwardsLikeGitPull() {
    git(root, "clone", "-q", upstream.toString(), gitClone.toString());
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      commitNewFile(upstream, "two");

      MergeAnalysisResult analysis = pull(repository);
      git(gitClone, "pull", "-q", "--no-rebase");

      assertThat(analysis.analysis()).contains(MergeAnalysis.FASTFORWARD);
      assertThat(git(clone, "rev-parse", "HEAD")).isEqualTo(git(gitClone, "rev-parse", "HEAD"));
      assertThat(git(clone, "status", "--porcelain")).isEmpty();
      assertThat(clone.resolve("two")).hasContent("two");
    }
  }

  @Test
  void pullMergesDivergedHistoryLikeGitPull() {
    git(root, "clone", "-q", upstream.toString(), gitClone.toString());
    try (Repository repository = Repository.clone(upstream.toString(), clone)) {
      commitNewFile(upstream, "theirs");
      commitNewFile(clone, "ours");
      commitNewFile(gitClone, "ours");
      Oid ours = Oid.fromString(git(clone, "rev-parse", "HEAD"));
      Oid theirs = Oid.fromString(git(upstream, "rev-parse", "HEAD"));

      MergeAnalysisResult analysis = pull(repository);
      git(gitClone, "pull", "-q", "--no-rebase", "--no-edit");

      assertThat(analysis.analysis()).containsExactly(MergeAnalysis.NORMAL);
      try (Commit merge = repository.findCommit(Oid.fromString(git(clone, "rev-parse", "HEAD")))) {
        assertThat(merge.parentIds()).containsExactly(ours, theirs);
        assertThat(merge.treeId().toString()).isEqualTo(git(gitClone, "rev-parse", "HEAD^{tree}"));
      }
      assertThat(git(clone, "status", "--porcelain")).isEmpty();
      assertThat(clone.resolve(".git/MERGE_HEAD")).doesNotExist();
    }
  }

  private static MergeAnalysisResult pull(Repository repository) {
    try (Remote origin = repository.findRemote("origin")) {
      origin.fetch();
    }
    try (Reference head = repository.head();
        AnnotatedCommit theirs = repository.annotatedCommitFromRevspec("refs/remotes/origin/main")) {
      MergeAnalysisResult analysis = repository.mergeAnalysis(List.of(theirs));
      if (analysis.analysis().contains(MergeAnalysis.FASTFORWARD)) {
        try (GitObject target = repository.revParse(theirs.id().toString())) {
          repository.checkoutTree(target);
        }
        head.setTarget(theirs.id(), "pull: Fast-forward").close();
      } else if (analysis.analysis().contains(MergeAnalysis.NORMAL)) {
        repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());
        try (Index index = repository.index()) {
          assertThat(index.hasConflicts()).isFalse();
          repository.commit(
              "HEAD", AUTHOR, AUTHOR, "Merge", index.writeTree(), List.of(head.target().orElseThrow(), theirs.id()));
        }
        repository.stateCleanup();
      }
      return analysis;
    }
  }

  private static List<String> remoteTrackingBranches(Path workTree) {
    return gitLines(workTree, "for-each-ref", "--format=%(refname)", "refs/remotes");
  }

  private static List<String> gitLines(Path workTree, String... args) {
    String output = git(workTree, args);
    return output.isEmpty() ? List.of() : output.lines().toList();
  }

  private static void commitNewFile(Path workTree, String fileName) {
    try {
      Files.writeString(workTree.resolve(fileName), fileName + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    git(workTree, "add", fileName);
    git(workTree, "commit", "-q", "-m", fileName);
  }
}
