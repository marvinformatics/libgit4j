package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * {@code git rebase}, from {@link Git#rebase()}: name the upstream, then {@link #call()}. It replays
 * the commits the upstream lacks, in order; {@code git rebase -i} is not offered.
 */
public final class RebaseCommand {

  private static final String UPSTREAM_FILE = "rebase-merge/libgit4j-upstream";

  private final Git git;
  private String upstream;
  private String onto;
  private boolean resume;
  private boolean skip;
  private boolean abort;

  RebaseCommand(Git git) {
    this.git = git;
  }

  /** {@code <upstream>}: replays the commits of the current branch that it does not have. */
  public RebaseCommand upstream(String upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
    return this;
  }

  /** {@code --onto <newbase>}: replays them on top of this commit instead of the upstream. */
  public RebaseCommand onto(String onto) {
    this.onto = Objects.requireNonNull(onto, "onto");
    return this;
  }

  /** {@code --continue}: commits the resolved step and replays the rest. */
  public RebaseCommand resume() {
    resume = true;
    return this;
  }

  /** {@code --skip}: drops the stopped step, resetting the index and the work tree, and replays the rest. */
  public RebaseCommand skip() {
    skip = true;
    return this;
  }

  /** {@code --abort}: puts the branch, the index and the work tree back to where the rebase started. */
  public RebaseCommand abort() {
    abort = true;
    return this;
  }

  /**
   * Rebases, keeping each commit's author and message, with the {@link Git}'s committer. Like git, it
   * drops a commit whose change the upstream already has under another id, found by {@link
   * Diff#patchId()}, even if a later upstream commit edited the same lines, and a commit that comes
   * out empty. A content conflict ends with {@link
   * RebaseResult.Outcome#CONFLICTS}, the conflicts in the index and the work tree and the rebase in
   * progress in libgit2's {@code .git/rebase-merge}, to {@link #resume()}, {@link #skip()} or {@link
   * #abort()}.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as two
   *     modes, a mode with an upstream, or no upstream, or another operation is in progress; {@link
   *     ErrorCode#UNMERGED} if {@link #resume()} finds conflicts left; {@link ErrorCode#CONFLICT},
   *     changing nothing, if the index or a tracked file has any change, whether or not the rebased
   *     commits touch it, as {@code git rebase} refuses; {@link ErrorCode#NOT_FOUND} if there is no rebase in
   *     progress to resume, skip or abort, or a revision matches nothing
   */
  public RebaseResult call() {
    String command = GitCommandLine.git(arguments());
    Repository repository = git.repo();
    git.reloadIndex();
    String branch = git.headTarget();
    if ((abort || resume || skip) && (Files.exists(repository.gitDir().resolve("rebase-merge/git-rebase-todo"))
        || Files.exists(repository.gitDir().resolve("rebase-apply")))) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.REBASE,
          "the rebase in progress was started by git; go on with git rebase --continue, --skip or --abort");
    }
    if (abort) {
      String rebased;
      try (Rebase rebase = repository.openRebase()) {
        rebased = rebase.originalHeadName().orElse("HEAD");
        rebase.abort();
      }
      return new RebaseResult(command, RebaseResult.Outcome.ABORTED, rebased, git.headCommit(), List.of(), List.of());
    }
    if (resume || skip) {
      try (Rebase rebase = repository.openRebase()) {
        List<RebaseResult.Rewrite> rewrites = new ArrayList<>();
        if (skip) {
          try (GitObject head = repository.revParse("HEAD")) {
            repository.checkoutTree(head, new CheckoutOptions().force(true));
          }
        } else {
          commitCurrent(rebase, rewrites);
        }
        return replay(command, rebase, rewrites, storedUpstream(repository, rebase));
      }
    }
    if (repository.state() != RepositoryState.CLEAN) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.REBASE,
          "another operation is in progress; finish or abort it before rebasing");
    }
    Oid head = git.head();
    rejectLocalChanges(repository, head);
    Oid upstreamCommit = commitOf(repository, upstream);
    Oid ontoCommit = onto == null ? upstreamCommit : commitOf(repository, onto);
    Optional<Oid> base = repository.mergeBase(head, upstreamCommit);
    if (base.equals(Optional.of(upstreamCommit)) && ontoCommit.equals(upstreamCommit)) {
      return new RebaseResult(
          command, RebaseResult.Outcome.UP_TO_DATE, branch, Optional.of(head), List.of(), List.of());
    }
    try (AnnotatedCommit upstreamAnnotated = repository.findAnnotatedCommit(upstreamCommit);
        AnnotatedCommit ontoAnnotated = repository.findAnnotatedCommit(ontoCommit);
        Rebase rebase = repository.rebase(null, upstreamAnnotated, ontoAnnotated)) {
      try {
        Files.writeString(repository.gitDir().resolve(UPSTREAM_FILE), upstreamCommit + "\n");
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      return replay(command, rebase, new ArrayList<>(), upstreamCommit);
    }
  }

  private static void rejectLocalChanges(Repository repository, Oid head) {
    Oid headTree;
    try (Commit commit = repository.findCommit(head)) {
      headTree = commit.treeId();
    }
    try (Diff unstaged = repository.diffIndexToWorkTree(new DiffOptions().ignoreSubmodules(true));
        Diff staged = repository.diffTreeToIndex(headTree, new DiffOptions().ignoreSubmodules(true))) {
      boolean dirtyIndex = !staged.deltas().isEmpty();
      if (!unstaged.deltas().isEmpty()) {
        throw Git.error(ErrorCode.CONFLICT, ErrorClass.REBASE, "cannot rebase: You have unstaged changes."
            + (dirtyIndex ? " Additionally, your index contains uncommitted changes." : ""));
      }
      if (dirtyIndex) {
        throw Git.error(ErrorCode.CONFLICT, ErrorClass.REBASE,
            "cannot rebase: Your index contains uncommitted changes.");
      }
    }
  }

  private RebaseResult replay(String command, Rebase rebase, List<RebaseResult.Rewrite> rewrites, Oid upstream) {
    String branch = rebase.originalHeadName().orElse("HEAD");
    Repository repository = git.repo();
    Set<Oid> alreadyUpstream = alreadyUpstream(repository, rebase, upstream);
    while (rebase.next().isPresent()) {
      if (alreadyUpstream.contains(rebase.operation(rebase.currentOperation().orElseThrow()).id())) {
        try (GitObject head = repository.revParse("HEAD")) {
          repository.checkoutTree(head, new CheckoutOptions().force(true));
        }
        continue;
      }
      git.reloadIndex();
      try (Index index = git.index()) {
        if (index.hasConflicts()) {
          List<String> conflicts = index.conflicts().stream().map(IndexConflict::path).toList();
          return new RebaseResult(
              command, RebaseResult.Outcome.CONFLICTS, branch, git.headCommit(), rewrites, conflicts);
        }
      }
      commitCurrent(rebase, rewrites);
    }
    rebase.finish(git.authorAndCommitter().get(1));
    RebaseResult.Outcome outcome = rebase.operationCount() == 0
        ? RebaseResult.Outcome.FAST_FORWARD
        : RebaseResult.Outcome.REBASED;
    return new RebaseResult(command, outcome, branch, git.headCommit(), rewrites, List.of());
  }

  private static Oid storedUpstream(Repository repository, Rebase rebase) {
    Path file = repository.gitDir().resolve(UPSTREAM_FILE);
    if (!Files.exists(file)) {
      return rebase.ontoId().orElseThrow();
    }
    try {
      return Oid.fromString(Files.readString(file).strip());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Set<Oid> alreadyUpstream(Repository repository, Rebase rebase, Oid upstream) {
    Set<Oid> upstreamPatches = new HashSet<>();
    try (Revwalk walk = repository.revwalk().push(upstream).hide(rebase.originalHeadId().orElseThrow())) {
      for (Oid id : walk) {
        patchId(repository, id).ifPresent(upstreamPatches::add);
      }
    }
    Set<Oid> dropped = new HashSet<>();
    for (long i = 0; i < rebase.operationCount(); i++) {
      Oid id = rebase.operation(i).id();
      patchId(repository, id).filter(upstreamPatches::contains).ifPresent(patch -> dropped.add(id));
    }
    return dropped;
  }

  private static Optional<Oid> patchId(Repository repository, Oid commit) {
    try (Commit found = repository.findCommit(commit)) {
      if (found.parentIds().size() != 1) {
        return Optional.empty();
      }
      Oid parentTree;
      try (Commit parent = repository.findCommit(found.parentIds().getFirst())) {
        parentTree = parent.treeId();
      }
      try (Diff diff = repository.diffTreeToTree(parentTree, found.treeId(), new DiffOptions())) {
        return Optional.of(diff.patchId());
      }
    }
  }

  private void commitCurrent(Rebase rebase, List<RebaseResult.Rewrite> rewrites) {
    long current = rebase.currentOperation().orElseThrow(
        () -> Git.error(ErrorCode.INVALID, ErrorClass.REBASE, "the rebase has no step to continue"));
    Oid original = rebase.operation(current).id();
    try {
      rewrites.add(new RebaseResult.Rewrite(original, rebase.commit(null, git.authorAndCommitter().get(1), null)));
    } catch (GitException alreadyApplied) {
      if (alreadyApplied.code() != ErrorCode.APPLIED) {
        throw alreadyApplied;
      }
    }
  }

  private static Oid commitOf(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision);
        Commit commit = object.peelToCommit()) {
      return commit.id();
    }
  }

  private List<String> arguments() {
    long modes = List.of(resume, skip, abort).stream().filter(Boolean::booleanValue).count();
    if (modes > 1) {
      throw invalid("--continue, --skip and --abort exclude each other");
    }
    if (modes == 1) {
      if (upstream != null || onto != null) {
        throw invalid("--continue, --skip and --abort take no upstream or --onto");
      }
      return List.of("rebase", resume ? "--continue" : skip ? "--skip" : "--abort");
    }
    if (upstream == null) {
      throw invalid("rebase needs an upstream");
    }
    List<String> arguments = new ArrayList<>(List.of("rebase"));
    if (onto != null) {
      arguments.addAll(List.of("--onto", onto));
    }
    arguments.add(upstream);
    return arguments;
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.REBASE, message);
  }
}
