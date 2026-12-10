package org.eclipse.jgit.api;

import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.CredentialsProvider;

public abstract class TransportCommand<C extends GitCommand, T> extends GitCommand<T> {

  protected CredentialsProvider credentialsProvider;

  protected int timeout;

  protected TransportCommand(Repository repo) {
    super(repo);
    credentialsProvider = CredentialsProvider.getDefault();
  }

  public C setCredentialsProvider(CredentialsProvider credentialsProvider) {
    this.credentialsProvider = credentialsProvider;
    return self();
  }

  /**
   * Sets libgit2's process-wide server timeout before this command transfers. Unlike JGit the value
   * is not per command: concurrent transfers share it and the last value set wins.
   *
   * @param timeout seconds; 0 leaves the current process-wide value unchanged
   * @return {@code this}
   */
  public C setTimeout(int timeout) {
    this.timeout = timeout;
    return self();
  }

  @SuppressWarnings("unchecked")
  protected final C self() {
    return (C) this;
  }
}
