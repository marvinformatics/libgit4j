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

  public C setTimeout(int timeout) {
    this.timeout = timeout;
    return self();
  }

  @SuppressWarnings("unchecked")
  protected final C self() {
    return (C) this;
  }
}
