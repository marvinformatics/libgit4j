package com.marvinformatics.libgit4j;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Runs {@code git cherry-pick} and {@code git revert} over several commits, and keeps the rest of
 * a stopped sequence in {@code .git/sequencer} as git writes it, so that either git or libgit4j can
 * go on with it.
 */
final class Sequencer {

  enum Action {
    PICK("pick", "cherry-pick", "CHERRY_PICK_HEAD", ErrorClass.CHERRYPICK),
    REVERT("revert", "revert", "REVERT_HEAD", ErrorClass.REVERT);

    private final String verb;
    private final String command;
    private final String headFile;
    private final ErrorClass errorClass;

    Action(String verb, String command, String headFile, ErrorClass errorClass) {
      this.verb = verb;
      this.command = command;
      this.headFile = headFile;
      this.errorClass = errorClass;
    }

    String command() {
      return command;
    }

    Action other() {
      return this == PICK ? REVERT : PICK;
    }
  }

  record Options(boolean noCommit, int mainline) {}

  enum End { DONE, CONFLICTS, EMPTY, ABORTED, ABORTED_WITHOUT_REWINDING }

  record Outcome(List<CommitResult> commits, List<String> conflicts, End end) {}

  private static final Logger LOG = System.getLogger("com.marvinformatics.libgit4j");

  private final Git git;
  private final Action action;
  private final Path directory;

  Sequencer(Git git, Action action) {
    this.git = git;
    this.action = action;
    this.directory = git.repo().gitDir().resolve("sequencer");
  }

  Outcome start(List<Oid> commits, Options options) {
    Repository repository = git.repo();
    RepositoryState state = repository.state();
    boolean singlePickPending = state == RepositoryState.REVERT || state == RepositoryState.CHERRY_PICK
        || Files.exists(repository.gitDir().resolve(action.headFile));
    boolean otherOperation = state != RepositoryState.CLEAN
        && state != RepositoryState.REVERT && state != RepositoryState.CHERRY_PICK;
    if (Files.exists(directory) || otherOperation || (singlePickPending && !options.noCommit())) {
      throw Git.error(ErrorCode.INVALID, action.errorClass,
          "a cherry-pick or revert is already in progress; resume or abort it");
    }
    return run(commits, options, git.head(), commits.size() > 1, new ArrayList<>());
  }

  Outcome resume() {
    Repository repository = git.repo();
    if (otherActionInProgress()) {
      throw Git.error(ErrorCode.INVALID, action.errorClass,
          "cannot " + action.command + " during a " + action.other().command + ".");
    }
    Optional<Oid> pending = readId(repository.gitDir().resolve(action.headFile));
    boolean sequence = Files.exists(directory.resolve("todo"));
    if (pending.isEmpty() && !sequence) {
      throw Git.error(ErrorCode.NOT_FOUND, action.errorClass, "no " + action.command + " in progress");
    }
    List<Oid> todo = sequence ? readTodo() : List.of();
    if (sequence && todo.isEmpty()) {
      throw Git.error(ErrorCode.INVALID, action.errorClass, "no commits parsed from .git/sequencer/todo");
    }
    Options options = sequence ? readOptions() : new Options(false, 0);
    List<CommitResult> done = new ArrayList<>();
    git.reloadIndex();
    try (Index index = git.index()) {
      if (index.hasConflicts()) {
        throw Git.error(ErrorCode.UNMERGED, action.errorClass,
            "Committing is not possible because you have unmerged files.");
      }
    }
    if (pending.isEmpty() && !indexMatchesHead()) {
      throw Git.error(ErrorCode.CONFLICT, action.errorClass,
          "your local changes would be overwritten by " + action.command + ".");
    }
    Oid head = sequence ? sequenceHead() : null;
    if (pending.isPresent()) {
      if (!options.noCommit()) {
        if (indexMatchesHead()) {
          return new Outcome(done, List.of(), End.EMPTY);
        }
        String message = repository.message().orElseThrow(() -> Git.error(
            ErrorCode.INVALID, action.errorClass, "Aborting commit due to empty commit message."));
        done.add(commit(pending.get(), Messages.prettifyWithoutComments(message, "#")));
      }
      clearPending();
    }
    if (!sequence) {
      return new Outcome(done, List.of(), End.DONE);
    }
    return run(todo.subList(1, todo.size()), options, head, true, done);
  }

  private Oid sequenceHead() {
    return readId(directory.resolve("head")).orElseThrow(() -> Git.error(
        ErrorCode.NOT_FOUND, action.errorClass, "could not read '.git/sequencer/head'"));
  }

  private boolean otherActionInProgress() {
    if (Files.exists(git.repo().gitDir().resolve(action.other().headFile))) {
      return true;
    }
    Path todo = directory.resolve("todo");
    if (!Files.exists(todo)) {
      return false;
    }
    try (Stream<String> lines = Files.lines(todo)) {
      return lines.map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .findFirst()
          .map(line -> line.split("\\s+", 2)[0])
          .filter(verb -> action == Action.PICK ? verb.equals("revert") : List.of("pick", "p").contains(verb))
          .isPresent();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  Outcome skip() {
    Repository repository = git.repo();
    boolean sequence = Files.exists(directory.resolve("todo"));
    if (otherActionInProgress()) {
      throw Git.error(ErrorCode.NOT_FOUND, action.errorClass, "no " + action.command + " in progress");
    }
    if (!Files.exists(repository.gitDir().resolve(action.headFile))) {
      throw Git.error(sequence ? ErrorCode.INVALID : ErrorCode.NOT_FOUND, action.errorClass,
          sequence ? "nothing to skip; the stopped commit is no longer pending, resume() instead"
              : "no " + action.command + " in progress");
    }
    List<Oid> rest = sequence ? readTodo() : List.of();
    Options options = sequence ? readOptions() : new Options(false, 0);
    Optional<Oid> head = sequence ? Optional.of(sequenceHead()) : Optional.empty();
    MergeReset.to(git, git.head());
    clearPending();
    if (rest.size() <= 1) {
      deleteSequence();
      return new Outcome(List.of(), List.of(), End.DONE);
    }
    rest = rest.subList(1, rest.size());
    writeSequence(rest, options, head.orElseThrow());
    return run(rest, options, head.orElseThrow(), true, new ArrayList<>());
  }

  Outcome abort() {
    Repository repository = git.repo();
    boolean pending = Files.exists(repository.gitDir().resolve(action.headFile))
        || Files.exists(repository.gitDir().resolve(action.other().headFile));
    boolean sequence = Files.exists(directory.resolve("head"));
    if (!pending && !sequence) {
      throw Git.error(ErrorCode.NOT_FOUND, action.errorClass, "no cherry-pick or revert in progress");
    }
    boolean rewound = !sequence || readId(directory.resolve("abort-safety")).equals(Optional.of(git.head()));
    if (!sequence) {
      MergeReset.to(git, git.head());
    } else if (rewound) {
      MergeReset.to(git, readId(directory.resolve("head")).orElseThrow());
    } else {
      LOG.log(Level.WARNING, "You seem to have moved HEAD. Not rewinding, check your HEAD!");
      clearPending();
    }
    deleteSequence();
    return new Outcome(List.of(), List.of(), rewound ? End.ABORTED : End.ABORTED_WITHOUT_REWINDING);
  }

  private Outcome run(List<Oid> commits, Options options, Oid head, boolean sequence, List<CommitResult> done) {
    Repository repository = git.repo();
    for (int i = 0; i < commits.size(); i++) {
      Oid commit = commits.get(i);
      List<Oid> rest = commits.subList(i, commits.size());
      git.reloadIndex();
      try {
        apply(repository, commit, options);
      } catch (RuntimeException failure) {
        if (sequence && (i > 0 || !done.isEmpty())) {
          Failures.cleanUpAfter(failure, () -> writeSequence(rest, options, head));
        }
        throw failure;
      }
      try {
        git.reloadIndex();
        try (Index index = git.index()) {
          if (index.hasConflicts()) {
            if (sequence) {
              writeSequence(rest, options, head);
            }
            return new Outcome(done, index.conflicts().stream().map(IndexConflict::path).toList(), End.CONFLICTS);
          }
        }
        if (!options.noCommit() && indexMatchesHead()) {
          if (sequence) {
            writeSequence(rest, options, head);
          }
          return new Outcome(done, List.of(), End.EMPTY);
        }
        if (!options.noCommit()) {
          done.add(commit(commit, message(commit, options.mainline())));
          clearPending();
        }
      } catch (RuntimeException failure) {
        if (sequence) {
          Failures.cleanUpAfter(failure, () -> writeSequence(rest, options, head));
        }
        throw failure;
      }
    }
    deleteSequence();
    return new Outcome(done, List.of(), End.DONE);
  }

  private boolean indexMatchesHead() {
    try (Index index = git.index()) {
      return index.writeTree().equals(treeOf(git.repo(), git.head()));
    }
  }

  private void apply(Repository repository, Oid commit, Options options) {
    Oid changed;
    Optional<Oid> parentCommit;
    try (Commit original = repository.findCommit(commit)) {
      changed = original.treeId();
      parentCommit = mainlineParent(commit, original.parentIds(), options.mainline());
    }
    if (!options.noCommit()) {
      applyOntoHead(repository, commit, options);
      return;
    }
    Oid parent = parentCommit.map(id -> treeOf(repository, id)).orElse(null);
    try (Index index = git.index();
        Index applied = action == Action.PICK
            ? repository.mergeTrees(parent, index.writeTree(), changed, new MergeOptions())
            : repository.mergeTrees(changed, index.writeTree(), parent, new MergeOptions())) {
      repository.checkoutIndex(applied, new CheckoutOptions().allowConflicts(true).baselineIndex(index));
    }
    try {
      Files.writeString(repository.gitDir().resolve("MERGE_MSG"), message(commit, options.mainline()));
      if (action == Action.REVERT) {
        Files.writeString(repository.gitDir().resolve(action.headFile), commit + "\n");
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Optional<Oid> mainlineParent(Oid commit, List<Oid> parents, int mainline) {
    if (parents.size() > 1 && mainline == 0) {
      throw Git.error(ErrorCode.INVALID, action.errorClass,
          "commit " + commit + " is a merge but no mainline() was given");
    }
    if (mainline > parents.size()) {
      throw Git.error(ErrorCode.INVALID, action.errorClass,
          "commit " + commit + " does not have parent " + mainline);
    }
    return parents.isEmpty() ? Optional.empty() : Optional.of(parents.get(Math.max(mainline, 1) - 1));
  }

  private static Oid treeOf(Repository repository, Oid commit) {
    try (Commit found = repository.findCommit(commit)) {
      return found.treeId();
    }
  }

  private void applyOntoHead(Repository repository, Oid commit, Options options) {
    if (action == Action.PICK) {
      repository.cherrypick(commit, new CherrypickOptions().mainline(options.mainline()));
    } else {
      repository.revert(commit, new RevertOptions().mainline(options.mainline()));
    }
  }

  private String message(Oid commit, int mainline) {
    try (Commit original = git.repo().findCommit(commit)) {
      if (action == Action.PICK) {
        return original.message();
      }
      String summary = original.summary();
      String subject = summary.startsWith("Revert \"") && !summary.startsWith("Revert \"Revert \"")
          ? "Reapply \"" + summary.substring("Revert \"".length())
          : "Revert \"" + summary + "\"";
      String reversing = mainline > 0
          ? ", reversing\nchanges made to " + mainlineParent(commit, original.parentIds(), mainline).orElseThrow()
          : "";
      return subject + "\n\nThis reverts commit " + commit + reversing + ".\n";
    }
  }

  private CommitResult commit(Oid commit, String message) {
    CommitCommand command = git.commit().message(message);
    if (action == Action.PICK) {
      try (Commit original = git.repo().findCommit(commit)) {
        command.author(original.author());
      }
    }
    return command.call();
  }

  private void writeSequence(List<Oid> rest, Options options, Oid head) {
    try {
      Files.createDirectories(directory);
      StringBuilder todo = new StringBuilder();
      for (Oid commit : rest) {
        try (Commit original = git.repo().findCommit(commit)) {
          todo.append(action.verb).append(' ').append(commit).append(' ').append(original.summary()).append('\n');
        }
      }
      Files.writeString(directory.resolve("todo"), todo);
      Files.writeString(directory.resolve("head"), head + "\n");
      Files.writeString(directory.resolve("abort-safety"), git.head() + "\n");
      Map<String, String> values = new LinkedHashMap<>();
      if (action == Action.REVERT) {
        values.put("edit", "false");
      }
      if (options.noCommit()) {
        values.put("no-commit", "true");
      }
      if (options.mainline() > 0) {
        values.put("mainline", Integer.toString(options.mainline()));
      }
      if (!values.isEmpty()) {
        StringBuilder opts = new StringBuilder("[options]\n");
        values.forEach((key, value) -> opts.append('\t').append(key).append(" = ").append(value).append('\n'));
        Files.writeString(directory.resolve("opts"), opts);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private List<Oid> readTodo() {
    try (Stream<String> lines = Files.lines(directory.resolve("todo"))) {
      return lines.map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .map(line -> line.split("\\s+", 3))
          .map(fields -> {
            if (fields.length < 2 || !List.of("pick", "p", "revert").contains(fields[0])) {
              throw Git.error(ErrorCode.INVALID, action.errorClass, "unusable instruction sheet: " + fields[0]);
            }
            try (GitObject object = git.repo().revParse(fields[1]);
                Commit commit = object.peelToCommit()) {
              return commit.id();
            }
          })
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Options readOptions() {
    Path opts = directory.resolve("opts");
    if (!Files.exists(opts)) {
      return new Options(false, 0);
    }
    Map<String, String> values = new LinkedHashMap<>();
    try (Stream<String> lines = Files.lines(opts)) {
      lines.map(String::strip).filter(line -> line.contains("=")).forEach(line -> {
        int equals = line.indexOf('=');
        values.put(line.substring(0, equals).strip(), line.substring(equals + 1).strip());
      });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return new Options(
        option(values, "no-commit", "false", "boolean", Config::parseBool),
        option(values, "mainline", "0", "numeric", Sequencer::parentNumber));
  }

  private static int parentNumber(String value) {
    int number = Integer.parseInt(value);
    if (number < 0) {
      throw new NumberFormatException(value);
    }
    return number;
  }

  private static <T> T option(
      Map<String, String> values, String key, String unset, String type, Function<String, T> parse) {
    String value = values.getOrDefault(key, unset);
    try {
      return parse.apply(value);
    } catch (GitException | NumberFormatException e) {
      throw Git.error(ErrorCode.INVALID, ErrorClass.CONFIG,
          "bad " + type + " config value '" + value + "' for 'options." + key + "' in file .git/sequencer/opts");
    }
  }

  private static Optional<Oid> readId(Path file) {
    if (!Files.exists(file)) {
      return Optional.empty();
    }
    try {
      return Optional.of(Oid.fromString(Files.readString(file).strip()));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void clearPending() {
    Path gitDir = git.repo().gitDir();
    try {
      Files.deleteIfExists(gitDir.resolve(action.headFile));
      Files.deleteIfExists(gitDir.resolve(action.other().headFile));
      Files.deleteIfExists(gitDir.resolve("MERGE_MSG"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void deleteSequence() {
    if (!Files.exists(directory)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
