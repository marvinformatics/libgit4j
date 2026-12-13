package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The settings checks and command lines {@link CherryPickCommand} and {@link RevertCommand} share. */
final class Sequences {

  private Sequences() {}

  static List<String> arguments(
      Sequencer.Action action, List<String> revisions, boolean noCommit, Integer mainline, List<String> controls,
      ErrorClass errorClass) {
    if (mainline != null && mainline < 1) {
      throw Git.error(ErrorCode.INVALID, errorClass, "-m takes a parent number from 1, not " + mainline);
    }
    if (!controls.isEmpty()) {
      if (controls.size() > 1 || !revisions.isEmpty() || noCommit || mainline != null) {
        throw Git.error(ErrorCode.INVALID, errorClass,
            "--continue, --skip and --abort take nothing else and exclude each other");
      }
      return List.of(action.command(), controls.getFirst());
    }
    if (revisions.isEmpty()) {
      throw Git.error(ErrorCode.INVALID, errorClass, action.command() + " needs a commit");
    }
    List<String> arguments = new ArrayList<>(List.of(action.command()));
    if (action == Sequencer.Action.REVERT) {
      arguments.add("--no-edit");
    }
    if (noCommit) {
      arguments.add("-n");
    }
    if (mainline != null) {
      arguments.addAll(List.of("-m", Integer.toString(mainline)));
    }
    arguments.addAll(revisions);
    return arguments;
  }

  static List<String> controls(boolean resume, boolean skip, boolean abort) {
    List<String> controls = new ArrayList<>();
    if (resume) {
      controls.add("--continue");
    }
    if (skip) {
      controls.add("--skip");
    }
    if (abort) {
      controls.add("--abort");
    }
    return controls;
  }

  static Sequencer.Outcome run(
      Git git, Sequencer.Action action, List<String> revisions, boolean noCommit, Integer mainline,
      List<String> controls) {
    Sequencer sequencer = new Sequencer(git, action);
    return switch (controls.isEmpty() ? "" : controls.getFirst()) {
      case "--continue" -> sequencer.resume();
      case "--skip" -> sequencer.skip();
      case "--abort" -> sequencer.abort();
      default -> sequencer.start(
          commits(git, revisions), new Sequencer.Options(noCommit, mainline == null ? 0 : mainline));
    };
  }

  static String output(List<CommitResult> commits, List<String> conflicts) {
    return Stream.concat(
            commits.stream().map(CommitResult::output),
            conflicts.stream().map(path -> "CONFLICT (content): Merge conflict in " + path))
        .collect(Collectors.joining("\n"));
  }

  static List<Oid> commits(Git git, List<String> revisions) {
    Repository repository = git.repo();
    return revisions.stream().map(revision -> {
      try (GitObject object = repository.revParse(revision);
          Commit commit = object.peelToCommit()) {
        return commit.id();
      }
    }).toList();
  }
}
