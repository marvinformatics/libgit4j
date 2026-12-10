package org.eclipse.jgit.api;

import java.net.URISyntaxException;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.api.errors.JGitInternalException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.RemoteConfig;
import org.eclipse.jgit.transport.URIish;

public class RemoteAddCommand extends GitCommand<RemoteConfig> {

  private String name;

  private URIish uri;

  protected RemoteAddCommand(Repository repo) {
    super(repo);
  }

  public RemoteAddCommand setName(String name) {
    this.name = name;
    return this;
  }

  public RemoteAddCommand setUri(URIish uri) {
    this.uri = uri;
    return this;
  }

  @Override
  public RemoteConfig call() throws GitAPIException {
    checkCallable();
    RepositoryAccess.nativeRepo(repo).addRemote(name, uri.toPrivateString());
    Config added = new Config();
    added.setString("remote", name, "url", uri.toPrivateString());
    added.setString("remote", name, "fetch", "+refs/heads/*:refs/remotes/" + name + "/*");
    try {
      return new RemoteConfig(added, name);
    } catch (URISyntaxException e) {
      throw new JGitInternalException(e.getMessage(), e);
    }
  }
}
