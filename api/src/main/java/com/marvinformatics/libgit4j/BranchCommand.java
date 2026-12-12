package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git branch}, from {@link Git#branch()}: set it up, then {@link #call()}. It creates a branch
 * unless {@link #delete()} or {@link #list()} says otherwise. Like git with its default {@code
 * branch.autoSetupMerge}, a branch started from a remote-tracking branch tracks it.
 */
public final class BranchCommand {

  private final Git git;
  private String name;
  private String startPoint;
  private boolean track;
  private boolean force;
  private boolean delete;
  private boolean list;

  BranchCommand(Git git) {
    this.git = git;
  }

  /** {@code <branchname>}, such as {@code topic}, without {@code refs/heads/}. */
  public BranchCommand name(String name) {
    this.name = Objects.requireNonNull(name, "name");
    return this;
  }

  /** {@code <start-point>}: starts the branch at this revision instead of HEAD. */
  public BranchCommand startPoint(String revision) {
    this.startPoint = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code --track}: the new branch tracks its {@link #startPoint}, which must be a branch. */
  public BranchCommand track() {
    track = true;
    return this;
  }

  /** {@code -f} to move an existing branch, or {@code -D} with {@link #delete()} to delete an unmerged one. */
  public BranchCommand force() {
    force = true;
    return this;
  }

  /** {@code -d}: deletes the {@link #name} branch, if it is merged into its upstream, or into HEAD without one. */
  public BranchCommand delete() {
    delete = true;
    return this;
  }

  /** {@code --list}: lists the local branches. */
  public BranchCommand list() {
    list = true;
    return this;
  }

  /**
   * Creates, deletes or lists the branches.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     {@link #list()} with a {@link #name}, a create or {@link #delete()} lacks a name, {@link
   *     #track()} starts from something that is not a branch, the current branch would be forced to
   *     move or be deleted, or, without {@link #force()}, the branch to delete is not merged; {@link
   *     ErrorCode#EXISTS} if the branch exists and {@link #force()} is not set; {@link
   *     ErrorCode#NOT_FOUND} if the branch to delete or the start point does not exist; {@link
   *     ErrorCode#INVALID_SPEC} if the name is not a valid branch name
   */
  public BranchResult call() {
    requireConsistent();
    String current = GitCommandLine.shortName(git.headTarget());
    if (list) {
      String command = GitCommandLine.git(List.of("branch", "--list"));
      return new BranchResult(command, localBranches(), current, Optional.empty(), git.headCommit(), false);
    }
    if (delete) {
      return deleteBranch(current);
    }
    return create(current);
  }

  private BranchResult create(String current) {
    if (force && name.equals(current)) {
      throw invalid("cannot force update the current branch '" + name + "'");
    }
    Repository repository = git.repo();
    Optional<String> upstream = upstream();
    Oid commit;
    try (GitObject object = repository.revParse(startPoint == null ? "HEAD" : startPoint);
        Commit peeled = object.peelToCommit();
        Reference created = repository.branch(name, peeled.id(), force)) {
      commit = peeled.id();
      if (upstream.isPresent()) {
        try (Branch branch = new Branch(created)) {
          branch.setUpstream(upstream.get());
        }
      }
    }
    List<String> arguments = new ArrayList<>(List.of("branch"));
    if (force) {
      arguments.add("-f");
    }
    if (track) {
      arguments.add("--track");
    }
    arguments.add(name);
    Optional.ofNullable(startPoint).ifPresent(arguments::add);
    return new BranchResult(
        GitCommandLine.git(arguments), List.of(name), current, Optional.of(commit), git.headCommit(), false);
  }

  private Optional<String> upstream() {
    if (startPoint == null) {
      if (track) {
        throw invalid("--track needs a start point that is a branch");
      }
      return Optional.empty();
    }
    if (git.hasBranch(startPoint, BranchType.REMOTE)) {
      return Optional.of(startPoint);
    }
    if (!track) {
      return Optional.empty();
    }
    if (git.hasBranch(startPoint, BranchType.LOCAL)) {
      return Optional.of(startPoint);
    }
    throw invalid("cannot set up tracking information; starting point '" + startPoint + "' is not a branch");
  }

  private BranchResult deleteBranch(String current) {
    if (name.equals(current)) {
      throw invalid("cannot delete branch '" + name + "' checked out at the work tree");
    }
    Repository repository = git.repo();
    Oid was;
    try (Branch branch = findLocal(repository)) {
      was = branch.reference().target().orElseThrow();
      if (!force) {
        requireMerged(repository, branch, was);
      }
      branch.delete();
    }
    List<String> arguments = List.of("branch", force ? "-D" : "-d", name);
    return new BranchResult(
        GitCommandLine.git(arguments), List.of(name), current, Optional.of(was), git.headCommit(), true);
  }

  private Branch findLocal(Repository repository) {
    try {
      return repository.findBranch(name, BranchType.LOCAL);
    } catch (GitException e) {
      if (e.code() == ErrorCode.NOT_FOUND || e.code() == ErrorCode.INVALID_SPEC) {
        throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.REFERENCE, "branch '" + name + "' not found.");
      }
      throw e;
    }
  }

  private void requireMerged(Repository repository, Branch branch, Oid tip) {
    Optional<Oid> into;
    try (Branch upstream = branch.upstream().orElse(null)) {
      into = upstream == null ? git.headCommit() : upstream.reference().target();
    }
    boolean merged = into.isPresent() && (into.get().equals(tip) || repository.graphDescendantOf(into.get(), tip));
    if (!merged) {
      throw invalid("the branch '" + name + "' is not fully merged; force() deletes it anyway, as git branch -D does");
    }
  }

  private List<String> localBranches() {
    List<String> names = new ArrayList<>();
    for (Branch branch : git.repo().branches(BranchType.LOCAL)) {
      try (branch) {
        names.add(branch.name());
      }
    }
    names.sort(null);
    return names;
  }

  private void requireConsistent() {
    if (list && delete) {
      throw invalid("--list and -d are incompatible");
    }
    if (list && (name != null || startPoint != null || track || force)) {
      throw invalid("--list takes no name, start point, --track or -f");
    }
    if (delete && (startPoint != null || track)) {
      throw invalid("-d takes only a name, not a start point or --track");
    }
    if (!list && name == null) {
      throw invalid(delete ? "-d needs the name of the branch to delete" : "a branch needs a name");
    }
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.REFERENCE, message);
  }
}
