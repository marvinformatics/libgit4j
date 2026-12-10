package org.eclipse.jgit.api;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.RefNotFoundException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;

public class CheckoutCommand extends GitCommand<Ref> {

  private String name;

  protected CheckoutCommand(Repository repo) {
    super(repo);
  }

  @Override
  public Ref call() throws GitAPIException, RefNotFoundException {
    checkCallable();
    Ref ref = RepositoryAccess.nativeRepo(repo).checkout(name).ref();
    setCallable(false);
    return ref;
  }

  public CheckoutCommand setName(String name) {
    checkCallable();
    this.name = name;
    return this;
  }
}
