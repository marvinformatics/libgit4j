package org.eclipse.jgit.api;

import java.util.Collection;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.Repository;

public class SubmoduleInitCommand extends GitCommand<Collection<String>> {

  public SubmoduleInitCommand(Repository repo) {
    super(repo);
  }

  @Override
  public Collection<String> call() throws GitAPIException {
    checkCallable();
    return RepositoryAccess.nativeRepo(repo).submoduleInit();
  }
}
