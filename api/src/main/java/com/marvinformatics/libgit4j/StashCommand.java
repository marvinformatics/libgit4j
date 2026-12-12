package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * {@code git stash}, from {@link Git#stash()}: set it up, then {@link #call()}. Without a mode it is
 * {@code git stash push}.
 */
public final class StashCommand {

  private final Git git;
  private final List<String> paths = new ArrayList<>();
  private String message;
  private boolean includeUntracked;
  private boolean keepIndex;
  private boolean pop;
  private boolean apply;
  private boolean drop;
  private boolean list;
  private Integer index;
  private boolean restoreIndex;

  StashCommand(Git git) {
    this.git = git;
  }

  /** {@code -m <message>} for the push: the stash reads {@code On main: <message>}. */
  public StashCommand message(String message) {
    this.message = Objects.requireNonNull(message, "message");
    return this;
  }

  /** {@code -u} for the push: stashes untracked files too, and removes them. */
  public StashCommand includeUntracked() {
    includeUntracked = true;
    return this;
  }

  /** {@code --keep-index} for the push: leaves what is staged in the index and the work tree. */
  public StashCommand keepIndex() {
    keepIndex = true;
    return this;
  }

  /** {@code -- <pathspec>...} for the push: stashes only the changes to these paths. */
  public StashCommand paths(String... paths) {
    this.paths.addAll(List.of(paths));
    return this;
  }

  /** {@code pop}: applies a stash and drops it, unless applying it conflicts. */
  public StashCommand pop() {
    pop = true;
    return this;
  }

  /** {@code apply}: applies a stash and keeps it. */
  public StashCommand apply() {
    apply = true;
    return this;
  }

  /** {@code drop}: removes a stash. */
  public StashCommand drop() {
    drop = true;
    return this;
  }

  /** {@code list}: the stashes, newest first. */
  public StashCommand list() {
    list = true;
    return this;
  }

  /** {@code stash@{n}} for {@link #pop()}, {@link #apply()} and {@link #drop()}; the newest, 0, if not set. */
  public StashCommand index(int index) {
    this.index = index;
    return this;
  }

  /** {@code --index} for {@link #pop()} and {@link #apply()}: restores what was staged as staged. */
  public StashCommand restoreIndex() {
    restoreIndex = true;
    return this;
  }

  /**
   * Pushes, pops, applies, drops or lists the stashes. A pop or apply whose changes conflict with
   * HEAD ends with {@link StashResult.Outcome#CONFLICTS}, the conflicts in the index and the work
   * tree and the stash kept, as git does.
   *
   * @throws GitException {@link ErrorCode#INVALID} if the settings contradict each other, such as
   *     two modes, push settings with a mode, an index with a push or list, {@link #restoreIndex()}
   *     with anything but pop or apply, or a negative index; {@link ErrorCode#NOT_FOUND} if there
   *     is no such stash; {@link ErrorCode#CONFLICT} if local changes would be overwritten, before
   *     anything changes; {@link ErrorCode#UNBORN_BRANCH} for a push before the first commit
   */
  public StashResult call() {
    List<String> arguments = arguments();
    Repository repository = git.repo();
    git.reloadIndex();
    String command = GitCommandLine.git(arguments);
    if (list) {
      return new StashResult(command, StashResult.Outcome.LISTED, Optional.empty(), repository.stashes(), List.of());
    }
    int position = index == null ? 0 : index;
    if (drop) {
      StashEntry dropped = stashAt(repository, position);
      repository.stashDrop(position);
      return new StashResult(
          command, StashResult.Outcome.DROPPED, Optional.of(dropped.id()), List.of(dropped), List.of());
    }
    if (pop || apply) {
      StashEntry stash = stashAt(repository, position);
      repository.stashApply(position, new StashApplyOptions().reinstateIndex(restoreIndex));
      try (Index current = git.index()) {
        if (current.hasConflicts()) {
          List<String> conflicts = current.conflicts().stream().map(IndexConflict::path).toList();
          return new StashResult(
              command, StashResult.Outcome.CONFLICTS, Optional.of(stash.id()), List.of(), conflicts);
        }
      }
      if (apply) {
        return new StashResult(command, StashResult.Outcome.APPLIED, Optional.of(stash.id()), List.of(), List.of());
      }
      repository.stashDrop(position);
      return new StashResult(command, StashResult.Outcome.DROPPED, Optional.of(stash.id()), List.of(stash), List.of());
    }
    StashSaveOptions options = new StashSaveOptions()
        .includeUntracked(includeUntracked)
        .keepIndex(keepIndex)
        .paths(paths);
    if (message != null) {
      options.message(message);
    }
    Optional<Oid> saved = repository.stashSave(git.authorAndCommitter().get(1), options);
    if (saved.isEmpty()) {
      return new StashResult(command, StashResult.Outcome.NOTHING_TO_SAVE, saved, List.of(), List.of());
    }
    return new StashResult(command, StashResult.Outcome.SAVED, saved, repository.stashes().subList(0, 1), List.of());
  }

  private static StashEntry stashAt(Repository repository, int position) {
    return repository.stashes().stream()
        .filter(entry -> entry.index() == position)
        .findFirst()
        .orElseThrow(() -> Git.error(ErrorCode.NOT_FOUND, ErrorClass.STASH, "stash@{" + position + "} is not a stash"));
  }

  private List<String> arguments() {
    long modes = List.of(pop, apply, drop, list).stream().filter(Boolean::booleanValue).count();
    boolean pushSettings = message != null || includeUntracked || keepIndex || !paths.isEmpty();
    if (modes > 1) {
      throw invalid("pop, apply, drop and list are exclusive");
    }
    if (modes == 1 && pushSettings) {
      throw invalid("-m, -u, --keep-index and paths only apply to push");
    }
    if (index != null && (modes == 0 || list)) {
      throw invalid("a stash index only applies to pop, apply and drop");
    }
    if (index != null && index < 0) {
      throw invalid("a stash index is 0 or more, not " + index);
    }
    if (restoreIndex && !pop && !apply) {
      throw invalid("--index only applies to pop and apply");
    }
    List<String> arguments = new ArrayList<>(List.of("stash"));
    if (modes == 1) {
      arguments.add(pop ? "pop" : apply ? "apply" : drop ? "drop" : "list");
      if (restoreIndex) {
        arguments.add("--index");
      }
      if (index != null) {
        arguments.add("stash@{" + index + "}");
      }
      return arguments;
    }
    arguments.add("push");
    if (includeUntracked) {
      arguments.add("-u");
    }
    if (keepIndex) {
      arguments.add("--keep-index");
    }
    if (message != null) {
      arguments.addAll(List.of("-m", message));
    }
    if (!paths.isEmpty()) {
      arguments.add("--");
      arguments.addAll(paths);
    }
    return arguments;
  }

  private static GitException invalid(String message) {
    return Git.error(ErrorCode.INVALID, ErrorClass.STASH, message);
  }
}
