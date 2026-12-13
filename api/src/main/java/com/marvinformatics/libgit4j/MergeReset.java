package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * {@code git reset --merge <commit>}, which the aborts of merge, cherry-pick and revert run: it resets
 * the index and the work tree only for the paths the operation touched, so a local change to any
 * other file survives. Like git, it refuses, changing nothing, when a path it would reset has an
 * unstaged change.
 */
final class MergeReset {

  private MergeReset() {}

  static void to(Git git, Oid target) {
    Repository repository = git.repo();
    Oid head = git.head();
    Oid headTree = treeOf(repository, head);
    Set<String> paths = new TreeSet<>();
    Set<String> conflicted = new TreeSet<>();
    try (Index index = git.index(); Diff staged = repository.diffTreeToIndex(headTree, new DiffOptions())) {
      index.conflicts().forEach(conflict -> conflicted.add(conflict.path()));
      addPaths(staged, paths);
    }
    if (!target.equals(head)) {
      try (Diff moved = repository.diffTreeToTree(headTree, treeOf(repository, target), new DiffOptions())) {
        addPaths(moved, paths);
      }
    }
    paths.removeAll(conflicted);
    try (Diff unstaged = repository.diffIndexToWorkTree(new DiffOptions())) {
      for (DiffDelta delta : unstaged.deltas()) {
        if (paths.contains(delta.newFile().path())) {
          throw Git.error(ErrorCode.CONFLICT, ErrorClass.INDEX,
              "Entry '" + delta.newFile().path() + "' not uptodate. Cannot merge.");
        }
      }
    }
    paths.addAll(conflicted);
    if (!paths.isEmpty()) {
      List<String> touched = List.copyOf(paths);
      try (GitObject commit = repository.revParse(target.toString())) {
        repository.checkoutTree(commit, new CheckoutOptions().force(true).paths(touched).disablePathspecMatch(true));
        repository.resetDefault(commit, touched);
      }
    }
    if (!target.equals(head)) {
      String branch = git.headTarget();
      if (branch.equals("HEAD")) {
        repository.setHeadDetached(target);
      } else {
        repository.updateReference(branch, target, Optional.of(head), "reset: moving to " + target);
      }
    }
    repository.stateCleanup();
  }

  private static void addPaths(Diff diff, Set<String> paths) {
    for (DiffDelta delta : diff.deltas()) {
      paths.add(delta.oldFile().path());
      paths.add(delta.newFile().path());
    }
  }

  private static Oid treeOf(Repository repository, Oid commit) {
    try (Commit found = repository.findCommit(commit)) {
      return found.treeId();
    }
  }
}
