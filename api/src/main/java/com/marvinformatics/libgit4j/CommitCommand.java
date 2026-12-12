package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code git commit}, from {@link Git#commit()}: set it up, then {@link #call()}. It commits
 * the index on top of HEAD and moves the branch, writing git's {@code commit:} reflog entry. Like
 * {@code git commit -m}, it cleans up whitespace in the message but keeps {@code #} lines, and ends a
 * merge with {@code MERGE_HEAD} as further parents.
 */
public final class CommitCommand {

  private final Git git;
  private final CommitOptions options;
  private String message;

  CommitCommand(Git git, CommitOptions options) {
    this.git = git;
    this.options = options;
  }

  /** {@code -m <message>}; required unless {@link #amend()}, which keeps HEAD's message without it. */
  public CommitCommand message(String message) {
    this.message = message;
    return this;
  }

  /** {@code -a}: see {@link CommitOptions#all()}. */
  public CommitCommand all() {
    options.all();
    return this;
  }

  /** {@code -S}: see {@link CommitOptions#signed()}. */
  public CommitCommand signed() {
    options.signed();
    return this;
  }

  /** {@code -s}: see {@link CommitOptions#signOff()}. */
  public CommitCommand signOff() {
    options.signOff();
    return this;
  }

  /** {@code --amend}: see {@link CommitOptions#amend()}. */
  public CommitCommand amend() {
    options.amend();
    return this;
  }

  /** {@code --allow-empty}: see {@link CommitOptions#allowEmpty()}. */
  public CommitCommand allowEmpty() {
    options.allowEmpty();
    return this;
  }

  /** {@code --author}: see {@link CommitOptions#author(Signature)}. */
  public CommitCommand author(Signature author) {
    options.author(author);
    return this;
  }

  /**
   * Writes the commit and moves the branch HEAD names, or HEAD itself when detached.
   *
   * @throws IllegalStateException if there is no message, or {@link #signed()} and the {@link Git}
   *     context has no signer
   * @throws GitException {@link ErrorCode#UNCHANGED} if the commit would change nothing and {@link
   *     #allowEmpty()} is not set; {@link ErrorCode#INVALID} if the message is empty after clean-up;
   *     {@link ErrorCode#UNBORN_BRANCH} to amend a branch with no commits; {@link ErrorCode#NOT_FOUND}
   *     if no identity is set or configured; {@link ErrorCode#LOCKED} if {@code index.lock} exists,
   *     before any commit is made, as {@code git commit} refuses. If {@link #all()} still cannot
   *     write the index once the commit is made, such as when another process takes the lock in
   *     between, the exception says {@code commit <id> was made but the index was not updated}, and
   *     the index on disk stays as it was
   */
  public CommitResult call() {
    Repository repository = git.repo();
    Optional<Oid> head = git.headCommit();
    Optional<Signer> signer = Optional.empty();
    if (options.isSigned()) {
      signer = Optional.of(git.signer().orElseThrow(
          () -> new IllegalStateException(
              "signed() needs a signer: open the repository with Git.local().withSigner(...)")));
    }
    if (message == null && !options.isAmend()) {
      throw new IllegalStateException("A commit needs a message");
    }
    String cleaned = Messages.prettify(message != null ? message : previousMessage(head));
    if (cleaned.isEmpty()) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.OBJECT, "Aborting commit due to empty commit message.");
    }
    boolean merging = repository.state() == RepositoryState.MERGE;
    if (options.isAmend() && merging) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.MERGE, "You are in the middle of a merge -- cannot amend.");
    }
    List<Signature> authorAndCommitter = git.authorAndCommitter();
    requireIndexUnlocked(repository);
    try (Index index = repository.index()) {
      if (!options.isAll()) {
        return commit(repository, index, head, signer, cleaned, merging, authorAndCommitter);
      }
      try {
        index.updateAll(List.of());
        CommitResult result = commit(repository, index, head, signer, cleaned, merging, authorAndCommitter);
        writeAfterCommitting(index, result);
        return result;
      } catch (RuntimeException | Error failure) {
        Failures.cleanUpAfter(failure, () -> index.read(true));
        throw failure;
      }
    }
  }

  private static void requireIndexUnlocked(Repository repository) {
    Path lock = repository.gitDir().resolve("index.lock");
    try {
      Files.delete(Files.createFile(lock));
    } catch (FileAlreadyExistsException locked) {
      throw Git.error(
          ErrorCode.LOCKED,
          ErrorClass.INDEX,
          "Unable to create '" + lock + "': File exists. Another git process seems to be running in this repository");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void writeAfterCommitting(Index index, CommitResult result) {
    try {
      index.write();
    } catch (GitException e) {
      throw Git.error(
          e.code(), ErrorClass.INDEX, "commit " + result.id() + " was made but the index was not updated: "
              + e.getMessage());
    }
  }

  private CommitResult commit(
      Repository repository,
      Index index,
      Optional<Oid> head,
      Optional<Signer> signer,
      String cleaned,
      boolean merging,
      List<Signature> authorAndCommitter) {
    Oid tree = index.writeTree();
    Signature committer = authorAndCommitter.get(1);
    Signature author;
    List<Oid> parents = new ArrayList<>();
    String reflog;
    if (options.isAmend()) {
      Oid amended = head.orElseThrow(
          () -> Git.error(ErrorCode.UNBORN_BRANCH, ErrorClass.REFERENCE, "You have nothing to amend."));
      try (Commit previous = repository.findCommit(amended)) {
        parents.addAll(previous.parentIds());
        author = options.author() != null ? options.author() : previous.author();
      }
      reflog = "commit (amend): ";
    } else {
      head.ifPresent(parents::add);
      if (merging) {
        parents.addAll(repository.mergeHeads());
      }
      boolean unchanged = head.map(commit -> treeOf(commit).equals(tree)).orElse(index.entryCount() == 0);
      if (unchanged && !merging && !options.isAllowEmpty()) {
        throw Git.error(ErrorCode.UNCHANGED, ErrorClass.INDEX, "nothing to commit, working tree clean");
      }
      author = options.author() != null ? options.author() : authorAndCommitter.get(0);
      reflog = head.isEmpty() ? "commit (initial): " : merging ? "commit (merge): " : "commit: ";
    }
    String full = options.isSignOff() ? Messages.signOff(cleaned, committer) : cleaned;
    Oid commit = write(author, committer, full, tree, parents, signer);
    String target = git.headTarget();
    String summary = full.lines().findFirst().orElseThrow();
    repository.updateReference(target, commit, head, reflog + summary);
    if (merging) {
      repository.stateCleanup();
    }
    return new CommitResult(command(cleaned, message == null), commit, GitCommandLine.shortName(target), summary,
        stats(parents.isEmpty() ? null : treeOf(parents.getFirst()), tree), parents.isEmpty());
  }

  private String command(String cleaned, boolean keptMessage) {
    List<String> arguments = new ArrayList<>(List.of("commit"));
    if (options.isAll()) {
      arguments.add("-a");
    }
    if (options.isSigned()) {
      arguments.add("-S");
    }
    if (options.isSignOff()) {
      arguments.add("-s");
    }
    if (options.isAmend()) {
      arguments.add("--amend");
    }
    if (options.isAllowEmpty()) {
      arguments.add("--allow-empty");
    }
    if (options.author() != null) {
      arguments.add("--author=" + options.author().name() + " <" + options.author().email() + ">");
    }
    if (keptMessage) {
      arguments.add("--no-edit");
    } else {
      arguments.addAll(List.of("-m", cleaned.strip()));
    }
    return GitCommandLine.git(arguments);
  }

  private String previousMessage(Optional<Oid> head) {
    try (Commit previous = git.repo().findCommit(head.orElseThrow(
        () -> Git.error(ErrorCode.UNBORN_BRANCH, ErrorClass.REFERENCE, "You have nothing to amend.")))) {
      return previous.message();
    }
  }

  private Oid write(
      Signature author, Signature committer, String message, Oid tree, List<Oid> parents, Optional<Signer> signer) {
    Repository repository = git.repo();
    if (signer.isEmpty()) {
      return repository.commit(null, author, committer, message, tree, parents);
    }
    String content = repository.commitCreateBuffer(author, committer, message, tree, parents);
    return repository.commitSigned(content, signer.get().sign(content));
  }

  private DiffStats stats(Oid parentTree, Oid tree) {
    try (Diff diff = git.repo().diffTreeToTree(parentTree, tree, new DiffOptions())) {
      return diff.stats();
    }
  }

  private Oid treeOf(Oid commit) {
    try (Commit found = git.repo().findCommit(commit)) {
      return found.treeId();
    }
  }
}
