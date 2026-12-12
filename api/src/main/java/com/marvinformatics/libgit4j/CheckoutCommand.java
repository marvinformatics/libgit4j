package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git switch}, or {@code git checkout} of a revision, from {@link Git#checkout()}: set it up,
 * then {@link #call()}. It updates the index and working tree, then moves HEAD; local changes the
 * switch would overwrite make it fail and change nothing, unless {@link #force()}.
 */
public final class CheckoutCommand {

  private final Git git;
  private String name;
  private String startPoint;
  private boolean create;
  private boolean detach;
  private boolean force;

  CheckoutCommand(Git git) {
    this.git = git;
  }

  /**
   * {@code <branch>} to switch to, or with {@link #create()} the branch to create; otherwise a
   * revision to detach HEAD at. A name that is no local branch but a branch of exactly one remote
   * creates a local branch that tracks it, as {@code git switch <name>} does.
   */
  public CheckoutCommand name(String name) {
    this.name = Objects.requireNonNull(name, "name");
    return this;
  }

  /** {@code -c}: creates the {@link #name} branch, at HEAD or {@link #startPoint}, and switches to it. */
  public CheckoutCommand create() {
    create = true;
    return this;
  }

  /**
   * {@code <start-point>} of the branch {@link #create()} makes; a remote-tracking branch is also
   * tracked, as with git's default {@code branch.autoSetupMerge}.
   */
  public CheckoutCommand startPoint(String revision) {
    this.startPoint = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /** {@code --detach}: detaches HEAD at {@link #name}, or at HEAD without one, even if it names a branch. */
  public CheckoutCommand detach() {
    detach = true;
    return this;
  }

  /** {@code --discard-changes}: overwrites local changes that are in the way. */
  public CheckoutCommand force() {
    force = true;
    return this;
  }

  /**
   * Switches.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     {@link #create()} with {@link #detach()}, a {@link #startPoint} without {@link #create()}, or
   *     no name where one is needed; {@link ErrorCode#CONFLICT} if local changes are in the way and
   *     {@link #force()} is not set; {@link ErrorCode#EXISTS} if the branch to create exists; {@link
   *     ErrorCode#NOT_FOUND} if the name matches no branch or revision; {@link ErrorCode#BARE_REPO}
   *     in a bare repository
   */
  public CheckoutResult call() {
    requireConsistent();
    git.reloadIndex();
    Repository repository = git.repo();
    if (create) {
      if (!Branch.nameIsValid(name)) {
        throw Git.error(ErrorCode.INVALID_SPEC, ErrorClass.REFERENCE, "'" + name + "' is not a valid branch name");
      }
      if (git.hasBranch(name, BranchType.LOCAL)) {
        throw Git.error(ErrorCode.EXISTS, ErrorClass.REFERENCE, "a branch named '" + name + "' already exists");
      }
      String from = startPoint == null ? "HEAD" : startPoint;
      Optional<String> upstream = startPoint != null && git.hasBranch(startPoint, BranchType.REMOTE)
          ? Optional.of(startPoint)
          : Optional.empty();
      List<String> arguments = new ArrayList<>(List.of("switch", "-c", name));
      Optional.ofNullable(startPoint).ifPresent(arguments::add);
      return moveTo(repository, commitOf(repository, from), Optional.of(name), true, upstream, arguments);
    }
    if (!detach && git.hasBranch(name, BranchType.LOCAL)) {
      return moveTo(repository, commitOf(repository, "refs/heads/" + name), Optional.of(name), false,
          Optional.empty(), List.of("switch", name));
    }
    if (!detach && "HEAD".equals(name)) {
      Optional<String> branch = git.currentBranch().map(GitCommandLine::shortName);
      return moveTo(repository, commitOf(repository, name), branch, false, Optional.empty(),
          List.of("checkout", name));
    }
    if (!detach && Branch.nameIsValid(name)) {
      Optional<String> remoteBranch = onlyRemoteBranchNamed(repository);
      if (remoteBranch.isPresent()) {
        return moveTo(repository, commitOf(repository, remoteBranch.get()), Optional.of(name), true, remoteBranch,
            List.of("switch", name));
      }
    }
    String revision = name == null ? "HEAD" : name;
    List<String> arguments = new ArrayList<>(detach ? List.of("switch", "--detach") : List.of("checkout"));
    Optional.ofNullable(name).ifPresent(arguments::add);
    return moveTo(repository, commitOf(repository, revision), Optional.empty(), false, Optional.empty(), arguments);
  }

  private CheckoutResult moveTo(
      Repository repository, Oid commit, Optional<String> branch, boolean created, Optional<String> upstream,
      List<String> arguments) {
    String summary;
    try (Branch made = created ? new Branch(repository.branch(branch.orElseThrow(), commit, false)) : null) {
      try {
        if (made != null) {
          upstream.ifPresent(made::setUpstream);
        }
        summary = checkout(repository, commit);
      } catch (RuntimeException | Error failure) {
        if (made != null) {
          Failures.cleanUpAfter(failure, made::delete);
        }
        throw failure;
      }
    }
    if (branch.isEmpty()) {
      repository.setHeadDetached(commit);
    } else {
      repository.setHead("refs/heads/" + branch.get());
    }
    List<String> command = new ArrayList<>(arguments);
    if (force) {
      command.add(1, command.getFirst().equals("switch") ? "--discard-changes" : "-f");
    }
    return new CheckoutResult(GitCommandLine.git(command), branch.orElse("HEAD"), commit, created, summary);
  }

  private String checkout(Repository repository, Oid commit) {
    try (GitObject object = repository.revParse(commit.toString());
        Commit target = object.peelToCommit()) {
      repository.checkoutTree(object, new CheckoutOptions().force(force));
      return target.summary();
    }
  }

  private Optional<String> onlyRemoteBranchNamed(Repository repository) {
    List<String> found = repository.remotes().stream()
        .map(remote -> remote + "/" + name)
        .filter(candidate -> git.hasBranch(candidate, BranchType.REMOTE))
        .toList();
    return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
  }

  private static Oid commitOf(Repository repository, String revision) {
    try (GitObject object = repository.revParse(revision);
        Commit commit = object.peelToCommit()) {
      return commit.id();
    }
  }

  private void requireConsistent() {
    if (create && detach) {
      throw invalid("-c and --detach are incompatible");
    }
    if (startPoint != null && !create) {
      throw invalid("a start point only applies to a branch create() makes");
    }
    if (name == null && !detach) {
      throw invalid(create ? "-c needs the name of the branch to create" : "missing branch or commit argument");
    }
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.CHECKOUT, message);
  }
}
