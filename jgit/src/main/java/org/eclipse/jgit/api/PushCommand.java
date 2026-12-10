package org.eclipse.jgit.api;

import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.internal.libgit4j.RepositoryAccess;
import org.eclipse.jgit.internal.libgit4j.Transfer;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.URIish;

public class PushCommand extends TransportCommand<PushCommand, Iterable<PushResult>> {

  private String remote = "origin";

  private final List<RefSpec> refSpecs = new ArrayList<>();

  protected PushCommand(Repository repo) {
    super(repo);
  }

  @Override
  public Iterable<PushResult> call() throws GitAPIException {
    checkCallable();
    List<String> specs = refSpecs.stream().map(RefSpec::toString).toList();
    RepositoryAccess.nativeRepo(repo).push(remote, specs, Transfer.of(credentialsProvider, timeout));
    setCallable(false);
    return List.of(new PushResult(uri(remote)));
  }

  public PushCommand setRemote(String remote) {
    checkCallable();
    this.remote = remote;
    return this;
  }

  public String getRemote() {
    return remote;
  }

  public List<RefSpec> getRefSpecs() {
    return refSpecs;
  }

  public PushCommand setRefSpecs(RefSpec... specs) {
    return setRefSpecs(Arrays.asList(specs));
  }

  public PushCommand setRefSpecs(List<RefSpec> specs) {
    checkCallable();
    refSpecs.clear();
    refSpecs.addAll(specs);
    return this;
  }

  private static URIish uri(String remote) {
    try {
      return new URIish(remote);
    } catch (URISyntaxException e) {
      return null;
    }
  }
}
