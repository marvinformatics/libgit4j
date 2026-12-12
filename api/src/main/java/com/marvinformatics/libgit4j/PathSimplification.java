package com.marvinformatics.libgit4j;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code git rev-list -- <paths>}: git's default history simplification ({@code
 * try_to_simplify_commit} in git's {@code revision.c}) over the commits a {@link Revwalk} produced. A
 * commit is shown unless it is TREESAME, its tree matching a parent's under the paths; a merge
 * TREESAME to a relevant parent follows only that parent, so what came in only through its other
 * parents is not shown. A parent is relevant when it is walked or hidden directly.
 */
final class PathSimplification {

  private record CommitInfo(Oid tree, List<Oid> parents) {}

  private record Step(boolean shown, List<Oid> followedParents) {}

  private final Repository repository;
  private final DiffOptions options;
  private final boolean firstParentOnly;
  private final Map<Oid, CommitInfo> commits = new HashMap<>();

  private PathSimplification(Repository repository, List<String> paths, boolean firstParentOnly) {
    this.repository = repository;
    this.options = new DiffOptions().pathspecs(paths);
    this.firstParentOnly = firstParentOnly;
  }

  static List<Oid> shown(
      Repository repository,
      List<String> paths,
      boolean firstParentOnly,
      List<Oid> walked,
      Set<Oid> starts,
      Set<Oid> bottoms) {
    return new PathSimplification(repository, paths, firstParentOnly).shown(walked, starts, bottoms);
  }

  private List<Oid> shown(List<Oid> walked, Set<Oid> starts, Set<Oid> bottoms) {
    Set<Oid> inWalk = new HashSet<>(walked);
    Map<Oid, Integer> childrenLeft = new HashMap<>();
    for (Oid id : walked) {
      for (Oid parent : parents(id)) {
        if (inWalk.contains(parent)) {
          childrenLeft.merge(parent, 1, Integer::sum);
        }
      }
    }
    Deque<Oid> ready = new ArrayDeque<>();
    Set<Oid> followed = new HashSet<>();
    for (Oid id : walked) {
      if (!childrenLeft.containsKey(id)) {
        ready.push(id);
        followed.add(id);
      }
      if (starts.contains(id)) {
        followed.add(id);
      }
    }
    Set<Oid> shown = new HashSet<>();
    while (!ready.isEmpty()) {
      Oid id = ready.pop();
      if (followed.contains(id)) {
        Step step = simplify(id, inWalk, bottoms);
        if (step.shown()) {
          shown.add(id);
        }
        followed.addAll(step.followedParents());
      }
      for (Oid parent : parents(id)) {
        if (inWalk.contains(parent) && childrenLeft.merge(parent, -1, Integer::sum) == 0) {
          ready.push(parent);
        }
      }
    }
    return walked.stream().filter(shown::contains).toList();
  }

  private Step simplify(Oid id, Set<Oid> inWalk, Set<Oid> bottoms) {
    List<Oid> parents = parents(id);
    Oid tree = info(id).tree();
    if (parents.isEmpty()) {
      return new Step(!sameUnderPaths(null, tree), parents);
    }
    int relevantParents = 0;
    boolean relevantChange = false;
    boolean irrelevantChange = false;
    for (Oid parent : parents) {
      boolean relevant = inWalk.contains(parent) || bottoms.contains(parent);
      if (relevant) {
        relevantParents++;
      }
      if (sameUnderPaths(info(parent).tree(), tree)) {
        if (relevant) {
          return new Step(false, List.of(parent));
        }
      } else if (relevant) {
        relevantChange = true;
      } else {
        irrelevantChange = true;
      }
    }
    boolean treesame = relevantParents > 0 ? !relevantChange : !irrelevantChange;
    return new Step(!treesame, parents);
  }

  private boolean sameUnderPaths(Oid oldTree, Oid newTree) {
    try (Diff diff = repository.diffTreeToTree(oldTree, newTree, options)) {
      return diff.deltas().isEmpty();
    }
  }

  private List<Oid> parents(Oid id) {
    List<Oid> parents = info(id).parents();
    return firstParentOnly && parents.size() > 1 ? parents.subList(0, 1) : parents;
  }

  private CommitInfo info(Oid id) {
    return commits.computeIfAbsent(
        id,
        key -> {
          try (Commit commit = repository.findCommit(key)) {
            return new CommitInfo(commit.treeId(), commit.parentIds());
          }
        });
  }
}
