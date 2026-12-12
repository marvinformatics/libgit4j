package com.marvinformatics.libgit4j;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link Git#submoduleUpdate()}: initializes, clones or fetches each submodule and checks out the
 * commit the parent records, as {@link Submodule#update(FetchOptions)} does, without recursing.
 */
final class SubmoduleUpdateCommand {

  private final Git git;

  SubmoduleUpdateCommand(Git git) {
    this.git = git;
  }

  SubmoduleUpdateResult call() {
    List<SubmoduleUpdateResult.Update> updates = new ArrayList<>();
    git.reloadIndex();
    for (Submodule submodule : git.submodules()) {
      submodule.update(git.fetchOptions());
      Oid checkedOut = submodule.workTreeId().orElseThrow();
      updates.add(new SubmoduleUpdateResult.Update(submodule.name(), submodule.path(), checkedOut));
    }
    return new SubmoduleUpdateResult(GitCommandLine.git(List.of("submodule", "update", "--init")), updates);
  }
}
