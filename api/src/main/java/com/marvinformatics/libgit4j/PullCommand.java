package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * {@link Git#pull()}: fetches the branch the current branch tracks and fast-forwards to it, or,
 * like git since 2.33, merges it when the two have diverged and {@code pull.rebase=false} or {@code
 * pull.ff=false} is set.
 */
final class PullCommand {

  private final Git git;

  PullCommand(Git git) {
    this.git = git;
  }

  PullResult call() {
    Repository repository = git.repo();
    String branch = git.currentBranch("pull");
    String upstream = git.upstreamMerge(branch);
    String remoteName = git.upstreamRemote(branch);
    if (remoteName.equals(".")) {
      throw Git.error(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.MERGE,
          "'" + GitCommandLine.shortName(branch) + "' tracks the local branch '" + GitCommandLine.shortName(upstream)
              + "' (remote '.'); pull fetches only from remotes, so merge it with Repository#merge");
    }
    Optional<Oid> before = git.headCommit();
    FetchResult fetch = new FetchCommand(git).call(remoteName);
    String url;
    try (Remote remote = repository.findRemote(remoteName)) {
      url = Urls.anonymize(remote.url());
    }
    Oid theirs = repository.referenceNameToId(repository.branchUpstreamName(branch));
    git.reloadIndex();
    try (AnnotatedCommit fetched = repository.annotatedCommitFromFetchHead(upstream, url, theirs)) {
      Set<MergeAnalysis> analysis = repository.mergeAnalysis(List.of(fetched)).analysis();
      if (analysis.contains(MergeAnalysis.UP_TO_DATE)) {
        return new PullResult("git pull", fetch, PullResult.Outcome.UP_TO_DATE, before, before.orElseThrow());
      }
      Optional<String> rebase;
      Optional<String> fastForward;
      try (Config config = repository.config()) {
        rebase = config.get("pull.rebase").map(value -> asBoolUnless(value, "merges", "interactive"));
        fastForward = config.get("pull.ff").map(value -> asBoolUnless(value, "only"));
      }
      boolean canFastForward = analysis.contains(MergeAnalysis.FASTFORWARD) || analysis.contains(MergeAnalysis.UNBORN);
      if (canFastForward && !fastForward.equals(Optional.of("false"))) {
        if (!git.headCommit().equals(before)) {
          throw Git.error(
              ErrorCode.MODIFIED, ErrorClass.REFERENCE, "'" + branch + "' moved while pulling; pull again");
        }
        try (GitObject commit = repository.revParse(theirs.toString())) {
          repository.checkoutTree(commit);
        }
        repository.updateReference(branch, theirs, before, "pull: Fast-forward");
        return new PullResult("git pull", fetch, PullResult.Outcome.FAST_FORWARD, before, theirs);
      }
      merge(fetched, rebase, fastForward);
      return new PullResult("git pull", fetch, PullResult.Outcome.MERGE, before, git.head());
    }
  }

  private static String asBoolUnless(String value, String... specialValues) {
    if (List.of(specialValues).contains(value)) {
      return value;
    }
    return Boolean.toString(Config.parseBool(value));
  }

  private void merge(AnnotatedCommit fetched, Optional<String> rebase, Optional<String> fastForward) {
    if (fastForward.equals(Optional.of("only"))) {
      throw Git.error(ErrorCode.NOT_FAST_FORWARD, ErrorClass.MERGE, "Not possible to fast-forward, aborting.");
    }
    if (rebase.isEmpty() && fastForward.isEmpty()) {
      throw Git.error(
          ErrorCode.INVALID,
          ErrorClass.MERGE,
          "Need to specify how to reconcile divergent branches: set pull.rebase=false to merge");
    }
    if (rebase.isPresent() && !rebase.get().equals("false")) {
      throw Git.error(
          ErrorCode.NOT_SUPPORTED,
          ErrorClass.MERGE,
          "pull.rebase=" + rebase.get() + " is not supported; use Repository#rebase");
    }
    Repository repository = git.repo();
    repository.merge(List.of(fetched), new MergeOptions(), new CheckoutOptions());
    try (Index index = repository.index()) {
      if (index.hasConflicts()) {
        throw Git.error(
            ErrorCode.MERGE_CONFLICT,
            ErrorClass.MERGE,
            "Automatic merge failed; fix conflicts and then commit the result.");
      }
    }
    git.commit(repository.message().orElseThrow());
  }
}
