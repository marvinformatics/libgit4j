package org.eclipse.jgit.api;

import java.util.HashMap;
import java.util.Map;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.SubmoduleState;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.submodule.SubmoduleStatus;

public class SubmoduleStatusCommand extends GitCommand<Map<String, SubmoduleStatus>> {

  public SubmoduleStatusCommand(Repository repo) {
    super(repo);
  }

  @Override
  public Map<String, SubmoduleStatus> call() throws GitAPIException {
    checkCallable();
    Map<String, SubmoduleStatus> statuses = new HashMap<>();
    for (SubmoduleState state : RepositoryAccess.nativeRepo(repo).submoduleStatus()) {
      statuses.put(
          state.path(),
          new SubmoduleStatus(state.type(), state.path(), state.indexId(), state.headId()));
    }
    return statuses;
  }
}
