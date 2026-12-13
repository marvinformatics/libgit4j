package com.marvinformatics.libgit4j;

import java.util.List;
import java.util.Locale;

/** {@link Git#show(String)}: a commit, or the commit a tag names, with its patch. */
final class ShowCommand {

  private final Git git;

  ShowCommand(Git git) {
    this.git = git;
  }

  ShowResult call(String revision) {
    Repository repository = git.repo();
    try (GitObject object = repository.revParse(revision)) {
      if (object.type() == ObjectType.TREE || object.type() == ObjectType.BLOB) {
        throw Git.error(
            ErrorCode.INVALID,
            ErrorClass.OBJECT,
            "'" + revision + "' is a " + object.type().name().toLowerCase(Locale.ROOT)
                + "; show takes a commit or a tag that names one");
      }
      try (Commit commit = object.peelToCommit()) {
        Oid parentTree = commit.parentIds().isEmpty() ? null : treeOf(repository, commit.parentIds().getFirst());
        try (Diff diff = repository.diffTreeToTree(parentTree, commit.treeId(), new DiffOptions())) {
          diff.findSimilar();
          return new ShowResult(
              GitCommandLine.git(List.of("show", revision)),
              commit.id(),
              commit.author(),
              commit.message(),
              diff.stats(),
              diff.toText(DiffFormat.PATCH));
        }
      }
    }
  }

  private static Oid treeOf(Repository repository, Oid commit) {
    try (Commit parent = repository.findCommit(commit)) {
      return parent.treeId();
    }
  }
}
