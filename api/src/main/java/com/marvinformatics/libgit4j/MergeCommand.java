package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * {@code git merge}, from {@link Git#merge()}: name what to merge, then {@link #call()}. It merges one
 * revision: libgit2 has no octopus merge.
 */
public final class MergeCommand {

  private final Git git;
  private String revision;
  private String message;
  private boolean noFastForward;
  private boolean fastForwardOnly;
  private boolean squash;
  private boolean noCommit;
  private boolean abort;

  MergeCommand(Git git) {
    this.git = git;
  }

  /** What to merge into the current branch, such as {@code topic} or {@code origin/main}. */
  public MergeCommand revision(String revision) {
    this.revision = Objects.requireNonNull(revision, "revision");
    return this;
  }

  /**
   * {@code -m <message>}: the merge commit's message instead of git's {@code Merge branch 'topic'}; a
   * merge that stops leaves it in {@code MERGE_MSG}.
   */
  public MergeCommand message(String message) {
    this.message = Objects.requireNonNull(message, "message");
    return this;
  }

  /** {@code --no-ff}: makes a merge commit even when the branch could fast-forward. */
  public MergeCommand noFastForward() {
    noFastForward = true;
    return this;
  }

  /** {@code --ff-only}: fast-forwards or fails with {@link ErrorCode#NOT_FAST_FORWARD}. */
  public MergeCommand fastForwardOnly() {
    fastForwardOnly = true;
    return this;
  }

  /**
   * {@code --squash}: stages the merged result without committing it or recording a merge, and
   * writes git's {@code SQUASH_MSG} listing the squashed commits.
   */
  public MergeCommand squash() {
    squash = true;
    return this;
  }

  /** {@code --no-commit}: merges, then stops before committing, with the merge in progress. */
  public MergeCommand noCommit() {
    noCommit = true;
    return this;
  }

  /**
   * {@code --abort}: drops the merge in progress and, as {@code git reset --merge} does, resets to HEAD
   * only the paths the merge touched, so a local change to any other file survives. Like git, it
   * fails with {@link ErrorCode#CONFLICT} and changes nothing if one of those paths has an unstaged
   * change.
   */
  public MergeCommand abort() {
    abort = true;
    return this;
  }

  /**
   * Merges, fast-forwarding when it can. A content conflict ends with {@link
   * MergeResult.Outcome#CONFLICTS}, the conflicts in the index and the work tree and the merge in
   * progress, as git leaves them; resolve, add and {@link Git#commit(String)}, or {@link #abort()}.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     {@link #squash()} with {@link #noFastForward()}, {@link #fastForwardOnly()} with either,
   *     {@link #abort()} with anything else, or no revision, or a merge is already in progress;
   *     {@link ErrorCode#NOT_FAST_FORWARD} if {@link #fastForwardOnly()} and the branches diverged;
   *     {@link ErrorCode#CONFLICT} if local changes would be overwritten, before anything changes;
   *     {@link ErrorCode#NOT_FOUND} if the revision matches nothing, or there is no merge to abort
   */
  public MergeResult call() {
    String command = GitCommandLine.git(arguments());
    Repository repository = git.repo();
    git.reloadIndex();
    Optional<Oid> before = git.headCommit();
    if (abort) {
      if (repository.state() != RepositoryState.MERGE) {
        throw Git.error(ErrorCode.NOT_FOUND, ErrorClass.MERGE, "There is no merge to abort (MERGE_HEAD missing).");
      }
      MergeReset.to(git, git.head());
      return new MergeResult(command, MergeResult.Outcome.ABORTED, before, before, List.of());
    }
    if (repository.state() != RepositoryState.CLEAN) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.MERGE,
          "You have not concluded your merge or other operation; commit or abort it first.");
    }
    Oid theirsId;
    try (AnnotatedCommit theirs = annotatedCommit(repository)) {
      theirsId = theirs.id();
      Set<MergeAnalysis> analysis = repository.mergeAnalysis(List.of(theirs)).analysis();
      if (analysis.contains(MergeAnalysis.UP_TO_DATE)) {
        return new MergeResult(command, MergeResult.Outcome.UP_TO_DATE, before, before, List.of());
      }
      boolean canFastForward = analysis.contains(MergeAnalysis.FASTFORWARD) || analysis.contains(MergeAnalysis.UNBORN);
      if (canFastForward && !noFastForward && !squash) {
        Oid target = theirs.id();
        try (GitObject commit = repository.revParse(target.toString())) {
          repository.checkoutTree(commit);
        }
        repository.updateReference(git.headTarget(), target, before, "merge " + revision + ": Fast-forward");
        return new MergeResult(command, MergeResult.Outcome.FAST_FORWARD, before, Optional.of(target), List.of());
      }
      if (fastForwardOnly) {
        throw Git.error(ErrorCode.NOT_FAST_FORWARD, ErrorClass.MERGE, "Not possible to fast-forward, aborting.");
      }
      repository.merge(List.of(theirs), new MergeOptions(), new CheckoutOptions());
    }
    replaceSubject(repository, message != null ? message : subject(repository));
    List<String> conflicts;
    try (Index index = git.index()) {
      conflicts = index.conflicts().stream().map(IndexConflict::path).toList();
    }
    if (squash) {
      repository.stateCleanup();
      writeSquashMessage(repository, theirsId);
    }
    if (!conflicts.isEmpty()) {
      return new MergeResult(command, MergeResult.Outcome.CONFLICTS, before, before, conflicts, squash);
    }
    if (squash) {
      return new MergeResult(command, MergeResult.Outcome.SQUASHED, before, before, List.of(), true);
    }
    if (noCommit) {
      return new MergeResult(command, MergeResult.Outcome.STOPPED_BEFORE_COMMIT, before, before, List.of());
    }
    String merged = message != null ? message : repository.message().orElseThrow();
    CommitResult commit = git.commit(merged);
    return new MergeResult(command, MergeResult.Outcome.MERGED, before, Optional.of(commit.id()), List.of());
  }

  private AnnotatedCommit annotatedCommit(Repository repository) {
    try (Reference reference = repository.resolveReferenceFromShortName(revision)) {
      return repository.annotatedCommitFromRef(reference);
    } catch (GitException notAReference) {
      if (notAReference.code() != ErrorCode.NOT_FOUND && notAReference.code() != ErrorCode.INVALID_SPEC) {
        throw notAReference;
      }
      return repository.annotatedCommitFromRevspec(revision);
    }
  }

  private String subject(Repository repository) {
    String kind;
    try (Reference reference = repository.resolveReferenceFromShortName(revision)) {
      String name = reference.name();
      kind = name.startsWith("refs/heads/") ? "branch"
          : name.startsWith("refs/remotes/") ? "remote-tracking branch"
          : name.startsWith("refs/tags/") ? "tag"
          : "commit";
    } catch (GitException notAReference) {
      if (notAReference.code() != ErrorCode.NOT_FOUND && notAReference.code() != ErrorCode.INVALID_SPEC) {
        throw notAReference;
      }
      kind = "commit";
    }
    String branch = GitCommandLine.shortName(git.headTarget());
    String into = branch.equals("main") || branch.equals("master") ? "" : " into " + branch;
    return "Merge " + kind + " '" + revision + "'" + into;
  }

  private static void writeSquashMessage(Repository repository, Oid merged) {
    StringBuilder squash = new StringBuilder("Squashed commit of the following:\n");
    try (Revwalk walk = repository.revwalk().push(merged).hideHead().sorting(Set.of(Sort.TIME))) {
      for (Oid id : walk) {
        try (Commit commit = repository.findCommit(id)) {
          squash.append("\ncommit ").append(id).append('\n');
          if (commit.parentIds().size() > 1) {
            squash.append("Merge:");
            commit.parentIds().forEach(parent -> squash.append(' ').append(GitCommandLine.shortId(parent)));
            squash.append('\n');
          }
          Signature author = commit.author();
          squash.append("Author: ").append(author.name()).append(" <").append(author.email()).append(">\n")
              .append("Date:   ").append(ShowResult.DATE.format(author.when())).append("\n\n");
          commit.message().stripTrailing().lines().forEach(line -> squash.append("    ").append(line).append('\n'));
        }
      }
    }
    try {
      Files.writeString(repository.gitDir().resolve("SQUASH_MSG"), squash);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void replaceSubject(Repository repository, String subject) {
    String mergeMessage = repository.message().orElse("");
    int end = mergeMessage.indexOf('\n');
    String rest = end < 0 ? "\n" : mergeMessage.substring(end);
    try {
      Files.writeString(repository.gitDir().resolve("MERGE_MSG"), subject + rest);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private List<String> arguments() {
    if (abort) {
      if (revision != null || message != null || noFastForward || fastForwardOnly || squash || noCommit) {
        throw invalid("--abort takes nothing else");
      }
      return List.of("merge", "--abort");
    }
    if (revision == null) {
      throw invalid("merge needs a revision");
    }
    if (squash && noFastForward) {
      throw invalid("--squash and --no-ff exclude each other");
    }
    if (fastForwardOnly && (noFastForward || squash)) {
      throw invalid("--ff-only excludes --no-ff and --squash");
    }
    List<String> arguments = new ArrayList<>(List.of("merge"));
    if (noFastForward) {
      arguments.add("--no-ff");
    }
    if (fastForwardOnly) {
      arguments.add("--ff-only");
    }
    if (squash) {
      arguments.add("--squash");
    }
    if (noCommit) {
      arguments.add("--no-commit");
    }
    if (message != null) {
      arguments.addAll(List.of("-m", message));
    }
    arguments.add(revision);
    return arguments;
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.MERGE, message);
  }
}
