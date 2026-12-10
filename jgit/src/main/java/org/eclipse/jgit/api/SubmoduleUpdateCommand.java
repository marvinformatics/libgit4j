package org.eclipse.jgit.api;

import java.util.Collection;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.Transfer;
import org.eclipse.jgit.lib.Repository;

public class SubmoduleUpdateCommand
    extends TransportCommand<SubmoduleUpdateCommand, Collection<String>> {

  public SubmoduleUpdateCommand(Repository repo) {
    super(repo);
  }

  @Override
  public Collection<String> call() throws GitAPIException {
    checkCallable();
    return RepositoryAccess.nativeRepo(repo)
        .submoduleUpdate(Transfer.of(credentialsProvider, timeout));
  }
}
