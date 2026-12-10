package org.eclipse.jgit.api;

import java.util.concurrent.Callable;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.Repository;

public abstract class GitCommand<T> implements Callable<T> {

  protected final Repository repo;

  private volatile boolean callable = true;

  protected GitCommand(Repository repo) {
    this.repo = repo;
  }

  public Repository getRepository() {
    return repo;
  }

  protected void setCallable(boolean callable) {
    this.callable = callable;
  }

  protected void checkCallable() {
    if (!callable) {
      throw new IllegalStateException(
          "Command " + getClass().getName() + " was called in the wrong state");
    }
  }

  @Override
  public abstract T call() throws GitAPIException;
}
