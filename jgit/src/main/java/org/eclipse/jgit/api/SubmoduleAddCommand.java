package org.eclipse.jgit.api;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.Transfer;
import org.eclipse.jgit.lib.Repository;

public class SubmoduleAddCommand extends TransportCommand<SubmoduleAddCommand, Repository> {

  private String name;

  private String path;

  private String uri;

  public SubmoduleAddCommand(Repository repo) {
    super(repo);
  }

  public SubmoduleAddCommand setName(String name) {
    this.name = name;
    return this;
  }

  public SubmoduleAddCommand setPath(String path) {
    this.path = path;
    return this;
  }

  public SubmoduleAddCommand setURI(String uri) {
    this.uri = uri;
    return this;
  }

  @Override
  public Repository call() throws GitAPIException {
    checkCallable();
    if (path == null || path.isEmpty()) {
      throw new IllegalArgumentException("Path is required");
    }
    if (uri == null || uri.isEmpty()) {
      throw new IllegalArgumentException("URI is required");
    }
    return RepositoryAccess.create(
        RepositoryAccess.nativeRepo(repo)
            .submoduleAdd(name, path, uri, Transfer.of(credentialsProvider, timeout)));
  }
}
